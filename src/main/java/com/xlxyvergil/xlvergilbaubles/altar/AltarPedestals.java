package com.xlxyvergil.xlvergilbaubles.altar;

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
 * <p><b>只有成型后的祭坛才扫得到东西</b>：未成型时基座是纯方块（没有方块实体），成型后整座被替换成
 * {@code AltarStructureBlockEntity} —— 所以这里扫到的 {@link AltarItemHolder} 只会是它。
 * 扫描、配方匹配和消耗逻辑都只认该接口，不关心底下是哪种方块实体。</p>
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
            // 只有成型后的结构方块才带方块实体（未成型时基座是纯方块，这里查不到东西）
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

    /** 消耗掉这些基座上的物品。 */
    public static void consume(ServerLevel level, List<Slot> slots) {
        for (Slot slot : slots) {
            slot.holder().extractAll();
            level.sendBlockUpdated(slot.pos(), level.getBlockState(slot.pos()),
                    level.getBlockState(slot.pos()), 3);
        }
    }
}
