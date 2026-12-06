package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * 设计图标下的祭坛位置，以及「从基座往上找祭坛」这段纯逻辑。
 *
 * <p><b>为什么单独拆一个类：</b>{@link AltarBlueprintClient} 要渲染，必然引用
 * {@code Minecraft} / {@code ClientLevel}；而 {@code AltarBlueprintItem} 在通用侧，
 * 一旦它的字节码里出现对 {@code AltarBlueprintClient} 的调用，专用服务器加载这个物品时
 * 就会顺着方法体把客户端类一起载入，Forge 的 {@code RuntimeDistCleaner} 会直接
 * 抛 {@code Attempted to load class net/minecraft/client/multiplayer/ClientLevel for invalid dist}。</p>
 *
 * <p>把「存一个方块坐标」和「扫一格范围内的祭坛」这种不碰任何客户端类型的逻辑搬到这里，
 * 物品类就只依赖本类，服务端能安全加载；真正的渲染仍然留在只有客户端才会碰的
 * {@link AltarBlueprintClient} 里。</p>
 */
public final class BlueprintState {

    /** 被标记的祭坛坐标；换维度或重进存档会失效，这是有意的。 */
    @Nullable
    private static BlockPos target;

    private BlueprintState() {
    }

    public static void setTarget(@Nullable BlockPos pos) {
        target = pos == null ? null : pos.immutable();
    }

    @Nullable
    public static BlockPos getTarget() {
        return target;
    }

    /**
     * 从点到的方块周围找祭坛。
     *
     * <p>基座与祭坛同高（{@code PEDESTAL_Y_OFFSET = 0}），但基座环半径有 6 格，
     * 所以横向要扫满 ±6；纵向顺带看一格上下，防止玩家点在基座顶面或祭坛侧面。
     */
    @Nullable
    public static BlockPos findAltarAbove(@Nullable Level level, BlockPos from) {
        if (level == null) {
            return null;
        }
        for (int dy = -1; dy <= 2; dy++) {
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -6; dz <= 6; dz++) {
                    BlockPos p = from.offset(dx, dy, dz);
                    if (level.getBlockState(p).is(XlBlocks.ALTAR.get())) {
                        return p;
                    }
                }
            }
        }
        return null;
    }
}
