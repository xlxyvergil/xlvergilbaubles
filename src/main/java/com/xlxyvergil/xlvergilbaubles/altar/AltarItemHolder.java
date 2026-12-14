package com.xlxyvergil.xlvergilbaubles.altar;

import net.minecraft.world.item.ItemStack;

/**
 * 「能放一件物品的格子」的统一接口。
 *
 * <p>成型后两种形态都由 {@code AltarStructureBlockEntity} 承载：基座格的物品记在各自 BE 的
 * {@code storedItem}，核心格的目标物记在宿主 BE 的 {@code target}。</p>
 *
 * <p>配方匹配（{@code AltarRecipe#matchesPedestals}）只关心「哪几格放了什么」，
 * 不关心底下是哪种方块实体，所以抽成接口后匹配与消耗逻辑共用一套。</p>
 *
 * <p>仪式期间基座的取放由 {@code AltarStructureBlock} 的 {@code isRunning()} 守卫拒绝，
 * 接口本身不提供逐格加锁。</p>
 */
public interface AltarItemHolder {

    /** 这一格当前放着的物品；空槽返回 {@link ItemStack#EMPTY}。 */
    ItemStack getStored();

    /** 取走并清空这一格的物品。 */
    ItemStack extractAll();

    /**
     * 仪式取料：和 {@link #extractAll()} 语义相同，单独留一个名字是为了让基座实现
     * 可以在「吸料」时做额外的视觉/音效处理。
     */
    default ItemStack extractForRitual() {
        return extractAll();
    }
}
