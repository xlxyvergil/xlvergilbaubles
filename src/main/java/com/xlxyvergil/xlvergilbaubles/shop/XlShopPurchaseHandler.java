package com.xlxyvergil.xlvergilbaubles.shop;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.xlxyvergil.xlvergilbaubles.network.ShopBuyC2SPacket;
import com.xlxyvergil.xlvergilbaubles.network.ShopResultS2CPacket;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 购买结算。只跑在服务端。
 *
 * <p>结算顺序（顺序错了就会有复制漏洞）：</p>
 * <ol>
 *   <li>菜单仍然有效（{@link XlShopMenu#stillValid}）；</li>
 *   <li>配方 id → 条目，丢弃未知 id 与非法数量；合并同一 id（{@code LinkedHashMap}）；</li>
 *   <li>按<b>每种货币</b>分别用 {@code long} 累加价格，数玩家身上对应的货币；
 *       任何一种不够就整单拒绝，回执 {@code xlvb.shop.not_enough}；</li>
 *   <li><b>先扣后发</b>；</li>
 *   <li>造货：每一件都走 {@link XlShopEntry#stack()}。任何一件变体缺失都整单失败并把
 *       货币<b>原数退回</b> —— 这是唯一需要保护的路径（扣了钱却没有货）；</li>
 *   <li>塞背包；塞不下就掉在玩家脚下（不让「背包满」把已付的钱吞掉）；</li>
 *   <li>{@code broadcastChanges()} / {@code setChanged()}，回执结果码。</li>
 * </ol>
 *
 * <p>不做通用回滚：除了第 5 步，其余步骤失败都发生在扣款之前。</p>
 *
 * <p><b>多货币</b>（与 TaczCurios 同口径）：货币是逐条目的，同一个购物车里可以混用多种，
 * 所以余额校验、扣款与退款都按 {@code Map<Item, Integer>} 逐种进行。</p>
 *
 * <p><b>1.21.1 迁移点</b>：本类全体走原版 API（{@code Inventory}/{@code ItemStack}），
 * 与 1.20.1 无差异；{@code stack.is(item)} 仍是判物品的唯一写法。</p>
 */
public final class XlShopPurchaseHandler {

    /** 一条购买行允许的最大单价数量。 */
    public static final int MAX_COUNT_PER_LINE = ShopBuyC2SPacket.MAX_COUNT_PER_LINE;

    private XlShopPurchaseHandler() {
    }

    /**
     * 结算一次购买请求。
     *
     * @param player 下单玩家（已由网络层校验过 {@code ServerPlayer}）
     * @param lines  请求行（按商品配方 id 定位，价格与货币一律以服务端为准）
     */
    public static void buy(ServerPlayer player, List<ShopBuyC2SPacket.Line> lines) {
        if (player == null) {
            return;
        }
        if (!(player.containerMenu instanceof XlShopMenu menu) || !menu.stillValid(player)) {
            return;
        }
        if (lines == null || lines.isEmpty() || lines.size() > ShopBuyC2SPacket.MAX_LINES) {
            send(player, false, ShopResultS2CPacket.CODE_INVALID);
            return;
        }

        // 同一个商品 id 合并；数量只要求为正且不超过单行上限。
        Map<ResourceLocation, Integer> merged = new LinkedHashMap<>();
        for (ShopBuyC2SPacket.Line line : lines) {
            if (line == null || line.entryId() == null) {
                continue;
            }
            int count = line.count();
            if (count <= 0 || count > MAX_COUNT_PER_LINE) {
                send(player, false, ShopResultS2CPacket.CODE_INVALID);
                return;
            }
            long sum = (long) merged.getOrDefault(line.entryId(), 0) + count;
            if (sum > MAX_COUNT_PER_LINE) {
                send(player, false, ShopResultS2CPacket.CODE_INVALID);
                return;
            }
            merged.put(line.entryId(), (int) sum);
        }
        if (merged.isEmpty()) {
            send(player, false, ShopResultS2CPacket.CODE_INVALID);
            return;
        }

        // 按 id 查货：未知 id（数据包换过 / 客户端目录过期）直接整单拒绝。
        Map<ResourceLocation, XlShopEntry> resolved = new LinkedHashMap<>();
        for (ResourceLocation id : merged.keySet()) {
            XlShopEntry shopEntry = XlShopCatalog.byId(id);
            if (shopEntry == null) {
                send(player, false, ShopResultS2CPacket.CODE_INVALID);
                return;
            }
            resolved.put(id, shopEntry);
        }

        // 逐货币聚合：同一购物车可以混用多种货币（与 TaczCurios 同口径）。
        Map<Item, Integer> required = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Integer> entry : merged.entrySet()) {
            XlShopEntry shopEntry = resolved.get(entry.getKey());
            Item currency = shopEntry.currency();
            if (currency == null) {
                send(player, false, ShopResultS2CPacket.CODE_INVALID);
                return;
            }
            long sum = (long) required.getOrDefault(currency, 0) + (long) shopEntry.cost() * entry.getValue();
            if (sum > Integer.MAX_VALUE) {
                send(player, false, ShopResultS2CPacket.CODE_INVALID);
                return;
            }
            required.put(currency, (int) sum);
        }
        if (required.isEmpty()) {
            send(player, false, ShopResultS2CPacket.CODE_INVALID);
            return;
        }

        // 先按货币分别校验余额，全部够才动扣款。
        for (Map.Entry<Item, Integer> line : required.entrySet()) {
            if (countCurrency(player, line.getKey()) < line.getValue()) {
                send(player, false, ShopResultS2CPacket.CODE_NOT_ENOUGH);
                return;
            }
        }

        // ---- 先扣（逐种） ----
        for (Map.Entry<Item, Integer> line : required.entrySet()) {
            removeCurrency(player, line.getKey(), line.getValue());
        }

        // ---- 后造货：event_charm 是 stacksTo(1)，每件单独一个栈 ----
        List<ItemStack> results = new ArrayList<>(merged.size());
        boolean buildFailed = false;
        buildLoop:
        for (Map.Entry<ResourceLocation, Integer> entry : merged.entrySet()) {
            XlShopEntry shopEntry = resolved.get(entry.getKey());
            for (int i = 0; i < entry.getValue(); i++) {
                ItemStack stack = shopEntry.stack();
                if (stack.isEmpty()) {
                    buildFailed = true;
                    break buildLoop;
                }
                results.add(stack);
            }
        }
        if (buildFailed) {
            // 唯一需要保护的分支：钱已经扣了，货造不出来 → 逐种原数退回。
            for (Map.Entry<Item, Integer> line : required.entrySet()) {
                refundCurrency(player, line.getKey(), line.getValue());
            }
            broadcast(player);
            send(player, false, ShopResultS2CPacket.CODE_FAILED);
            return;
        }

        // ---- 塞背包；塞不下掉在脚下 ----
        Inventory inventory = player.getInventory();
        for (ItemStack stack : results) {
            if (!inventory.add(stack)) {
                player.drop(stack, false);
            }
        }
        broadcast(player);
        send(player, true, ShopResultS2CPacket.CODE_OK);
    }

    private static void send(ServerPlayer player, boolean success, int code) {
        // 回执只带结果码；余额由客户端按目录里的货币自己数，多货币下才有意义。
        XlvbNet.sendShopResult(player, success, code);
    }

    private static void broadcast(ServerPlayer player) {
        player.containerMenu.broadcastChanges();
        player.getInventory().setChanged();
    }

    /** 背包（含快捷栏/副手，{@code getContainerSize()} 覆盖全部格子）里某种货币的总数。 */
    private static int countCurrency(ServerPlayer player, Item currency) {
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(currency)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 从 0 号格开始扣，扣够即停。 */
    private static void removeCurrency(ServerPlayer player, Item currency, int amount) {
        Inventory inventory = player.getInventory();
        int remaining = amount;
        for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(currency)) {
                continue;
            }
            int take = Math.min(stack.getCount(), remaining);
            stack.shrink(take);
            remaining -= take;
        }
    }

    /** 原数退回；背包满了就掉在脚下（退款不能因为背包满而消失）。 */
    private static void refundCurrency(ServerPlayer player, Item currency, int amount) {
        Inventory inventory = player.getInventory();
        int remaining = amount;
        int perStack = Math.max(1, new ItemStack(currency).getMaxStackSize());
        while (remaining > 0) {
            int give = Math.min(remaining, perStack);
            ItemStack stack = new ItemStack(currency, give);
            if (!inventory.add(stack)) {
                player.drop(stack, false);
            }
            remaining -= give;
        }
    }
}
