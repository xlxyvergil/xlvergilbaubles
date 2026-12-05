package com.xlxyvergil.xlvergilbaubles.client;
import net.neoforged.neoforge.common.NeoForge;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
/**
 * 真我结界的落地视觉（仅客户端）：佩戴者脚下贴一朵缓慢自转的结界花朵，并在结界的
 * <b>服务端指定半径</b>处描一圈地面边界。
 *
 * <p>与旧实现的关键差别：半径不再查本地配置，而是用随包下发的那个值
 * （{@link ZhenWoBarrierClientData#radius(int, double)}）。服务端把半径从 64 改成 96，
 * 客户端这一帧画的就是 96——不存在「服务端范围内、客户端画在外面」的错位。</p>
 *
 * <p>整体画在地面：既挡不住视线，也不会「罩住半个屏幕」。位置每帧按
 * {@code getPosition(partialTick)} 取，人走到哪画到哪；剩余 tick 归零即停，最后 1 秒淡出。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class ZhenWoBarrierRenderer {

    /** 中心花朵贴图（同时也是真我结界的效果图标）；本模组未提供该贴图时自动只画环带。 */
    private static final ResourceLocation SIGIL =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "textures/mob_effect/zhen_wo_barrier.png");
    /** 中心花朵贴图半边长（格）：2.4×2.4。 */
    private static final float SIGIL_FLOWER_HALF = 1.2F;
    /** 真实作用半径处的地面边界。 */
    private static final float BOUNDARY_WIDTH = 0.40F;
    private static final float BOUNDARY_ALPHA = 0.95F;
    private static final int BOUNDARY_SEGMENTS = 192;
    /** 贴地花朵的抬升：压在方块上表面而不是浮空。 */
    private static final double FLOWER_LIFT = 0.02D;
    /** 远处边界的抬升更大：64 格外的深度精度不足以支撑 0.02 的偏移，会与地面打架。 */
    private static final double BOUNDARY_LIFT = 0.15D;
    private static final float PINK_RED = 1.0F;
    private static final float PINK_GREEN = 0.28F;
    private static final float PINK_BLUE = 0.78F;
    /** 纹章自转角速度（度/秒）。 */
    private static final float SIGIL_SPIN_PER_SECOND = 24.0F;
    /** 结束前的淡出时长（tick）。 */
    private static final float FADE_OUT_TICKS = 20.0F;
    /** 贴图是否存在：只在第一次用到时探一次，缺图就永久降级为「只画环带」。 */
    private static Boolean sigilAvailable;
    private ZhenWoBarrierRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }

        List<Player> wearers = new ArrayList<>();
        for (Player player : minecraft.level.players()) {
            if (player.isAlive() && ZhenWoBarrierClientData.ticksLeft(player.getId()) > 0) {
                wearers.add(player);
            }
        }
        if (wearers.isEmpty()) {
            return;
        }

        float fallbackRadius = fallbackRadius();
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        // 世界绝对坐标 → 相机相对坐标
        Vec3 camPos = event.getCamera().getPosition();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f base = poseStack.last().pose();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float spin = (minecraft.level.getGameTime() + partialTick) / 20.0F * SIGIL_SPIN_PER_SECOND;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        // 地面光环必须被地形正常遮挡
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        // 1) 服务端指定半径处的地面边界（纯几何）
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder rings = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Player wearer : wearers) {
            float fade = fadeOf(wearer);
            if (fade <= 0.0F) {
                continue;
            }
            double radius = ZhenWoBarrierClientData.radius(wearer.getId(), fallbackRadius);
            if (radius <= 0.0D) {
                continue;
            }
            Vec3 pos = wearer.getPosition(partialTick);
            Matrix4f boundary = new Matrix4f(base)
                    .translate((float) pos.x, (float) (pos.y + BOUNDARY_LIFT), (float) pos.z);
            appendFlatRing(rings, boundary, (float) radius, BOUNDARY_WIDTH, BOUNDARY_SEGMENTS,
                    BOUNDARY_ALPHA * fade);
        }
        BufferUploader.drawWithShader(rings.buildOrThrow());
        // 2) 中心花朵（贴图）
        if (sigilAvailable()) {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, SIGIL);
            BufferBuilder flowers = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Player wearer : wearers) {
                float fade = fadeOf(wearer);
                if (fade <= 0.0F) {
                    continue;
                }
                Vec3 pos = wearer.getPosition(partialTick);
                appendFlatFlower(flowers,
                        new Matrix4f(base).translate((float) pos.x, (float) (pos.y + FLOWER_LIFT + 0.004D), (float) pos.z),
                        SIGIL_FLOWER_HALF, -spin, 0.80F * fade);
            }
            BufferUploader.drawWithShader(flowers.buildOrThrow());
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    /**
     * 未收到服务端同步时的兜底半径：先看同步视图（已有则用），再退到本地配置。
     * 这只是在「还没同步」的极短窗口里不让圈消失，不是第二套真值。
     */
    private static float fallbackRadius() {
        double fallback = XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get();
        return (float) XlvbClientConfig.getDouble("zhen_wo.barrierRadius", fallback);
    }

    /** 贴图存在性探测（{@code ResourceManager#getResource} 在 1.20.1 返回 Optional，不抛 IOException）。 */
    private static boolean sigilAvailable() {
        if (sigilAvailable == null) {
            boolean present;
            try {
                present = Minecraft.getInstance().getResourceManager().getResource(SIGIL).isPresent();
            } catch (RuntimeException e) {
                present = false;
            }
            sigilAvailable = present;
            if (!present) {
                Xlvergilbaubles.LOGGER.warn("Missing texture {}; barrier will render as ground ring only", SIGIL);
            }
        }
        return sigilAvailable;
    }

    /** 剩余 tick 对应的整体透明度：最后 1 秒线性淡出，避免硬切。 */
    private static float fadeOf(Player wearer) {
        return Mth.clamp(ZhenWoBarrierClientData.ticksLeft(wearer.getId()) / FADE_OUT_TICKS, 0.0F, 1.0F);
    }

    /** 贴地环带：外圈略暗、内圈略亮。 */
    private static void appendFlatRing(BufferBuilder builder, Matrix4f mat,
                                       float radius, float width, int segments, float alpha) {
        float inner = Math.max(radius - width / 2.0F, 0.02F);
        float outer = radius + width / 2.0F;
        for (int i = 0; i < segments; i++) {
            double a1 = Math.PI * 2.0D * i / segments;
            double a2 = Math.PI * 2.0D * (i + 1) / segments;
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            float c2 = (float) Math.cos(a2);
            float s2 = (float) Math.sin(a2);
            flatVertex(builder, mat, c1 * outer, s1 * outer, alpha * 0.6F);
            flatVertex(builder, mat, c2 * outer, s2 * outer, alpha * 0.6F);
            flatVertex(builder, mat, c2 * inner, s2 * inner, alpha);
            flatVertex(builder, mat, c1 * inner, s1 * inner, alpha);
        }
    }

    private static void flatVertex(BufferBuilder builder, Matrix4f mat, float x, float z, float alpha) {
        builder.addVertex(mat, x, 0.0F, z).setColor(PINK_RED, PINK_GREEN, PINK_BLUE, alpha);
    }

    /** 贴地花朵：贴图四边形，绕 Y 轴自转。 */
    private static void appendFlatFlower(BufferBuilder builder, Matrix4f mat, float half,
                                         float spinDegrees, float alpha) {
        double rad = Math.toRadians(spinDegrees);
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);
        float[][] corners = {{-half, -half}, {half, -half}, {half, half}, {-half, half}};
        float[][] uvs = {{0.0F, 1.0F}, {1.0F, 1.0F}, {1.0F, 0.0F}, {0.0F, 0.0F}};
        for (int i = 0; i < 4; i++) {
            float x = corners[i][0] * cos - corners[i][1] * sin;
            float z = corners[i][0] * sin + corners[i][1] * cos;
            builder.addVertex(mat, x, 0.0F, z)
                    .setUv(uvs[i][0], uvs[i][1])
                    .setColor(1.0F, 1.0F, 1.0F, alpha)
                    ;
        }
    }
}
