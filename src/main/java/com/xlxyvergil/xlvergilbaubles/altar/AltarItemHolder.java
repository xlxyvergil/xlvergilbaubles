package com.xlxyvergil.xlvergilbaubles.altar;

import net.minecraft.world.item.ItemStack;

/**
 * 「能放一件物品的格子」的统一接口：配方匹配只关心哪几格放了什么，不关心底下是哪种方块实体。
 * 未成型时由基座方块实体实现，成型后由整座结构的占位方块实体实现。
 */
public interface AltarItemHolder {

    /** 这一格当前放着的物品；空槽返回 {@link ItemStack#EMPTY}。 */
    ItemStack getStored();

    /** 取走并清空这一格的物品。 */
    ItemStack extractAll();

    /** 仪式期间锁定这一格，禁止外部取放。 */
    default void lock() {
    }

    /** 仪式取料：语义同 {@link #extractAll()}，单独留一个名字给基座做额外的视觉处理。 */
    default ItemStack extractForRitual() {
        return extractAll();
    }
}
