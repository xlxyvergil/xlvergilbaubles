package com.xlxyvergil.xlvergilbaubles.client.jei;

import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 进化路径的 JEI 展示条目：源饰品 + 崩坏结晶 → 进化产物，并在底部标注解锁它的成就。
 *
 * <p>纯展示数据，不参与铁砧判定（真正的判定在 {@code evolution.XlEvolutionExecutor#onAnvilUpdate}）。</p>
 *
 * @param from          源饰品（带变体 NBT 的 stack）
 * @param to            进化产物（带变体 NBT 的 stack）
 * @param achievementId 解锁该进化的成就 id；联动链没有独立成就，为 {@code null}
 */
public record EvolutionRecipe(ItemStack from, ItemStack to, @Nullable String achievementId) {
}
