package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarBlockEntity;
import com.xlxyvergil.xlvergilbaubles.client.sound.AltarAmbientSound;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 祭坛上方悬浮的金色自旋核心。
 *
 * <p>一条体对角线竖直、绕这条轴自转的立方体，只有仪式进行时才出现，前后各有一小段
 * 透明度淡入淡出。形态与泰辛工作台的核心一致，颜色换成金色，用来当「材料被抽向哪里」的终点。</p>
 *
 * <p><b>为什么用 {@code entityTranslucent} 而不是 {@code entityTranslucentEmissive}</b>：
 * 后者只写颜色不写深度，核心后面的方块模型会直接透出来，看着像一块玻璃；
 * 前者写深度，核心能正常挡住背后的东西。亮度不是问题 —— 顶点里已经写死了满亮度
 * 的 {@code uv2}，在哪儿都亮。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code BlockEntityRenderer#render} 签名不变
 * （{@code (T, float partialTick, PoseStack, MultiBufferSource, int light, int overlay)}）。
 * {@code BlockEntity#getRenderBoundingBox} 在 1.21.1 已从 BlockEntity 删除，
 * 这里改用 NeoForge 的 {@link BlockEntityRenderer#getRenderBoundingBox} 覆写，
 * 几何仍读 {@link AltarBlockEntity#getRenderBoundingBox()}（BE 侧保留的普通方法）。</p>
 */
public class AltarCoreRenderer implements BlockEntityRenderer<AltarBlockEntity> {

    /** 核心贴图。 */
    public static final ResourceLocation TEXTURE =
            Xlvergilbaubles.id("textures/block/altar_core.png");

    /** 半边长 0.1875 格，即 6/16 的立方体。 */
    private static final float HALF = 0.1875F;

    /** 每 tick 旋转角度，静息一圈约 3.75 秒。 */
    private static final float DEGREES_PER_TICK = 1.6F;

    /** 仪式进行中的自转倍率，让核心看起来「被激活」了。 */
    private static final float ACTIVE_SPIN_MULTIPLIER = 3.0F;

    /** 让立方体一条体对角线立起来的俯仰角，54.7356 度即 atan(根号 2)。 */
    private static final float DIAGONAL_TILT = -54.7356F;

    /** 固定满亮度，核心不被方块光照压暗。 */
    private static final int FULL_LIGHT = 0xF000F0;

    /** 核心金色：暖调，比纯黄更接近金锭的高光。 */
    private static final int CORE_RED = 255;
    private static final int CORE_GREEN = 196;
    private static final int CORE_BLUE = 72;

    /** 完全不透明时的 alpha，留一点余量让边缘有玻璃感。 */
    private static final int MAX_ALPHA = 235;

    /**
     * 淡入 / 淡出各占多少 tick。
     *
     * <p>淡出直接用 {@link AltarBlockEntity#FADE_TICKS}，跟法阵与环境音对齐 —— 三处各写
     * 一个数字的话，改动仪式时间轴时必然漏掉一处，出现「法阵还在、核心先没了」。
     */
    private static final int FADE_TICKS = AltarBlockEntity.FADE_TICKS;

    /** 立方体 8 个顶点坐标。 */
    private static final float[][] CORNERS = {
            {-HALF, -HALF, -HALF}, {HALF, -HALF, -HALF}, {HALF, HALF, -HALF}, {-HALF, HALF, -HALF},
            {-HALF, -HALF, HALF}, {HALF, -HALF, HALF}, {HALF, HALF, HALF}, {-HALF, HALF, HALF}
    };

    /** 每个面的四个顶点（从面外看是逆时针），与 {@link #NORMALS} 一一对应。 */
    private static final int[][] FACES = {
            {4, 5, 6, 7}, {1, 0, 3, 2}, {5, 1, 2, 6}, {0, 4, 7, 3}, {7, 6, 2, 3}, {0, 1, 5, 4}
    };

    /** 六个面的法线。 */
    private static final float[][] NORMALS = {
            {0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}
    };

    /** 每面四个顶点的 UV。 */
    private static final float[][] UVS = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};

    public AltarCoreRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(AltarBlockEntity altar, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        // 环境音跟着渲染帧同步：音量曲线在 AltarAmbientSound 内部推，这里只报状态
        AltarAmbientSound.update(altar);

        float alpha = currentAlpha(altar, partialTick);
        if (alpha <= 0.0F) {
            return;
        }

        long gameTime = altar.getLevel() == null ? 0L : altar.getLevel().getGameTime();
        float angle = (gameTime + partialTick) * DEGREES_PER_TICK * ACTIVE_SPIN_MULTIPLIER;

        pose.pushPose();
        pose.translate(0.5D, AltarBlockEntity.CORE_HEIGHT, 0.5D);
        // 自转写在最外层，先转再摆姿态：立方体一条体对角线始终竖直
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        pose.mulPose(Axis.XP.rotationDegrees(DIAGONAL_TILT));
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));

        renderCube(pose, buffers.getBuffer(RenderType.entityTranslucent(TEXTURE)),
                CORE_RED, CORE_GREEN, CORE_BLUE, Math.round(MAX_ALPHA * alpha), overlay);

        pose.popPose();
    }

    /** 1.21.1：包围盒改由渲染器声明（BlockEntity 侧同名方法已非覆写）。 */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(AltarBlockEntity altar) {
        return altar.getRenderBoundingBox();
    }

    /**
     * 当前透明度：仪式头 {@link #FADE_TICKS} 淡入、末 {@link #FADE_TICKS} 淡出，中间满值。
     *
     * <p>没在跑仪式时直接返回 0，整个核心不画 —— 静息状态下祭坛上方应该是空的。</p>
     */
    private static float currentAlpha(AltarBlockEntity altar, float partialTick) {
        if (!altar.isRunning()) {
            return 0.0F;
        }
        int timer = altar.getTimer();
        if (timer < 0) {
            return 0.0F;
        }
        float t = timer + partialTick;

        float fadeIn = Mth.clamp(t / FADE_TICKS, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((AltarBlockEntity.TOTAL_TICKS - t) / FADE_TICKS, 0.0F, 1.0F);
        return Math.min(fadeIn, fadeOut);
    }

    /**
     * 把立方体六个面写进指定缓冲。
     *
     * <p>手写六个面而不是用烘焙模型：省掉一个只为八个顶点存在的 block model 与烘焙开销。</p>
     *
     * <p><b>1.21.1</b>：顶点写入改为 {@code addVertex(...).setColor/setUv/setOverlay/setUv2/setNormal}，
     * 不再有 {@code endVertex()}。</p>
     */
    private static void renderCube(PoseStack pose, VertexConsumer consumer,
                                   int red, int green, int blue, int alpha, int overlay) {
        Matrix4f matrix = pose.last().pose();
        for (int face = 0; face < FACES.length; face++) {
            float[] normal = NORMALS[face];
            for (int corner = 0; corner < 4; corner++) {
                float[] offset = CORNERS[FACES[face][corner]];
                consumer.addVertex(matrix, offset[0], offset[1], offset[2])
                        .setColor(red, green, blue, alpha)
                        .setUv(UVS[corner][0], UVS[corner][1])
                        .setOverlay(overlay)
                        .setUv2(FULL_LIGHT & 0xFFFF, FULL_LIGHT >>> 16)
                        .setNormal(pose.last(), normal[0], normal[1], normal[2]);
            }
        }
    }
}
