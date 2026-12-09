package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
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
 */
public class AltarCoreRenderer implements BlockEntityRenderer<AltarStructureBlockEntity> {

    /** 核心贴图。 */
    public static final ResourceLocation TEXTURE =
            new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar_core.png");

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
     * <p>淡出直接用 {@link AltarStructureBlockEntity#FADE_TICKS}，跟法阵与环境音对齐 —— 三处各写
     * 一个数字的话，改动仪式时间轴时必然漏掉一处，出现「法阵还在、核心先没了」。</p>
     */
    private static final int FADE_TICKS = AltarStructureBlockEntity.FADE_TICKS;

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
    public void render(AltarStructureBlockEntity altar, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        // 环境音跟着渲染帧同步：音量曲线在 AltarAmbientSound 内部推，这里只报状态
        AltarAmbientSound.update(altar);

        // 成型后整座结构由这里一次画完：方块自己全是 ENTITYBLOCK_ANIMATED，不渲染。
        if (altar.isRenderModel()) {
            renderStructure(altar, pose, buffers, light, overlay);
            return;
        }

        float alpha = currentAlpha(altar, partialTick);
        if (alpha <= 0.0F) {
            return;
        }

        long gameTime = altar.getLevel() == null ? 0L : altar.getLevel().getGameTime();
        float angle = (gameTime + partialTick) * DEGREES_PER_TICK * ACTIVE_SPIN_MULTIPLIER;

        pose.pushPose();
        pose.translate(0.5D, AltarStructureBlockEntity.CORE_HEIGHT, 0.5D);
        // 自转写在最外层，先转再摆姿态：立方体一条体对角线始终竖直
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        pose.mulPose(Axis.XP.rotationDegrees(DIAGONAL_TILT));
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));

        renderCube(pose, buffers.getBuffer(RenderType.entityTranslucent(TEXTURE)),
                CORE_RED, CORE_GREEN, CORE_BLUE, Math.round(MAX_ALPHA * alpha), overlay);

        pose.popPose();
    }

    /**
     * 画整座多方块结构。
     *
     * <p>模型坐标在出资产时被除过 16（Minecraft 方块模型的 {@code from/to} 必须落在 -16..32，
     * 而整座结构有 13 格宽），所以这里 scale(16) 放大回来。</p>
     *
     * <p>平移量：模型几何中心是 (6.5, 4, 6.5)，方块实体渲染原点在方块左下角、核心方块中心是
     * (0.5, 0, 0.5)，所以偏移 (0.5-6.5, -4, 0.5-6.5)。</p>
     */
    private static void renderStructure(AltarStructureBlockEntity altar, PoseStack pose, MultiBufferSource buffers,
                                        int light, int overlay) {
        net.minecraft.world.level.block.state.BlockState state =
                com.xlxyvergil.xlvergilbaubles.registry.XlBlocks.ALTAR_STRUCTURE.get().defaultBlockState();
        // renderSingleBlock / renderBatched 都会跳过 ENTITYBLOCK_ANIMATED 的方块（1.20.1 的
        // BlockRenderDispatcher 里写着 if (renderShape != INVISIBLE && renderShape !=
        // ENTITYBLOCK_ANIMATED)）。altar_structure 正是 ENTITYBLOCK_ANIMATED，直接调它等于
        // 什么都不画 —— 女仆不用它，而是直接用 Bedrock 模型 renderToBuffer 绕过这个判断。
        // 这里改成从 BakedModel 取 BakedQuad 逐个 putBulkData。
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        net.minecraft.client.resources.model.BakedModel model = minecraft.getBlockRenderer()
                .getBlockModelShaper().getBlockModel(state);
        net.minecraft.client.renderer.RenderType renderType =
                net.minecraft.client.renderer.RenderType.cutout();
        com.mojang.blaze3d.vertex.VertexConsumer buffer = buffers.getBuffer(renderType);
        pose.pushPose();
        pose.translate(0.5D - 6.5D, -4.0D, 0.5D - 6.5D);
        pose.scale(16.0F, 16.0F, 16.0F);
        com.mojang.blaze3d.vertex.PoseStack.Pose entry = pose.last();
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create();
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            for (net.minecraft.client.renderer.block.model.BakedQuad quad
                    : model.getQuads(state, direction, random)) {
                buffer.putBulkData(entry, quad, 1.0F, 1.0F, 1.0F, light, overlay);
            }
        }
        for (net.minecraft.client.renderer.block.model.BakedQuad quad : model.getQuads(state, null, random)) {
            buffer.putBulkData(entry, quad, 1.0F, 1.0F, 1.0F, light, overlay);
        }
        pose.popPose();
    }

    /**
     * 成型后必须关掉视锥剔除。
     *
     * <p>模型跨 13 格、5 层高，而方块实体只挂在核心那一格上 —— 1.20.1 的 BER 判定用的是
     * 单方块包围盒，离远一点整座祭坛就会被剔掉。{@code getRenderBoundingBox} 是 1.21 才有的
     * 接口，这里的等价开关就是让 {@code shouldRenderOffScreen} 返回 true（女仆的祭坛渲染器
     * 也这么写）。</p>
     */
    @Override
    public boolean shouldRenderOffScreen(AltarStructureBlockEntity altar) {
        // 恒 true —— 照女仆 TileEntityAltarRenderer#shouldRenderOffScreen。
        // 之前写的是 altar.isFormed()，而 isFormed() 是服务端同步过来的字段：刚进区块、
        // 同步包丢失、或者客户端重新加载时它可能还是 false，那一瞬间整座模型就被视锥剔除，
        // 表现为「某些情况下模型突然不显示」。恒 true 与渲染内容无关，由 render() 内部的
        // isRenderModel() 判断决定画不画。
        return true;
    }




    /**
     * 当前透明度：仪式头 {@link #FADE_TICKS} 淡入、末 {@link #FADE_TICKS} 淡出，中间满值。
     *
     * <p>没在跑仪式时直接返回 0，整个核心不画 —— 静息状态下祭坛上方应该是空的。</p>
     */
    private static float currentAlpha(AltarStructureBlockEntity altar, float partialTick) {
        if (!altar.isRunning()) {
            return 0.0F;
        }
        int timer = altar.getTimer();
        if (timer < 0) {
            return 0.0F;
        }
        float t = timer + partialTick;

        float fadeIn = Mth.clamp(t / FADE_TICKS, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((AltarStructureBlockEntity.TOTAL_TICKS - t) / FADE_TICKS, 0.0F, 1.0F);
        return Math.min(fadeIn, fadeOut);
    }

    /**
     * 把立方体六个面写进指定缓冲。
     *
     * <p>手写六个面而不是用烘焙模型：省掉一个只为八个顶点存在的 block model 与烘焙开销。</p>
     */
    private static void renderCube(PoseStack pose, VertexConsumer consumer,
                                   int red, int green, int blue, int alpha, int overlay) {
        Matrix4f matrix = pose.last().pose();
        for (int face = 0; face < FACES.length; face++) {
            float[] normal = NORMALS[face];
            for (int corner = 0; corner < 4; corner++) {
                float[] offset = CORNERS[FACES[face][corner]];
                consumer.vertex(matrix, offset[0], offset[1], offset[2])
                        .color(red, green, blue, alpha)
                        .uv(UVS[corner][0], UVS[corner][1])
                        .overlayCoords(overlay)
                        .uv2(FULL_LIGHT)
                        .normal(pose.last().normal(), normal[0], normal[1], normal[2])
                        .endVertex();
            }
        }
    }
}
