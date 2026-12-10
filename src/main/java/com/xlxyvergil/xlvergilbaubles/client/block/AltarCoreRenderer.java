package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.client.bedrock.SimpleBedrockModel;
import com.xlxyvergil.xlvergilbaubles.client.sound.AltarAmbientSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * 祭坛渲染：成型后整座 Bedrock 模型由这里一次画完，外加悬浮的金色自旋核心。
 *
 * <p>金色核心用 {@code entityTranslucent}（写深度）而不是 emissive 版本，才能挡住背后的模型；
 * 亮度靠顶点里写死的满亮度 {@code uv2}，与光照无关。整座模型用 {@code entityCutoutNoCull}：
 * 全是不透明方块贴图，半透明反而会排序抖动，保留双面才不至于背面视角消失。</p>
 */
public class AltarCoreRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {

    /** 核心贴图。 */
    public static final ResourceLocation TEXTURE =
            Xlvergilbaubles.id("textures/block/altar_core.png");

    /**
     * 整座结构的贴图：9 种方块材质烘焙出的 16×144 竖排 atlas。
     * 不能用方块图集 —— 每张贴图在其中的位置由运行期 {@code TextureAtlasSprite} 决定，写不进 .geo.json。
     */
    private static final ResourceLocation MODEL_TEXTURE =
            Xlvergilbaubles.id("textures/block/altar_model.png");

    /** 径向软辉光：光晕、光柱用。与法阵共用同一张，不属于任何材质图案。 */
    private static final ResourceLocation GLOW_TEX =
            Xlvergilbaubles.id("textures/block/altar/glow.png");

    /** 法阵外框（纯圆环）：复用为核心周围的轨道环图案。 */
    private static final ResourceLocation FRAME_TEX =
            Xlvergilbaubles.id("textures/block/altar/frame.png");

    /** 半边长 0.1875 格，即 6/16 的立方体。 */
    private static final float HALF = 0.1875F;

    /**
     * 根骨骼的固定纵向偏移（基岩版单位，16 单位 = 1 格）：所有根骨骼 pivotY 都是 0，
     * 因此每个骨骼都被抬到 24 单位，渲染时要按这个常量反向补偿。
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

    /** 整座模型的不透明色。 */
    private static final int OPAQUE_WHITE = 0xFFFFFFFF;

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

