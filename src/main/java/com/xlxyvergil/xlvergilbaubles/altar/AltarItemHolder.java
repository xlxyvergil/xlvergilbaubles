package com.xlxyvergil.xlvergilbaubles.altar;

import net.minecraft.world.item.ItemStack;

/**
 * 「能放一件物品的格子」的统一接口。
 *
 * <p>祭坛的两种形态都要提供这个能力，但实现类不同：</p>
 * <ul>
 *   <li>未成型 / 手工摆放时 —— {@code AltarPedestalBlockEntity}</li>
 *   <li>成型后整座结构 —— {@code AltarStructureBlockEntity}（12 个基座格）</li>
 * </ul>
 *
 * <p>配方匹配（{@code AltarRecipe#matchesPedestals}）只关心「哪几格放了什么」，
 * 不关心底下是哪种方块实体，所以抽成接口后成型前后可以共用同一套匹配与消耗逻辑。</p>
 */
public interface AltarItemHolder {

    /** 这一格当前放着的物品；空槽返回 {@link ItemStack#EMPTY}。 */
    ItemStack getStored();

    /** 取走并清空这一格的物品。 */
    ItemStack extractAll();

    /**
     * 仪式期间锁定这一格，禁止玩家取走材料。
     *
     * <p>默认空实现：成型后的结构方块本来就由整座祭坛统一管理，不需要逐格加锁。</p>
     */
    default void lock() {
    }

    /**
     * 仪式取料：和 {@link #extractAll()} 语义相同，单独留一个名字是为了让基座实现
     * 可以在「吸料」时做额外的视觉/音效处理。
     */
    default ItemStack extractForRitual() {
        return extractAll();
    }
}