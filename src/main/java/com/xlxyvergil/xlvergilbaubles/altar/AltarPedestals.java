package com.xlxyvergil.xlvergilbaubles.altar;

import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 祭坛的基座扫描。
 *
 * <p>和 Goety 的做法一样：基座不认识祭坛，由祭坛反向扫描固定坐标。
 * 区别是我们<b>不做 17³ 的范围搜索</b>——12 个位置是写死的，
 * 直接查 12 次 {@code getBlockEntity} 就够，没有性能债。</p>
 */
public final class AltarPedestals {

    /** 一个已放好的基座位。 */
    public record Slot(int index, BlockPos pos, AltarPedestalBlockEntity pedestal, ItemStack stack) {
    }

    private AltarPedestals() {
    }

    /**
     * 扫描 12 个固定位置，返回<b>所有</b>存在的基座（包括空槽）。
     *
     * <p>空槽也要返回，因为「缺基座」和「基座空着」对玩家是两种不同的提示。</p>
     */
    public static List<Slot> scan(Level level, BlockPos altarPos) {
        List<Slot> found = new ArrayList<>(AltarLayout.SLOT_COUNT);
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            BlockPos pos = AltarLayout.at(altarPos, i);
            if (level.getBlockEntity(pos) instanceof AltarPedestalBlockEntity pedestal) {
                found.add(new Slot(i, pos, pedestal, pedestal.getStored()));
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
            slot.pedestal().extractAll();
            level.sendBlockUpdated(slot.pos(), level.getBlockState(slot.pos()),
                    level.getBlockState(slot.pos()), 3);
        }
    }
}