    /**
     * 占位方块实体的绘制：成型后的宿主格画整座模型，每格都补金色核心。
     */
    @Override
    public void render(T be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be instanceof AltarStructureBlockEntity altar) {
            if (altar.isRenderModel()) {
                // 环境音只在渲染宿主那格驱动：timer 只在那里推进
                AltarAmbientSound.update(altar);
                renderStructure(pose, buffers, light, overlay);
            }
            renderCore(altar.getLevel(), partialTick, altar.isRunning(), altar.getTimer(),
                    AltarStructureBlockEntity.TOTAL_TICKS, AltarStructureBlockEntity.FADE_TICKS,
                    AltarStructureBlockEntity.CORE_HEIGHT, pose, buffers, overlay);
        }
    }

    /**
     * 视锥包围盒。
     *
     * <p>1.21.1 的 {@code BlockEntity} 没有这个入口，包围盒改由渲染器声明：BER 默认只给 1×1×1，
     * 而整座结构跨 13×5×13，不扩的话视角一偏整座模型就被剔掉、选中框却还在。
     * 宿主格给大盒子（纵向要盖住悬在 {@code CORE_HEIGHT} 格高处的核心），其余 268 格保持一格，
     * 它们不画东西，正常剔除即可。</p>
     */
    @Override
    public AABB getRenderBoundingBox(T be) {
        if (be instanceof AltarStructureBlockEntity altar) {
            BlockPos pos = altar.getBlockPos();
            if (altar.isRenderModel()) {
                return new AABB(pos.getX() - 9, pos.getY() - 5, pos.getZ() - 9,
                        pos.getX() + 9, pos.getY() + Math.ceil(AltarStructureBlockEntity.CORE_HEIGHT) + 1,
                        pos.getZ() + 9);
            }
            return new AABB(altar.getBlockPos())
                    .inflate(0.0D, AltarStructureBlockEntity.CORE_HEIGHT + 1.0D, 0.0D);
        }
        return new AABB(be.getBlockPos());
    }

    /**
     * 画整座多方块结构：用 Bedrock 几何模型直接渲染。不用 {@code renderSingleBlock}（它会跳过
     * {@code RenderShape.ENTITYBLOCK_ANIMATED}，等于什么都不画），也不用 BakedQuad（背面会消失）。
     */
    private static void renderStructure(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        SimpleBedrockModel<Entity> model = AltarBedrockModel.get();
        if (model == null) {
            return;
        }
        pose.pushPose();
        /* ① 模型 y 向下，BER 没有 scale(-1,-1,1) 那一步，所以绕 Z 转 180 度；
         *    geo.x 是 -13..0（导出时镜像过），翻转后与 .nbt 同向。
         * ② 根骨骼被抬到 +24 单位，转 180 度后要让 geo y=0 落在本地 -3，故 y 平移 = 21。
         * ③ 模型按「1 单位 = 1 方块」建，加载器按规范除以 16，必须乘回 16。 */
        pose.translate(-6.0D, BONE_Y_PIVOT_UNITS - 3.0D, -6.0D);
        pose.scale(16.0F, 16.0F, 16.0F);
        pose.mulPose(Axis.ZN.rotationDegrees(180.0F));
        // 方块光照垫到 8：祭坛是魔法造物，夜里金块/钻石块不该糊成一团黑。
        int lit = LightTexture.pack(Math.max(LightTexture.block(light), 8), LightTexture.sky(light));
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(MODEL_TEXTURE));
        model.renderToBuffer(pose, buffer, lit, overlay, OPAQUE_WHITE);
        pose.popPose();
    }

    /**
     * 画悬浮的金色核心：一条体对角线竖直、绕这条轴自转的立方体。
     * 透明度为 0 时整个核心不画 —— 静息状态下祭坛上方应该是空的。
     */
    private static void renderCore(Level level, float partialTick, boolean running, int timer,
                                   int totalTicks, int fadeTicks, double coreHeight,
                                   PoseStack pose, MultiBufferSource buffers, int overlay) {
        float alpha = currentAlpha(running, timer, totalTicks, fadeTicks, partialTick);
        if (alpha <= 0.0F) {
            return;
        }
        long gameTime = level == null ? 0L : level.getGameTime();
        float time = gameTime + partialTick;
        float angle = time * DEGREES_PER_TICK * ACTIVE_SPIN_MULTIPLIER;
        // 呼吸与脉动：光晕亮度、核心尺寸共用，核心像一颗缓缓搏动的心脏
        float breathe = 0.8F + 0.2F * Mth.sin(time * 0.18F);
        float pulse = 1.0F + 0.05F * Mth.sin(time * 0.35F);
        // 吸收收尾（ABSORB_END）前后 8 tick 的白闪：材料被吞净的那一瞬间
        float flash = 0.0F;
        if (timer >= 0) {
            float d = Math.abs(timer + partialTick - AltarStructureBlockEntity.ABSORB_END);
            flash = Math.max(0.0F, 1.0F - d / 8.0F);
        }

        // ① 光柱：祭坛上方到核心上方的一束软光，两片正交，任何视角都有体积
        renderPillar(pose, buffers, coreHeight, alpha * breathe);

        // ② 内核：原图案、原姿态，只加一层脉动缩放
        pose.pushPose();
        pose.translate(0.5D, coreHeight, 0.5D);
        pose.scale(pulse, pulse, pulse);
        // 自转写在最外层，先转再摆姿态：立方体一条体对角线始终竖直
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        pose.mulPose(Axis.XP.rotationDegrees(DIAGONAL_TILT));
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        renderCube(pose, buffers.getBuffer(RenderType.entityTranslucent(TEXTURE)),
                CORE_RED, CORE_GREEN, CORE_BLUE, Math.round(MAX_ALPHA * alpha), overlay);
        pose.popPose();

        // ③ 外层能量壳：同一图案放大 1.45 倍、反向慢转、加法叠光 —— 核心自带一圈能量回声
        pose.pushPose();
        pose.translate(0.5D, coreHeight, 0.5D);
        float shell = 1.45F * pulse;
        pose.scale(shell, shell, shell);
        pose.mulPose(Axis.YP.rotationDegrees(-angle * 0.55F));
        pose.mulPose(Axis.XP.rotationDegrees(DIAGONAL_TILT));
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        renderCube(pose, buffers.getBuffer(SigilRenderTypes.sigilGlow(TEXTURE)),
                CORE_RED, CORE_GREEN, CORE_BLUE,
                Math.round((60.0F * breathe + 90.0F * flash) * alpha), overlay);
        pose.popPose();

        // ④ 光晕：永远正对相机的径向软光，闪光时变白变大
        pose.pushPose();
        pose.translate(0.5D, coreHeight, 0.5D);
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        int haloG = Math.round(CORE_GREEN + (255 - CORE_GREEN) * flash);
        int haloB = Math.round(CORE_BLUE + (255 - CORE_BLUE) * flash);
        drawGlowQuad(buffers, GLOW_TEX, pose, 0.95F * pulse * (1.0F + 0.6F * flash),
                CORE_RED, haloG, haloB, (0.30F * breathe + 0.5F * flash) * alpha);
        pose.popPose();

        // ⑤ 双轨道环：复用外框圆环图案，两条不同倾角、反向进动
        renderRing(pose, buffers, coreHeight, angle, 0.62F, 65.0F, 1.0F, alpha * 0.5F * breathe);
        renderRing(pose, buffers, coreHeight, angle, 0.80F, 115.0F, -1.0F, alpha * 0.4F * breathe);
    }

    /** 核心周围的一条轨道环：圆环图案倾斜放置，随自转进动。 */
    private static void renderRing(PoseStack pose, MultiBufferSource buffers, double coreHeight, float angle,
                                   float radius, float tilt, float dir, float alpha) {
        pose.pushPose();
        pose.translate(0.5D, coreHeight, 0.5D);
        pose.mulPose(Axis.YP.rotationDegrees(angle * 0.5F * dir));
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        pose.mulPose(Axis.ZP.rotationDegrees(angle * dir));
        drawGlowQuad(buffers, FRAME_TEX, pose, radius, CORE_RED, CORE_GREEN, CORE_BLUE, alpha);
        pose.popPose();
    }

    /** 祭坛 → 核心的竖直光柱：两片正交的拉伸辉光，中段最亮、两端淡出。 */
    private static void renderPillar(PoseStack pose, MultiBufferSource buffers, double coreHeight, float strength) {
        int a = Math.round(0.10F * strength * 255.0F);
        if (a <= 0) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(SigilRenderTypes.sigilGlow(GLOW_TEX));
        Matrix4f m = pose.last().pose();
        float x = 0.5F, z = 0.5F, w = 0.22F;
        float y0 = (float) coreHeight - 2.2F, y1 = (float) coreHeight + 0.9F;
        pillarQuad(vc, m, x - w, y0, z, x + w, y0, z, x + w, y1, z, x - w, y1, z, a);
        pillarQuad(vc, m, x, y0, z - w, x, y0, z + w, x, y1, z + w, x, y1, z - w, a);
    }

    private static void pillarQuad(VertexConsumer vc, Matrix4f m,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float x2, float y2, float z2, float x3, float y3, float z3, int a) {
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        float[][] p = {{x0, y0, z0}, {x1, y1, z1}, {x2, y2, z2}, {x3, y3, z3}};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(m, p[i][0], p[i][1], p[i][2])
                    .setColor(CORE_RED, CORE_GREEN, CORE_BLUE, a)
                    .setUv(uv[i][0], uv[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setUv2(FULL_LIGHT & 0xFFFF, FULL_LIGHT >>> 16);
        }
    }

    /** 加法辉光四边形（局部坐标，中心在原点）。 */
    private static void drawGlowQuad(MultiBufferSource buffers, ResourceLocation texture, PoseStack pose,
                                     float half, int r, int g, int b, float alpha) {
        int a = Math.round(alpha * 255.0F);
        if (a <= 0) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(SigilRenderTypes.sigilGlow(texture));
        Matrix4f m = pose.last().pose();
        float[][] uv = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        float[][] local = {{-half, half}, {-half, -half}, {half, -half}, {half, half}};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(m, local[i][0], local[i][1], 0.0F)
                    .setColor(r, g, b, a)
                    .setUv(uv[i][0], uv[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setUv2(FULL_LIGHT & 0xFFFF, FULL_LIGHT >>> 16);
        }
    }

    /** 当前透明度：仪式头尾各 {@code fadeTicks} 淡入淡出，中间满值；没在跑仪式时返回 0。 */
    private static float currentAlpha(boolean running, int timer, int totalTicks, int fadeTicks,
                                      float partialTick) {
        if (!running || timer < 0) {
            return 0.0F;
        }
        float t = timer + partialTick;
        float fadeIn = Mth.clamp(t / fadeTicks, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((totalTicks - t) / fadeTicks, 0.0F, 1.0F);
        return Math.min(fadeIn, fadeOut);
    }

    /**
     * 把立方体六个面写进指定缓冲。手写六面而不是用烘焙模型：省掉一个只为八个顶点存在的
     * block model 与烘焙开销。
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
