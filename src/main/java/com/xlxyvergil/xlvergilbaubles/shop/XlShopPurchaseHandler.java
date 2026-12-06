package com.xlxyvergil.xlvergilbaubles.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.xlxyvergil.xlvergilbaubles.network.ShopBuyC2SPacket;
import com.xlxyvergil.xlvergilbaubles.network.ShopResultS2CPacket;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 购买结算。只跑在服务端。
 *
 * <p>结算顺序（顺序错了就会有复制漏洞）：</p>
 * <ol>
 *   <li>菜单仍然有效（{@link XlShopMenu#stillValid}）；</li>
 *   <li>下标 → 条目，丢弃越界与非法数量；合并同下标（TreeMap）；</li>
 *   <li>用 {@code long} 累加价格，数玩家身上「干净」的下界合金碎片；不足回执
 *       {@code xlvb.shop.not_enough}；</li>
 *   <li><b>先扣后发</b>；</li>
 *   <li>造货：每一件都走 {@link XlShopEntry#stack()}。任何一件变体缺失都整单失败并把
 *       碎片<b>原数退回</b> —— 这是唯一需要保护的路径（扣了钱却没有货）；</li>
 *   <li>塞背包；塞不下就掉在玩家脚下（不让「背包满」把已付的钱吞掉）；</li>
 *   <li>{@code broadcastChanges()} / {@code setChanged()}，回执结算后余额。</li>
 * </ol>
 *
 * <p>不做通用回滚：除了第 5 步，其余步骤失败都发生在扣款之前。</p>
 *
 * <p><b>1.21.1 迁移点</b>：本类全体走原版 API（{@code Inventory}/{@code ItemStack}/{@code Items}），
 * 与 1.20.1 无差异；{@code XlShopEntry#stack()} 内部的 NBT 写法由 tcclib 的
 * {@code ItemNbtHelper} 承担（见该类注释）。</p>
 */
public final class XlShopPurchaseHandler {

    /** 一条购买行允许的最大单价数量。 */
    public static final int MAX_COUNT_PER_LINE = ShopBuyC2SPacket.MAX_COUNT_PER_LINE;

    /** 退款/掉落时按原版堆叠上限拆分。 */
    private static final int SCRAP_STACK_SIZE = 64;

    private XlShopPurchaseHandler() {
    }

    /**
     * 结算一次购买请求。
     *
     * @param player 下单玩家（已由网络层校验过 {@code ServerPlayer}）
     * @param lines  请求行（下标指 {@link XlShopCatalog#snapshot()}，数量为单次购买件数）
     */
    public static void buy(ServerPlayer player, List<ShopBuyC2SPacket.Line> lines) {
        if (player == null) {
            return;
        }
        if (!(player.containerMenu instanceof XlShopMenu menu) || !menu.stillValid(player)) {
            return;
        }
        // 目录从服务端权威快照取（菜单只带坐标，不再持有目录副本）。
        List<XlShopEntry> entries = XlShopCatalog.snapshot();
        if (entries.isEmpty() || lines == null || lines.isEmpty() || lines.size() > entries.size()) {
            send(player, false, ShopResultS2CPacket.CODE_INVALID);
            return;
        }

        // 同一下标合并；数量只要求为正且不超过单行上限。
        Map<Integer, Integer> merged = new TreeMap<>();
        for (ShopBuyC2SPacket.Line line : lines) {
            if (line == null) {
                continue;
            }
            int index = line.index();
            int count = line.count();
            if (index < 0 || index >= entries.size() || count <= 0 || count > MAX_COUNT_PER_LINE) {
                send(player, false, ShopResultS2CPacket.CODE_INVALID);
                return;
            }
            long sum = (long) merged.getOrDefault(index, 0) + count;
            if (sum > MAX_COUNT_PER_LINE) {
                send(player, false, ShopResultS2CPacket.CODE_INVALID);
                return;
            }
            merged.put(index, (int) sum);
        }
        if (merged.isEmpty()) {
            send(player, false, ShopResultS2CPacket.CODE_INVALID);
            return;
        }

        long total = 0L;
        for (Map.Entry<Integer, Integer> entry : merged.entrySet()) {
            total += (long) entries.get(entry.getKey()).cost() * entry.getValue();
        }
        if (total <= 0L || total > Integer.MAX_VALUE) {
            send(player, false, ShopResultS2CPacket.CODE_INVALID);
            return;
        }
        int totalCost = (int) total;

        if (countCurrency(player) < totalCost) {
            send(player, false, ShopResultS2CPacket.CODE_NOT_ENOUGH);
            return;
        }

        // ---- 先扣 ----
        removeCurrency(player, totalCost);

        // ---- 后造货：event_charm 是 stacksTo(1)，每件单独一个栈 ----
        List<ItemStack> results = new ArrayList<>(merged.size());
        boolean buildFailed = false;
        buildLoop:
        for (Map.Entry<Integer, Integer> entry : merged.entrySet()) {
            XlShopEntry shopEntry = entries.get(entry.getKey());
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
            // 唯一需要保护的分支：钱已经扣了，货造不出来 → 原数退回。
            refundCurrency(player, totalCost);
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
        XlvbNet.sendShopResult(player, success, code, countCurrency(player));
    }

    private static void broadcast(ServerPlayer player) {
        player.containerMenu.broadcastChanges();
        player.getInventory().setChanged();
    }

    /** 背包（含快捷栏/副手，{@code getContainerSize()} 覆盖全部格子）里的下界合金碎片总数。 */
    private static int countCurrency(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(Items.NETHERITE_SCRAP)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 从 0 号格开始扣，扣够即停。 */
    private static void removeCurrency(ServerPlayer player, int amount) {
        Inventory inventory = player.getInventory();
        int remaining = amount;
        for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(Items.NETHERITE_SCRAP)) {
                continue;
            }
            int take = Math.min(stack.getCount(), remaining);
            stack.shrink(take);
            remaining -= take;
        }
    }

    /** 原数退回；背包满了就掉在脚下（退款不能因为背包满而消失）。 */
    private static void refundCurrency(ServerPlayer player, int amount) {
        Inventory inventory = player.getInventory();
        int remaining = amount;
        while (remaining > 0) {
            int give = Math.min(remaining, SCRAP_STACK_SIZE);
            ItemStack stack = new ItemStack(Items.NETHERITE_SCRAP, give);
            if (!inventory.add(stack)) {
                player.drop(stack, false);
            }
            remaining -= give;
        }
    }
}
