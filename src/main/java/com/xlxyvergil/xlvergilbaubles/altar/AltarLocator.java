package com.xlxyvergil.xlvergilbaubles.altar;

import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 从「任意一个基座」反查它所属的祭坛。
 *
 * <p>祭坛本身占据方块坐标 {@code p}，12 个基座在 {@link AltarLayout} 的环形格点上，
 * 相对祭坛的水平偏移最大 6 格、Y 偏移在 -1~+2 之间。玩家右键基座时，以被点的基座
 * 为原点扫这个包围盒，第一个命中的祭坛方块就是它所属的祭坛。</p>
 *
 * <p>本类在通用包，不引用任何客户端类型（同 {@code AltarSigilClient} 的 dist 约束）。</p>
 */
public final class AltarLocator {

    /** 从基座反查祭坛时的水平扫描半径（{@link AltarLayout#OFFSETS} 里最大偏移是 6）。 */
    private static final int RADIUS_XZ = 6;
    private static final int MIN_DY = -1;
    private static final int MAX_DY = 2;

    private AltarLocator() {
    }

    /**
     * 找到离 {@code origin} 最近的祭坛（在基座反查包围盒内）。
     *
     * @return 祭坛方块坐标；找不到返回 {@code null}
     */
    @Nullable
    public static BlockPos findAltarNear(Level level, BlockPos origin) {
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        // 由近及远：先看同层，再看下方，最后看上方，命中即停
        for (int dy = 0; dy <= MAX_DY; dy++) {
            if (probeRing(level, origin, probe, dy)) {
                return probe.immutable();
            }
        }
        for (int dy = MIN_DY; dy < 0; dy++) {
            if (probeRing(level, origin, probe, dy)) {
                return probe.immutable();
            }
        }
        return null;
    }

    /** 是否就是祭坛方块本身。 */
    /**
     * 这一格是不是这座祭坛的核心格 —— 成型前后都要能认出来。
     *
     * <p>两种状态的核心格完全不同，不能用同一个判定：</p>
     * <ul>
     *   <li>未成型：方块是 {@code altar}，<b>没有方块实体</b></li>
     *   <li>成型后：整座换成 {@code altar_structure}，核心格是 {@code renderModel = true} 的那一格</li>
     * </ul>
     *
     * <p>以前这里写成「有 BE 且是 ALTAR 方块」，两个条件互相排斥，结果永远 false。</p>
     */
    public static boolean isAltar(Level level, BlockPos pos) {
        if (level.getBlockState(pos).is(XlBlocks.ALTAR.get())) {
            return true;   // 未成型
        }
        return level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be
                && be.isRenderModel();   // 成型后：模型宿主就是原核心格
    }

    /**
     * 扫第 {@code dy} 层：从中心往外一圈圈扩，命中第一个就返回 {@code true}。
     *
     * <p>{@code probe} 命中后会保留命中坐标，调用方直接 {@code immutable()} 取走。</p>
     */
    private static boolean probeRing(Level level, BlockPos origin, BlockPos.MutableBlockPos probe, int dy) {
        for (int r = 0; r <= RADIUS_XZ; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    // 只检查当前这一圈，内圈由更小的 r 处理过
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    probe.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (isAltar(level, probe)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
