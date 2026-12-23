package com.xlxyvergil.xlvergilbaubles.client.block;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.client.sound.AltarAmbientSound;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 祭坛整座结构与金色核心的客户端绘制入口。
 *
 * <p>不再是 {@code BlockEntityRenderer}：整座祭坛有 269 个占位方块实体，而模型只挂在宿主那一格。
 * RuOK 等模组会按「距离相机最近的 N 个方块实体」限额跳过渲染器，宿主可能被跳过、整座模型随之消失。
 * 现在由 {@link AltarSigilClient} 在 {@code RenderLevelStageEvent.AFTER_BLOCK_ENTITIES} 里对已加载宿主
 * 每帧至多调用一次 {@link #renderHost}，不经过方块实体渲染调度，也不存在第二条绘制路径会双画。</p>
 *
 * <p>金色核心：一条体对角线竖直、绕这条轴自转的立方体，只在仪式进行时出现。
 * 用 {@code entityTranslucent}（写深度）而不是 emissive 版本，核心才能挡住背后的方块模型；
 * 亮度靠顶点里写死的满亮度 {@code uv2}，与光照无关。</p>
 */
public final class AltarCoreRenderer {

    /** 核心贴图。 */
    public static final ResourceLocation TEXTURE =
            new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar_core.png");

    /**
     * 整座结构的贴图：从 {@code altar_geo_solid.bbmodel} 的 9 种方块材质烘焙出的 16×144 竖排 atlas。
     * 不能用方块图集 —— 每张贴图在其中的位置由运行期 {@code TextureAtlasSprite} 决定，写不进 .geo.json。
     */
    private static final ResourceLocation MODEL_TEXTURE =
            new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar_model.png");

    /** 径向软辉光：光晕、光柱用。与法阵共用同一张，不属于任何材质图案。 */
    private static final ResourceLocation GLOW_TEX =
            new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar/glow.png");

    /** 法阵外框（纯圆环）：复用为核心周围的轨道环图案。 */
    private static final ResourceLocation FRAME_TEX =
            new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar/frame.png");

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

    private AltarCoreRenderer() {
    }

    /**
     * 世界渲染事件入口：由 {@link AltarSigilClient} 对每个「已加载、仍是宿主、本帧可见」的祭坛
     * 每帧调用一次。
     *
     * <p>{@code pose} 已由调用方平移到「相机为原点」的世界坐标，这里再平移到宿主方块原点，
     * 之后模型与核心的局部变换与旧 {@code BlockEntityRenderer#render} 收到的坐标系完全一致；
     * {@code light} 由调用方用 {@code LevelRenderer.getLightColor(level, hostPos)} 取得，也与旧
     * {@code BlockEntityRenderDispatcher} 的取法一致。</p>
     */
    public static void renderHost(AltarStructureBlockEntity altar, float partialTick, PoseStack pose,
                                  MultiBufferSource buffers, int light, int overlay) {
        // 世界事件循环已按宿主过滤；这里再守一道，保证误传非宿主时也不会多画一座模型。
        if (!altar.isRenderModel()) {
            return;
        }
        BlockPos pos = altar.getBlockPos();
        pose.pushPose();
        try {
            pose.translate(pos.getX(), pos.getY(), pos.getZ());
            // 成型后整座结构由这里一次画完：方块自己全是 ENTITYBLOCK_ANIMATED，不渲染。
            // 环境音跟着渲染帧同步：音量曲线在 AltarAmbientSound 内部推，这里只报状态。
            // 只由宿主格驱动 —— 其余 268 格不参与这条渲染通路。
            AltarAmbientSound.update(altar);
            renderStructure(pose, buffers, light, overlay);
            renderCore(altar, partialTick, pose, buffers, overlay);
        } finally {
            pose.popPose();
        }
    }

    /**
     * 金色核心（宿主的仪式计时器驱动）。{@code currentAlpha()} 自带门槛：没跑仪式时返回 0，整个核心不画。
     */
    private static void renderCore(AltarStructureBlockEntity altar, float partialTick, PoseStack pose,
                                   MultiBufferSource buffers, int overlay) {
        float alpha = currentAlpha(altar, partialTick);
        if (alpha <= 0.0F) {
            return;
        }

        long gameTime = altar.getLevel() == null ? 0L : altar.getLevel().getGameTime();
        float time = gameTime + partialTick;
        float angle = time * DEGREES_PER_TICK * ACTIVE_SPIN_MULTIPLIER;
        // 呼吸与脉动：光晕亮度、核心尺寸共用，核心像一颗缓缓搏动的心脏
        float breathe = 0.8F + 0.2F * Mth.sin(time * 0.18F);
        float pulse = 1.0F + 0.05F * Mth.sin(time * 0.35F);
        // 吸收收尾（ABSORB_END）前后 8 tick 的白闪：材料被吞净的那一瞬间
        float flash = 0.0F;
        int timer = altar.getTimer();
        if (timer >= 0) {
            float d = Math.abs(timer + partialTick - AltarStructureBlockEntity.ABSORB_END);
            flash = Math.max(0.0F, 1.0F - d / 8.0F);
        }

        // ① 光柱：祭坛上方到核心上方的一束软光，两片正交，任何视角都有体积
        renderPillar(pose, buffers, alpha * breathe);

        // ② 内核：原图案、原姿态，只加一层脉动缩放
        pose.pushPose();
        pose.translate(0.5D, AltarStructureBlockEntity.CORE_HEIGHT, 0.5D);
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
        pose.translate(0.5D, AltarStructureBlockEntity.CORE_HEIGHT, 0.5D);
        float shell = 1.45F * pulse;
        pose.scale(shell, shell, shell);
        pose.mulPose(Axis.YP.rotationDegrees(-angle * 0.55F));
        pose.mulPose(Axis.XP.rotationDegrees(DIAGONAL_TILT));
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        // 外壳走 sigilGlow（POSITION_TEX_COLOR：Position → UV0 → Color），与内核的 entityTranslucent
        // 格式不同，不能共用按 NEW_ENTITY 顺序写顶点的 renderCube，改用同序的 renderGlowCube。
        renderGlowCube(pose, buffers.getBuffer(SigilRenderTypes.sigilGlow(TEXTURE)),
                CORE_RED, CORE_GREEN, CORE_BLUE,
                Math.round((60.0F * breathe + 90.0F * flash) * alpha), overlay);
        pose.popPose();

        // ④ 光晕：永远正对相机的径向软光，闪光时变白变大
        pose.pushPose();
        pose.translate(0.5D, AltarStructureBlockEntity.CORE_HEIGHT, 0.5D);
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        int haloG = Math.round(CORE_GREEN + (255 - CORE_GREEN) * flash);
        int haloB = Math.round(CORE_BLUE + (255 - CORE_BLUE) * flash);
        drawGlowQuad(buffers, GLOW_TEX, pose, 0.95F * pulse * (1.0F + 0.6F * flash),
                CORE_RED, haloG, haloB, (0.30F * breathe + 0.5F * flash) * alpha);
        pose.popPose();

        // ⑤ 双轨道环：复用外框圆环图案，两条不同倾角、反向进动
        renderRing(pose, buffers, angle, 0.62F, 65.0F, 1.0F, alpha * 0.5F * breathe);
        renderRing(pose, buffers, angle, 0.80F, 115.0F, -1.0F, alpha * 0.4F * breathe);
    }

    /** 核心周围的一条轨道环：圆环图案倾斜放置，随自转进动。 */
    private static void renderRing(PoseStack pose, MultiBufferSource buffers, float angle,
                                   float radius, float tilt, float dir, float alpha) {
        pose.pushPose();
        pose.translate(0.5D, AltarStructureBlockEntity.CORE_HEIGHT, 0.5D);
        pose.mulPose(Axis.YP.rotationDegrees(angle * 0.5F * dir));
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        pose.mulPose(Axis.ZP.rotationDegrees(angle * dir));
        drawGlowQuad(buffers, FRAME_TEX, pose, radius, CORE_RED, CORE_GREEN, CORE_BLUE, alpha);
        pose.popPose();
    }

    /** 祭坛 → 核心的竖直光柱：两片正交的拉伸辉光，中段最亮、两端淡出。 */
    private static void renderPillar(PoseStack pose, MultiBufferSource buffers, float strength) {
        int a = Math.round(0.10F * strength * 255.0F);
        if (a <= 0) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(SigilRenderTypes.sigilGlow(GLOW_TEX));
        Matrix4f m = pose.last().pose();
        float x = 0.5F, z = 0.5F, y0 = 2.3F, y1 = 5.4F, w = 0.22F;
        pillarQuad(vc, m, x - w, y0, z, x + w, y0, z, x + w, y1, z, x - w, y1, z, a);
        pillarQuad(vc, m, x, y0, z - w, x, y0, z + w, x, y1, z + w, x, y1, z - w, a);
    }

    private static void pillarQuad(VertexConsumer vc, Matrix4f m,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float x2, float y2, float z2, float x3, float y3, float z3, int a) {
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        float[][] p = {{x0, y0, z0}, {x1, y1, z1}, {x2, y2, z2}, {x3, y3, z3}};
        // sigilGlow 用 POSITION_TEX_COLOR：顶点必须按 Position → UV0 → Color 写入。
        for (int i = 0; i < 4; i++) {
            vc.vertex(m, p[i][0], p[i][1], p[i][2])
                    .uv(uv[i][0], uv[i][1])
                    .color(CORE_RED, CORE_GREEN, CORE_BLUE, a)
                    .endVertex();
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
        // sigilGlow 用 POSITION_TEX_COLOR：顶点必须按 Position → UV0 → Color 写入。
        for (int i = 0; i < 4; i++) {
            vc.vertex(m, local[i][0], local[i][1], 0.0F)
                    .uv(uv[i][0], uv[i][1])
                    .color(r, g, b, a)
                    .endVertex();
        }
    }
    /**
     * 画整座多方块结构：用 SimpleBedrockModel 库直接渲染。不用 {@code renderSingleBlock}
     * （它会跳过 {@code RenderShape.ENTITYBLOCK_ANIMATED}，等于什么都不画），也不用 BakedQuad（背面会消失）。
     *
     * <h3>坐标系为什么只剩两行变换</h3>
     * <p>旧实现（自带一套解析器）要三件事一起做才能把模型摆正：
     * 绕 Z 转 180 度补 y 轴方向、把根骨骼的 +24 单位补偿回去、再把被 /16 缩小的模型乘回 16 倍。
     * 官方库把前两件都吃进了解析层（{@code part.x = -pivot[0]} 做左手系→右手系转换，
     * 根骨骼 pivot 不再套实体的 24 单位约定），所以这里只剩「模型自身尺度」这一件事。</p>
     *
     * <h3>为什么还留着 scale(16)</h3>
     * <p>{@code altar.geo.json} 是按「1 单位 = 1 方块」建的，而 Bedrock 规范是「16 单位 = 1 方块」，
     * 库按规范除以 16 之后模型只有 13/16 格宽，必须乘回来。等模型在 Blockbench 里
     * 按标准尺度重建后，这三行连同常量一起删掉即可（官方示例只写 {@code translate(0.5, 0, 0.5)}）。</p>
     */
    private static void renderStructure(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BedrockModel model = AltarBedrockModels.get();
        if (model == null) {
            return;
        }
        pose.pushPose();
        try {
            // 模型偏移与 16 倍尺度补偿：常量与旧 BER 路径逐字相同，统一收在 AltarWorldRenderPlan。
            AltarWorldRenderPlan.applyModelTransform(pose);
            // 方块光照垫到 8：祭坛是魔法造物，夜里金块/钻石块不该糊成一团黑。
            int lit = AltarWorldRenderPlan.modelLight(light);
            // 四边形面走 entityCutoutNoCull（双面、不半透明排序；用 entityTranslucent 反而会因为
            // 排序抖动出现面闪烁）；per-face UV 的三角形面需要库自带的 polyMesh 渲染类型，两者分别提交。
            RenderType quadType = RenderType.entityCutoutNoCull(MODEL_TEXTURE);
            RenderType triType = BedrockModelRenderTypes.polyMeshCutout(MODEL_TEXTURE);
            model.renderToBuffer(pose, buffers, quadType, triType, lit, overlay);
        } finally {
            pose.popPose();
        }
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

    /**
     * 加法辉光能量壳的立方体：目标消费者是 {@link SigilRenderTypes#sigilGlow} 的
     * {@code POSITION_TEX_COLOR}（Position → UV0 → Color），与上面 {@link #renderCube} 面向的
     * {@code entityTranslucent}（Position → Color → UV0 → UV1 → UV2 → Normal）元素顺序不同。
     * 1.20.1 的 {@code BufferBuilder} 按格式顺序收顶点，乱序会抛
     * {@code Not filled all elements of the vertex}，所以单独成方法并按 位置 → UV0 → 颜色 写入。
     * 该格式不含 UV2 / overlay / 法线，不再写那几项。
     */
    private static void renderGlowCube(PoseStack pose, VertexConsumer consumer,
                                       int red, int green, int blue, int alpha, int overlay) {
        Matrix4f matrix = pose.last().pose();
        for (int face = 0; face < FACES.length; face++) {
            for (int corner = 0; corner < 4; corner++) {
                float[] offset = CORNERS[FACES[face][corner]];
                consumer.vertex(matrix, offset[0], offset[1], offset[2])
                        .uv(UVS[corner][0], UVS[corner][1])
                        .color(red, green, blue, alpha)
                        .endVertex();
            }
        }
    }
}
