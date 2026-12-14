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
 * 祭坛的基座扫描：12 个固定坐标，直接查 {@code getBlockEntity}，不做范围搜索。
 * 未成型时基座是纯方块、没有方块实体；扫描到的 {@link AltarItemHolder} 只会是成型后的
 * {@code AltarStructureBlockEntity}。
 */
public final class AltarPedestals {

    /** 一个已放好的基座位。 */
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

    /** 仪式进行中基座上的「看得见」物品：来自宿主 BE 的幽灵快照，而不是真实 storedItem。 */
    public static List<Slot> ghostFilled(Level level, BlockPos altarPos, AltarStructureBlockEntity host) {
        List<Slot> out = new ArrayList<>();
        for (int k = 0; k < AltarLayout.SLOT_COUNT; k++) {
            ItemStack ghost = host.getRitualGhost(k);
            if (ghost.isEmpty()) {
                continue;
            }
            BlockPos pos = AltarLayout.at(altarPos, k);
            if (level.getBlockEntity(pos) instanceof AltarItemHolder holder) {
                out.add(new Slot(k, pos, holder, ghost));
            }
        }
        return out;
    }

    /**
     * 12 个固定格点是否都已经放上基座方块。
     *
     * <p>只管「结构摆齐没有」，不看槽里有没有东西 —— 设计图虚影的显隐条件就是这一条。</p>
     */
    public static boolean allPlaced(Level level, BlockPos altarPos) {
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            if (!(level.getBlockState(AltarLayout.at(altarPos, i)).getBlock() instanceof AltarPedestalBlock)) {
                return false;
            }
        }
        return true;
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
