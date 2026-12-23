package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 祭坛整座模型走世界渲染事件时的「每帧决策」：哪些宿主该画、画在哪个体积里、用什么光照与变换。
 *
 * <p>这里只做纯计算（AABB / 视锥 / 距离 / 矩阵），不调用 OpenGL、不取 Minecraft 单例，
 * 因此可以在无头 JVM 里用真实 {@link Frustum} 与 {@link PoseStack} 做针对性回归。</p>
 *
 * <h3>为什么不再靠 BlockEntityRenderer</h3>
 * <p>整座祭坛由 269 个占位方块实体组成，模型却只在其中一格（宿主）上。RuOK 一类模组按
 * 「距相机最近的 N 个方块实体」做限额，宿主排不进前 N 时渲染器根本不会被调用；Embeddium/Oculus 的
 * 区块剔除也可能拿默认 1×1×1 包围盒裁掉跨 13×5×13 的整座模型。世界渲染事件不经过这条调度，
 * 由本类按完整模型包围盒统一判定，每帧每个宿主至多返回一次。</p>
 */
public final class AltarWorldRenderPlan {

    /** 模型渲染距离（格，水平方向、按完整 AABB 最近点计），与法阵 / 常驻特效的 128 格一致。 */
    public static final double MAX_RENDER_DISTANCE = 128.0D;

    /**
     * 结构模型在宿主方块空间里的偏移（格）。
     *
     * <p>只跟 {@code altar.geo.json} 的原点位置有关：模型按「1 单位 = 1 方块」建（x/z 为 -13..0、
     * 根骨骼 pivotY 全 0），先把原点挪到方块中心（-6 抵消 x/z 的 -13..0 区间），y 用 -3 让模型底面
     * 贴在宿主格下方三格。与旧 BER 路径逐字相同。</p>
     */
    public static final double MODEL_OFFSET_X = -6.0D;
    public static final double MODEL_OFFSET_Y = -3.0D;
    public static final double MODEL_OFFSET_Z = -6.0D;

    /**
     * 模型尺度补偿：{@code altar.geo.json} 按「1 单位 = 1 方块」建，而 Bedrock 规范是
     * 「16 单位 = 1 方块」，库会把坐标除以 16，这里乘回去。与旧 BER 路径逐字相同。
     */
    public static final float MODEL_SCALE = 16.0F;

    /** 模型方块光照的下限：祭坛是魔法造物，夜里金块 / 钻石块不该糊成一团黑。 */
    public static final int MIN_MODEL_BLOCK_LIGHT = 8;

    /**
     * 可见体积：覆盖整座 13×5×13 模型与悬在 {@code CORE_HEIGHT} 处的金色核心 / 光晕 / 轨道环。
     * x/z 半宽 9（模型居中于宿主、半径约 7，留 2 格余量）；y 向下 5 格盖住底座，向上到
     * {@code CORE_HEIGHT + 1.7}（光晕在闪光时半径最大约 1.6 格）。只在视锥判定里使用，
     * 不影响任何顶点坐标。
     */
    private static final double BOUNDS_HALF_WIDTH = 9.0D;
    private static final double BOUNDS_MIN_Y = -5.0D;
    private static final double BOUNDS_ABOVE_CORE = 1.7D;

    private AltarWorldRenderPlan() {
    }

