package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.client.sound.AltarAmbientSound;
import com.xlxyvergil.xlvergilbaubles.client.bedrock.SimpleBedrockModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;

/**
 * 祭坛上方悬浮的金色自旋核心：一条体对角线竖直、绕这条轴自转的立方体，只在仪式进行时出现。
 * 用 {@code entityTranslucent}（写深度）而不是 emissive 版本，核心才能挡住背后的方块模型；
 * 亮度靠顶点里写死的满亮度 {@code uv2}，与光照无关。
 */
public class AltarCoreRenderer implements BlockEntityRenderer<AltarStructureBlockEntity> {

    /** 核心贴图。 */
    public static final ResourceLocation TEXTURE =
            new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar_core.png");

    /**
     * 整座结构的贴图：从 {@code altar_geo_solid.bbmodel} 的 9 种方块材质烘焙出的 16×144 竖排 atlas。
     * 不能用方块图集 —— 每张贴图在其中的位置由运行期 {@code TextureAtlasSprite} 决定，写不进 .geo.json。
     */
    private static final ResourceLocation MODEL_TEXTURE =
            new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar_model.png");

    /** 半边长 0.1875 格，即 6/16 的立方体。 */
    private static final float HALF = 0.1875F;

    /**
     * {@code convertPivot} 给根骨骼的固定纵向偏移（基岩版单位，16 单位 = 1 格）：所有根骨骼
     * pivotY 都是 0，因此每个骨骼都被抬到 24 单位，渲染时要按这个常量反向补偿。
     */
    private static final double BONE_Y_PIVOT_UNITS = 24.0D;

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
     * 淡入 / 淡出各占多少 tick：直接取 {@link AltarStructureBlockEntity#FADE_TICKS}，
     * 与法阵、环境音共用一处常量，改时间轴时不会漏掉一处。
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
        }

        // 金色核心画在**宿主格**上（timer 只在那格），不能放进 isRenderModel 分支之后；
        // currentAlpha() 自带门槛：没跑仪式、非宿主格都返回 0，等于不画。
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
     * 画整座多方块结构：用 Bedrock 几何模型直接渲染。不用 {@code renderSingleBlock}（它会跳过
     * {@code RenderShape.ENTITYBLOCK_ANIMATED}，等于什么都不画），也不用 BakedQuad（背面会消失）。
     */
    private static void renderStructure(AltarStructureBlockEntity altar, PoseStack pose, MultiBufferSource buffers,
                                        int light, int overlay) {
        SimpleBedrockModel<Entity> model = AltarBedrockModel.get();
        if (model == null) {
            return;
        }
        pose.pushPose();
        /* ① 模型 y 向下，BER 没有 scale(-1,-1,1) 那一步，所以绕 Z 转 180 度；
         *    geo.x 是 -13..0（导出时镜像过），翻转后与 .nbt 同向。
         * ② 根骨骼被 convertPivot 抬到 +24 单位，转 180 度后要让 geo y=0 落在本地 -3，故 y 平移 = 21。
         * ③ 模型按「1 单位 = 1 方块」建，加载器按规范除以 16，必须乘回 16。 */
        pose.translate(-6.0D, BONE_Y_PIVOT_UNITS - 3.0D, -6.0D);
        pose.scale(16.0F, 16.0F, 16.0F);
        pose.mulPose(Axis.ZN.rotationDegrees(180.0F));
        // entityCutoutNoCull：结构全是实心方块贴图，不需要半透明排序（用 entityTranslucent
        // 反而会因为排序抖动出现面闪烁），NoCull 保留双面，背向视角也不会消失。
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(MODEL_TEXTURE));
        model.renderToBuffer(pose, buffer, light, overlay, 1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();
    }

    /**
     * 成型后必须关掉视锥剔除：模型跨 13 格、5 层高，而 BE 只挂在核心那一格，1.20.1 的 BER 用
     * 单方块包围盒判定，离远一点整座祭坛就被剔掉。{@code getRenderBoundingBox} 是 1.21 才有的接口。
     */
    @Override
    public boolean shouldRenderOffScreen(AltarStructureBlockEntity altar) {
        // 恒 true：isFormed() 是服务端同步过来的字段，刚进区块、丢包或重载时可能还是 false，
        // 那一瞬间整座模型会被剔掉。画不画由 render() 里的 isRenderModel() 决定。
        return true;
    }




    /**
     * 当前透明度：仪式头 {@link #FADE_TICKS} 淡入、末 {@link #FADE_TICKS} 淡出，中间满值；
     * 没在跑仪式时返回 0，整个核心不画。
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
     * 把立方体六个面写进指定缓冲。手写六面而不是用烘焙模型，省掉一个只为八个顶点存在的
     * block model 与烘焙开销。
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
