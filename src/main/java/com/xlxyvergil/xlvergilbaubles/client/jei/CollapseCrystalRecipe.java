package com.xlxyvergil.xlvergilbaubles.client.jei;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 崩坏结晶合成的 JEI 展示条目：结晶 + 同组 12 种素材 → 终章饰品。
 *
 * <p>纯展示数据，不参与配方判定（真正的判定在 {@code recipe.CollapseCrystalCraftRecipe}）。</p>
 *
 * @param crystal   输入结晶（干净 stack）
 * @param materials 该组 12 种素材（从 tag 展开的宿主物品）
 * @param output    终章饰品（带变体 NBT）
 */
public record CollapseCrystalRecipe(ItemStack crystal, List<ItemStack> materials, ItemStack output) {
}