    /** 宿主格对应的世界坐标可见体积（完整模型 + 核心特效的保守包围盒）。 */
    public static AABB renderBounds(BlockPos hostPos) {
        double minX = hostPos.getX() - BOUNDS_HALF_WIDTH;
        double minY = hostPos.getY() + BOUNDS_MIN_Y;
        double minZ = hostPos.getZ() - BOUNDS_HALF_WIDTH;
        double maxX = hostPos.getX() + BOUNDS_HALF_WIDTH;
        double maxY = hostPos.getY() + AltarStructureBlockEntity.CORE_HEIGHT + BOUNDS_ABOVE_CORE;
        double maxZ = hostPos.getZ() + BOUNDS_HALF_WIDTH;
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * 宿主资格：任一条件不满足都不画。
     * <ul>
     *   <li>{@code removed}：BE 已被移除 / 拆除；</li>
     *   <li>{@code sameLevel}：BE 属于当前客户端世界（换维度 / 换存档后旧世界的条目不算）；</li>
     *   <li>{@code renderModel}：这一格是且仍是模型宿主（其余 268 格为 false）；</li>
     *   <li>{@code loaded}：所在区块仍处于已加载状态；</li>
     *   <li>{@code attached}：世界里该坐标上的方块实体仍然是这一个实例（没被替换 / 拆除）。</li>
     * </ul>
     */
    public static boolean eligibleHost(boolean removed, boolean sameLevel, boolean renderModel,
                                       boolean loaded, boolean attached) {
        return !removed && sameLevel && renderModel && loaded && attached;
    }

    /** 相机到完整 AABB 的水平最近距离不超过 {@link #MAX_RENDER_DISTANCE}。 */
    public static boolean withinRenderRange(AABB bounds, Vec3 camera) {
        double dx = camera.x < bounds.minX ? bounds.minX - camera.x
                : (camera.x > bounds.maxX ? camera.x - bounds.maxX : 0.0D);
        double dz = camera.z < bounds.minZ ? bounds.minZ - camera.z
                : (camera.z > bounds.maxZ ? camera.z - bounds.maxZ : 0.0D);
        return dx * dx + dz * dz <= MAX_RENDER_DISTANCE * MAX_RENDER_DISTANCE;
    }

    /**
     * 完整 AABB 在渲染距离内，且与当前帧视锥相交（保守判定：相交或包含都算可见）。
     * {@code frustum} 为 {@code null}（个别渲染管线/兼容层取不到视锥）时只做距离判定，宁画勿漏。
     */
    public static boolean isVisible(AABB bounds, Vec3 camera, @Nullable Frustum frustum) {
        if (!withinRenderRange(bounds, camera)) {
            return false;
        }
        return frustum == null || frustum.isVisible(bounds);
    }

    /**
     * 本帧要画的宿主快照（每帧现算、不跨帧缓存）。
     *
     * <p>按引用去重：同一个实例即使被重复登记也只返回一次，保证「每帧每宿主至多绘制一次」；
     * 资格不符（已拆除 / 未加载 / 非宿主 / 旧世界）或不在视野、超出渲染距离的条目直接跳过。</p>
     */
    public static <T> List<T> visibleHosts(Iterable<T> tracked,
                                           Predicate<? super T> eligible,
                                           Function<? super T, AABB> boundsOf,
                                           Vec3 camera,
                                           @Nullable Frustum frustum) {
        List<T> visible = new ArrayList<>();
        Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (T candidate : tracked) {
            if (candidate == null || !seen.add(candidate)) {
                continue;
            }
            if (!eligible.test(candidate)) {
                continue;
            }
            AABB bounds = boundsOf.apply(candidate);
            if (bounds == null || !isVisible(bounds, camera, frustum)) {
                continue;
            }
            visible.add(candidate);
        }
        return visible;
    }

    /** 模型顶点光照：与旧 BER 路径相同，方块光至少垫到 {@link #MIN_MODEL_BLOCK_LIGHT}，天空光原样保留。 */
    public static int modelLight(int packedLight) {
        return LightTexture.pack(Math.max(LightTexture.block(packedLight), MIN_MODEL_BLOCK_LIGHT),
                LightTexture.sky(packedLight));
    }

    /** 把模型变换（先偏移再 16 倍放大）追加到 {@code pose} 上；调用方负责 push/pop。 */
    public static void applyModelTransform(PoseStack pose) {
        pose.translate(MODEL_OFFSET_X, MODEL_OFFSET_Y, MODEL_OFFSET_Z);
        pose.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
    }
}
