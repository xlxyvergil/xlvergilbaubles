package com.xlxyvergil.xlvergilbaubles.util;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * 饰品发放的唯一入口。
 *
 * <p>两个方法从已删除的 {@code evolution.XlEvolutionExecutor#variantStack} / {@code #give}
 * 逐字搬过来；旧类随成就链一起删除，所以这里是现在<b>唯一</b>的「凭空发一件变体饰品」实现。</p>
 *
 * <p><b>1.21.1 迁移点</b>：</p>
 * <ul>
 *   <li>{@code ForgeRegistries.ITEMS#getValue(id)} → {@code BuiltInRegistries.ITEM#get(id)}；</li>
 *   <li>{@code CuriosApi#getCuriosInventory(entity)} 在 Curios 1.21.1 返回
 *       {@code Optional<ICuriosItemHandler>}（1.20.1 是 {@code LazyOptional}），
 *       所以没有 {@code .resolve()} 这一层；</li>
 *   <li>变体栈一律走 {@link VariantStacks#of}，NBT 写入由 tcclib 的 {@code ItemNbtHelper} 承担
 *       （1.21.1 的 {@code ItemStack} 已无 {@code setTag}）。</li>
 * </ul>
 */
public final class XlCurioDelivery {

    private XlCurioDelivery() {
    }

    /**
     * 按变体 id 构造一个干净的 stack：宿主物品来自变体 JSON 的 {@code icon}，NBT 只有变体两键。
     *
     * @param variantId 变体 id（裸路径或全 id 都接受）
     * @return 构造失败返回 {@link ItemStack#EMPTY}
     */
    public static ItemStack variantStack(@Nullable String variantId) {
        if (variantId == null || variantId.isBlank()) {
            return ItemStack.EMPTY;
        }
        VariantDefinition definition = VariantDatapackSource.get(variantId);
        if (definition == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][grant] 变体 {} 未在 curio_variants 中定义", variantId);
            return ItemStack.EMPTY;
        }
        Item hostItem = BuiltInRegistries.ITEM.get(definition.icon());
        if (hostItem == null || hostItem == Items.AIR) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][grant] 变体 {} 的 icon {} 不是已注册物品", variantId, definition.icon());
            return ItemStack.EMPTY;
        }
        // 变体契约：VariantStacks.of 解析或 NBT 回读失败时返回 EMPTY
        return VariantStacks.of(hostItem, definition.id().toString());
    }

    /**
     * 发放饰品：<b>先塞空饰品槽，槽满才进背包，背包也满则掉在脚下</b>。
     *
     * <p>遍历 {@code getCurios()} 的每个槽位类型，找第一个「空格且该物品能装」的槽位直接装上
     * （并走一次 {@code onEquip} 让属性/效果生效），只有所有槽位都不接受才回退到背包。</p>
     *
     * @param player 目标玩家
     * @param stack  要发的栈（空栈直接返回）
     */
    public static void give(ServerPlayer player, ItemStack stack) {
        if (player == null || stack.isEmpty()) {
            return;
        }
        if (giveToEquippedSlot(player, stack)) {
            return;
        }
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** 尝试把 stack 装进空的对应饰品槽；装上返回 true。 */
    private static boolean giveToEquippedSlot(ServerPlayer player, ItemStack stack) {
        var curiosInventory = CuriosApi.getCuriosInventory(player).orElse(null);
        if (curiosInventory == null) {
            return false;
        }
        for (var entry : curiosInventory.getCurios().entrySet()) {
            ICurioStacksHandler stacksHandler = entry.getValue();
            IDynamicStackHandler handler = stacksHandler.getStacks();
            for (int index = 0; index < handler.getSlots(); index++) {
                if (!handler.getStackInSlot(index).isEmpty()) {
                    continue;
                }
                SlotContext context = new SlotContext(entry.getKey(), player, index, false,
                        stacksHandler.hasCosmetic());
                if (!canEquip(stack, context)) {
                    continue;
                }
                ItemStack placed = stack.copy();
                handler.setStackInSlot(index, placed);
                if (placed.getItem() instanceof ICurioItem curio) {
                    curio.onEquip(context, ItemStack.EMPTY, placed);
                }
                CurioSearchHelper.invalidate(player);
                return true;
            }
        }
        return false;
    }

    /** 该物品能否装进这个槽位（与 Curios GUI 同源的判定）。 */
    private static boolean canEquip(ItemStack stack, SlotContext context) {
        return stack.getItem() instanceof ICurioItem curio && curio.canEquip(context, stack);
    }
}
