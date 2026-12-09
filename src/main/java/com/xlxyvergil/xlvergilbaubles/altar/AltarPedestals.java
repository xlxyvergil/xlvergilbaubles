package com.xlxyvergil.xlvergilbaubles.altar;

import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlock;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 祭坛 12 个基座位的扫描。
 *
 * <p>位置由 {@link AltarLayout} 算出来，直接查 {@code getBlockEntity}，不做范围搜索。</p>
 *
 * <p><b>成型前后都能用</b>：未成型时每格是 {@code AltarPedestalBlockEntity}，成型后整座被替换成
 * {@code AltarStructureBlockEntity}。两者都实现 {@link AltarItemHolder}，所以这里的扫描、
 * 配方匹配和消耗逻辑对两种形态完全通用 —— 不需要两套代码。</p>
 */
public final class AltarPedestals {

    /** 一个基座位：序号、坐标、承载者（可能为空槽）、里面的物品。 */
    public record Slot(int index, BlockPos pos, AltarItemHolder holder, ItemStack stack) {
    }

    private AltarPedestals() {
    }

    /**
     * 扫描 12 个固定位置，返回所有存在的基座（包括空槽）。
     * 空槽也要返回：「缺基座」和「基座空着」对玩家是两种不同的提示。
     */
    public static List<Slot> scan(Level level, BlockPos altarPos) {
        List<Slot> found = new ArrayList<>(AltarLayout.SLOT_COUNT);
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            BlockPos pos = AltarLayout.at(altarPos, i);
            // 成型后是结构方块，成型前是基座方块；两者都实现 AltarItemHolder
            if (level.getBlockEntity(pos) instanceof AltarItemHolder holder) {
                found.add(new Slot(i, pos, holder, holder.getStored()));
            }
        }
        return found;
    }

    /** 只返回放了物品的基座。 */
    public static List<Slot> filled(Level level, BlockPos altarPos) {
        List<Slot> filled = new ArrayList<>();
        for (Slot slot : scan(level, altarPos)) {
            if (!slot.stack().isEmpty()) {
                filled.add(slot);
            }
        }
        return filled;
    }


    /** 消耗掉这些基座上的物品。 */
    public static void consume(ServerLevel level, List<Slot> slots) {
        for (Slot slot : slots) {
            slot.holder().extractAll();
            level.sendBlockUpdated(slot.pos(), level.getBlockState(slot.pos()),
                    level.getBlockState(slot.pos()), 3);
        }
    }
}