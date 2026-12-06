package com.xlxyvergil.xlvergilbaubles.altar;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 祭坛对「脚下那座信标」的检查。
 *
 * <p>合成的前提是三件事同时成立：</p>
 * <ol>
 *   <li>祭坛正下方是信标方块；</li>
 *   <li>信标有 <b>4 级</b> 金字塔底座（9×9 / 7×7 / 5×5 / 3×3）；</li>
 *   <li>信标<b>已被激活</b>（有光柱、选过效果）。</li>
 * </ol>
 *
 * <p>流程：玩家摆好材料、在信标 GUI 里选好效果，再右键祭坛放入目标物，此时读到「已激活」
 * 才开始合成；结束时把信标打回未激活状态。</p>
 */
public final class AltarStructure {

    /** 满级信标需要 4 层。 */
    public static final int FULL_LEVEL = 4;

    private AltarStructure() {
    }

    /** 祭坛正下方的信标方块实体；没有就返回 null。 */
    public static BeaconBlockEntity beaconUnder(Level level, BlockPos altarPos) {
        BlockPos below = altarPos.below();
        if (!level.getBlockState(below).is(Blocks.BEACON)) {
            return null;
        }
        return level.getBlockEntity(below) instanceof BeaconBlockEntity beacon ? beacon : null;
    }

    /** 脚下有信标，且已经满级。 */
    public static boolean hasFullBeacon(Level level, BlockPos altarPos) {
        BeaconBlockEntity beacon = beaconUnder(level, altarPos);
        return beacon != null && pyramidLevels(level, altarPos.below()) >= FULL_LEVEL;
    }

    /**
     * 自己数信标金字塔有几层。
     *
     * <p>{@code BeaconBlockEntity} 的 {@code levels} 字段和 {@code getLevels()} 都是私有的，
     * 1.20.1 没有公开读取入口，所以这里按原版规则重算一遍：</p>
     * <ul>
     *   <li>第 i 层在信标下方 i 格，边长 {@code 2i+1}；</li>
     *   <li>整层必须填满，且方块要在 {@code BlockTags.BEACON_BASE_BLOCKS} 里；</li>
     *   <li>同一层只能是<b>同一种</b>方块，换了就截止。</li>
     * </ul>
     */
    public static int pyramidLevels(Level level, BlockPos beaconPos) {
        int levels = 0;
        for (int layer = 1; layer <= FULL_LEVEL; layer++) {
            int y = beaconPos.getY() - layer;
            net.minecraft.world.level.block.Block palette = null;
            boolean ok = true;
            for (int dx = -layer; dx <= layer && ok; dx++) {
                for (int dz = -layer; dz <= layer && ok; dz++) {
                    BlockPos p = new BlockPos(beaconPos.getX() + dx, y, beaconPos.getZ() + dz);
                    BlockState state = level.getBlockState(p);
                    if (!state.is(net.minecraft.tags.BlockTags.BEACON_BASE_BLOCKS)) {
                        ok = false;
                    } else if (palette == null) {
                        palette = state.getBlock();
                    } else if (state.getBlock() != palette) {
                        ok = false;
                    }
                }
            }
            if (!ok) {
                break;
            }
            levels = layer;
        }
        return levels;
    }

    /**
     * 信标已经启动过：玩家在 GUI 里选过效果。
     *
     * <p>1.20.1 的 {@code BeaconBlockEntity} 没有公开读取效果等级的入口，{@code getBeamSections()}
     * 是给渲染器用的光柱分段、服务端侧为空，拿它判断会让仪式在专用服务器上永远起不来。
     * 唯一可靠来源是私有的 {@code primaryPower} 字段，这里反射读一次并缓存句柄。</p>
     */
    public static boolean isBeaconActive(Level level, BlockPos altarPos) {
        BeaconBlockEntity beacon = beaconUnder(level, altarPos);
        if (beacon == null) {
            return false;
        }
        try {
            // 字段类型是 MobEffect：非空即表示玩家选过效果
            return PRIMARY_POWER.get(beacon) != null;
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    private static final java.lang.reflect.Field PRIMARY_POWER = findPrimaryPower();

    private static java.lang.reflect.Field findPrimaryPower() {
        try {
            var f = BeaconBlockEntity.class.getDeclaredField("primaryPower");
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    /**
     * 把信标打回「未启动」。
     *
     * <p>{@code BeaconBlockEntity} 没有公开的「清除光柱」方法，字段是私有的。
     * 最稳的做法是原地重建方块：等级会在下一次 {@code updateShape} 里重算，
     * 光柱因为没有任何效果而清空。代价是信标里存的矿物会没，这正是预期行为：
     * 那些矿物是合成的一次性代价。</p>
     */
    public static void resetBeacon(Level level, BlockPos altarPos) {
        BlockPos below = altarPos.below();
        if (!level.getBlockState(below).is(Blocks.BEACON)) {
            return;
        }
        level.setBlockAndUpdate(below, Blocks.BEACON.defaultBlockState());
    }
}
