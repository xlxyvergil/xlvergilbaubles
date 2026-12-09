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

    /**
     * 整座结构的贴图 —— 由 {@code bake_altar_atlas.py} 从 {@code altar_geo_solid.bbmodel}
     * 的 9 种方块材质烘焙出的 16×144 竖排 atlas。
     *
     * <p>为什么不用原版方块贴图集（{@code textures/atlas/blocks.png}）：Bedrock 的
     * {@code RenderType} 直接按 UV 采样贴图，而方块图集里每张贴图的位置由
     * {@code TextureAtlasSprite} 在运行期决定，写不进 {@code .geo.json}。自己烘一张
     * atlas 才能把「台阶是平滑石英、柱子是石英柱侧 + 黑曜石、核心是石英顶面、金块点缀」
     * 这些材质固定下来。</p>
     */
    private static final ResourceLocation MODEL_TEXTURE =
            new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar_model.png");

    /** 半边长 0.1875 格，即 6/16 的立方体。 */
    private static final float HALF = 0.1875F;

    /**
     * {@code AbstractBedrockEntityModel#convertPivot} 给根骨骼的固定纵向偏移，单位是
     * 基岩版模型单位（16 单位 = 1 格）。我们的 {@code altar.geo.json} 所有根骨骼 pivotY
     * 都是 0，所以每个骨骼都被抬到 {@code 24 - 0 = 24} 单位。渲染时要按这个常量反向补偿。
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
        }

        // 金色自旋核心必须画在**宿主格**上（仪式 timer 只存在于那一格），所以不能写在
        // 上面那个 isRenderModel() 分支的 return 之后 —— 那样它在成型后永远不会出现。
        // currentAlpha() 自带门槛：没在跑仪式时返回 0，非宿主格也是 0，等于不画。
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
     * 画整座多方块结构 —— 照女仆 {@code TileEntityAltarRenderer}，用 Bedrock 几何模型直接渲染。
     *
     * <p>为什么不用 {@code renderSingleBlock}：{@code BlockRenderDispatcher.renderSingleBlock}
     * 会跳过 {@code RenderShape.ENTITYBLOCK_ANIMATED} 的方块，altar_structure 正是这个类型，
     * 调用等于什么都不画。</p>
     *
     * <p>为什么不用 BakedQuad：方块模型的 quad 面朝向固定，从背面看时法线朝外、光照反向，
     * 会出现「背向视角模型消失」。Bedrock 模型由 {@code SimpleBedrockModel.renderToBuffer}
     * 自己按顶点写数据，配合 {@code RenderType.entityTranslucent}（双面）和女仆完全一致。</p>
     */
    private static void renderStructure(AltarStructureBlockEntity altar, PoseStack pose, MultiBufferSource buffers,
                                        int light, int overlay) {
        SimpleBedrockModel<Entity> model = AltarBedrockModel.get();
        if (model == null) {
            return;
        }
        pose.pushPose();
        // —— 坐标换算，逐条对应女仆 TileEntityAltarRenderer ——
        //
        // 1) 基岩版模型是「y 向下」的实体模型坐标系。LivingEntityRenderer 渲染模型前会先
        //    乘一个 poseStack.scale(-1,-1,1)，而 BlockEntityRenderer 没有这一步，所以
        //    直接把 Bedrock 模型塞进 BER 会上下颠倒。女仆的解法就是自己补上
        //    poseStack.mulPose(Axis.ZN.rotationDegrees(180))（等价于 scale(-1,-1,1)），
        //    这里照抄。顺便：我们的 geo.json x 是 -13..0（Blockbench 导出时镜像过），
        //    这次 180 度又把 x 翻回去，两个镜像相消，方向和 .nbt 一致。
        //
        // 2) AbstractBedrockEntityModel 的 convertPivot 对根骨骼返回 24 - pivotY，
        //    我们的模型所有根骨骼 pivotY 都是 0，所以每个骨骼先被抬到 +24 单位
        //    （= 1.5 格，女仆那份模型正好靠 translate(0,-1.5,…) 抵消）。上面的
        //    180 度把 +24 变成 -24，要让模型底面（geo y=0）落在本地 y=-3
        //    （渲染宿主是模板 (6,3,6)，模板 y=0 即本地 -3），于是 y 平移 = -3 + 24 = 21。
        //
        // 3) 这份 geo.json 是「1 单位 = 1 方块」建的（每个方块 size 都是 1），而加载器按
        //    基岩版规范一律除以 16，所以载入后模型只有 13/16 格大，必须再乘回 16。
        //    x/z 在乘回 16 之后正好是 0..13，减去 6 就落到本地的 -6..7。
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
