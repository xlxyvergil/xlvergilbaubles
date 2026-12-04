package com.xlxyvergil.xlvergilbaubles.recipe;

import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.util.CollapseCrystalData;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 纠缠之缘复制配方：1 个纠缠之缘 + 1 件「可复制饰品」→ 该饰品的一份完整副本（旧工程
 * {@code tcc:JiuChanZhiYuanCraftRecipe} 逐条照抄）。
 *
 * <p><b>可复制的判定</b>：目标饰品必须落在崩坏结晶素材 tag 里，即
 * {@link CollapseCrystalData#groupOf(ItemStack)} 非 {@code null}（真我组 12 种 / 黑渊白花组 12 种，
 * 共 24 个宿主）。终章本体 {@code zhen_wo}、{@code heiyuan_baihua} 本身不在 tag 内，因此天然不可复制
 * ——不是特判排除，而是 tag 决定的。</p>
 *
 * <p><b>消耗语义</b>：{@link #getRemainingItems} 把纠缠之缘格子清空、其余格子原样返还。
 * 净效果 = 消耗 1 个纠缠之缘，得到目标饰品的副本（原饰品不消失）。产物走
 * {@code copy()}，所以<b>NBT 全部保留</b>（变体键、绑定、进度）。</p>
 *
 * <p><b>为什么是无参 {@link CustomRecipe}：</b>配方 JSON 里只有 {@code "type"}，没有 ingredients——
 * 「目标饰品」完全由 tag 在运行时决定，shaped/shapeless 表达不出来。</p>
 */
public class JiuChanZhiYuanCraftRecipe extends CustomRecipe {

    public JiuChanZhiYuanCraftRecipe(ResourceLocation id) {
        super(id, CraftingBookCategory.MISC);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        ItemStack entanglement = ItemStack.EMPTY;
        ItemStack target = ItemStack.EMPTY;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(XlItems.JIU_CHAN_ZHI_YUAN.get())) {
                // 两个纠缠之缘说不清该消耗哪一个，直接不命中
                if (!entanglement.isEmpty()) {
                    return false;
                }
                entanglement = stack;
            } else if (CollapseCrystalData.groupOf(stack) != null) {
                // 两件可复制饰品同样说不清复制哪一件
                if (!target.isEmpty()) {
                    return false;
                }
                target = stack;
            } else {
                // 有杂物（含真我 / 黑渊白花本体）：合成台里放杂物不该命中本配方
                return false;
            }
        }
        return !entanglement.isEmpty() && !target.isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registryAccess) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (CollapseCrystalData.groupOf(stack) != null) {
                ItemStack result = stack.copy();
                result.setCount(1);
                return result;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        // 最少也要 1 纠缠之缘 + 1 目标饰品；2×1 是能装下两者的最小网格
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return XlRecipes.JIU_CHAN_ZHI_YUAN_CRAFT.get();
    }

    /** 只消耗纠缠之缘，其余格子（含作为模板的目标饰品）原样返还。 */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer container) {
        NonNullList<ItemStack> remaining =
                NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty() || stack.is(XlItems.JIU_CHAN_ZHI_YUAN.get())) {
                continue;
            }
            remaining.set(i, stack.copy());
        }
        return remaining;
    }
}
