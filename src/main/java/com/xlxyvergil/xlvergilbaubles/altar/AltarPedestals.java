package com.xlxyvergil.xlvergilbaubles.altar;

import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlock;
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
 * <p>基座不认识祭坛，由祭坛反向扫描 12 个固定坐标。位置写死，直接查
 * {@code getBlockEntity}，不做范围搜索。</p>
 *
 * <p>纯 vanilla（{@link Level}/{@link ServerLevel}/{@link ItemStack}），
 * 1.20.1 → 1.21.1 无 API 改动。</p>
 */
public final class AltarPedestals {

    /** 一个已放好的基座位。 */
    public record Slot(int index, BlockPos pos, AltarPedestalBlockEntity pedestal, ItemStack stack) {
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

    /**
     * 12 个固定格点是否都已经放上基座方块。
     *
     * <p>只管「结构摆齐没有」，不看槽里有没有东西 —— 设计图虚影的显隐条件就是这一条：
     * 摆齐之后玩家已经不需要照着虚影放方块了，再画就成了挡视线的线框。</p>
     */
    public static boolean allPlaced(Level level, BlockPos altarPos) {
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            if (!(level.getBlockState(AltarLayout.at(altarPos, i)).getBlock() instanceof AltarPedestalBlock)) {
                return false;
            }
        }
        return true;
    }

    /** 消耗掉这些基座上的物品。 */    public static void consume(ServerLevel level, List<Slot> slots) {
        for (Slot slot : slots) {
            slot.pedestal().extractAll();
            level.sendBlockUpdated(slot.pos(), level.getBlockState(slot.pos()),
                    level.getBlockState(slot.pos()), 3);
        }
    }
}
