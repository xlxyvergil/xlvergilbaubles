package com.xlxyvergil.xlvergilbaubles.client.item;

import com.github.mcmodderanchor.simplebedrockmodel.v1.client.renderer.BedrockModelRenderTypes;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.block.SigilRenderTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * 崩坏结晶物品渲染：基岩魔方壳 + 中心发光球面板。
 *
 * <p>球不做球面网格：用永远朝向相机的径向渐变面板（祭坛核心光晕的同款画法），
 * 从六个面洞看进去都是同一张完整球面，深粉外环烘焙在贴图里。
 * 外围卫星碎块按设计交给粒子特效，不在本渲染器内。</p>
 */
public class CollapseCrystalItemRenderer extends BlockEntityWithoutLevelRenderer {

    /** 魔方壳贴图图集（64x64：侧/顶/底三 tile）。 */
    private static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "textures/item/collapse_crystal_3d.png");

    /** 球面贴图：白心 + 斑点 + 深粉外环。 */
    private static final ResourceLocation ORB =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "textures/item/collapse_crystal_orb.png");

    /** 径向软辉光：复用祭坛那张。 */
    private static final ResourceLocation GLOW =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "textures/block/altar/glow.png");

    /** 辉光面板半边长（格）。 */
    private static final float GLOW_HALF = 0.46F;

    /** 辉光 alpha：加法叠光，不要太冲。 */
    private static final int GLOW_ALPHA = 110;

    /** 球半径（格）：4.2 模型单位 / 16，略大于洞宽，嵌在洞里。 */
    private static final float SPHERE_R = 4.2F / 16.0F;
    private static final int RINGS = 10;
    private static final int SEGS = 16;
    /** 单位球顶点 [环][段] = {ux,uy,uz,u,v}；等距柱状 UV，+Z 赤道对贴图白心。 */
    private static final float[][][] SPH = new float[RINGS + 1][SEGS][5];

    static {
        for (int i = 0; i <= RINGS; i++) {
            double phi = Math.PI * i / RINGS;
            for (int j = 0; j < SEGS; j++) {
                double theta = 2 * Math.PI * j / SEGS;
                SPH[i][j][0] = (float) (Math.sin(phi) * Math.sin(theta));
                SPH[i][j][1] = (float) Math.cos(phi);
                SPH[i][j][2] = (float) (Math.sin(phi) * Math.cos(theta));
                SPH[i][j][3] = (float) (0.5 + theta / (2 * Math.PI));
                SPH[i][j][4] = (float) (phi / Math.PI);
            }
        }
    }

    public CollapseCrystalItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                             MultiBufferSource buffers, int light, int overlay) {
        BedrockModel model = CollapseCrystalBedrockModel.get();
        if (model == null) {
            return;
        }
        pose.pushPose();
        // ItemRenderer 统一 translate(-0.5,-0.5,-0.5)：原版箱类 BER 画在 0..1 格空间靠它居中；
        // 我们的 geo 以原点为中心，先 +0.5 补进 0..1 空间，否则整体偏左下半格
        pose.translate(0.5, 0.5, 0.5);
        // builtin/entity 不读模型 JSON 的 display（原版盾牌/床同例），逐上下文自写变换
        applyDisplayTransform(pose, context);
        // 自发光：能量造物不吃环境光，满亮渲染（与祭坛核心 FULL_LIGHT 同判据）。
        int lit = LightTexture.FULL_BRIGHT;
        model.renderToBuffer(pose, buffers,
                RenderType.entityCutoutNoCull(ATLAS), BedrockModelRenderTypes.polyMeshCutout(ATLAS),
                lit, overlay);

        // 中心真球：手写 UV 球顶点流（bedrock 编解码器不导出 mesh，故不放 geo）
        // 统一透明粉：走 translucent 让贴图 alpha 生效（cutout 不混合）
        renderSphere(pose, buffers.getBuffer(RenderType.entityTranslucent(ORB)), overlay);

        // 辉光：朝向相机的面板。物品空间已带视角/展示旋转，先抵消再套相机朝向，否则侧看是一条线
        pose.pushPose();
        Quaternionf rot = pose.last().pose().getUnnormalizedRotation(new Quaternionf());
        pose.mulPose(rot.conjugate());
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        drawQuad(pose, buffers.getBuffer(SigilRenderTypes.sigilGlow(GLOW)), GLOW_HALF, GLOW_ALPHA,
                OverlayTexture.NO_OVERLAY, false);
        pose.popPose();
        pose.popPose();
    }

    /** 手写 UV 球：双面 cutout，法线取单位径向，满亮。 */
    private static void renderSphere(PoseStack pose, VertexConsumer vc, int overlay) {
        Matrix4f m = pose.last().pose();
        for (int i = 0; i < RINGS; i++) {
            for (int j = 0; j < SEGS; j++) {
                int j2 = (j + 1) % SEGS;
                float[][] quad = {SPH[i][j], SPH[i][j2], SPH[i + 1][j2], SPH[i + 1][j]};
                int n = (i == 0) ? 3 : (i == RINGS - 1) ? 3 : 4;
                int start = (i == 0) ? 1 : 0;
                for (int k = 0; k < n; k++) {
                    float[] v = quad[(start + k) % 4];
                    vc.addVertex(m, v[0] * SPHERE_R, v[1] * SPHERE_R, v[2] * SPHERE_R)
                            .setColor(255, 255, 255, 255)
                            .setUv(v[3], v[4])
                            .setOverlay(overlay)
                            .setUv2(LightTexture.FULL_BRIGHT & 0xFFFF, LightTexture.FULL_BRIGHT >>> 16)
                            .setNormal(pose.last(), v[0], v[1], v[2]);
                }
            }
        }
    }

    /** 各展示上下文的姿态：GUI 近正面微侧（露出面洞与球），其余照方块物品惯例缩放。 */
    private static void applyDisplayTransform(PoseStack pose, ItemDisplayContext ctx) {
        switch (ctx) {
            case GUI -> {
                pose.mulPose(Axis.XP.rotationDegrees(10));
                pose.mulPose(Axis.YP.rotationDegrees(195));
                pose.scale(0.625F, 0.625F, 0.625F);
            }
            case GROUND -> {
                pose.translate(0, 0.05, 0);
                pose.scale(0.35F, 0.35F, 0.35F);
            }
            case FIXED -> {
                pose.mulPose(Axis.YP.rotationDegrees(180));
                pose.scale(0.55F, 0.55F, 0.55F);
            }
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> {
                pose.translate(0, 0.15, 0);
                pose.mulPose(Axis.XP.rotationDegrees(75));
                pose.mulPose(Axis.YP.rotationDegrees(45));
                pose.scale(0.4F, 0.4F, 0.4F);
            }
            case FIRST_PERSON_LEFT_HAND -> {
                pose.mulPose(Axis.YP.rotationDegrees(225));
                pose.scale(0.45F, 0.45F, 0.45F);
            }
            case FIRST_PERSON_RIGHT_HAND -> {
                pose.mulPose(Axis.YP.rotationDegrees(45));
                pose.scale(0.45F, 0.45F, 0.45F);
            }
            case HEAD -> {
                pose.translate(0, 0.75, 0);
                pose.scale(0.7F, 0.7F, 0.7F);
            }
            default -> pose.scale(0.5F, 0.5F, 0.5F);
        }
    }

    /**
     * 局部坐标中心在原点的四边形面板，白色满亮顶点。
     * 1.21.1 顶点链为 addVertex/setColor/setUv/setOverlay/setUv2/setNormal；
     * sigilGlow 的顶点格式不含法线（与祭坛 drawGlowQuad 一致），故 withNormal 区分。
     */
    private static void drawQuad(PoseStack pose, VertexConsumer vc, float half, int alpha, int overlay,
                                 boolean withNormal) {
        Matrix4f m = pose.last().pose();
        float[][] uv = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        float[][] local = {{-half, half}, {-half, -half}, {half, -half}, {half, half}};
        for (int i = 0; i < 4; i++) {
            var v = vc.addVertex(m, local[i][0], local[i][1], 0.0F)
                    .setColor(255, 255, 255, alpha)
                    .setUv(uv[i][0], uv[i][1])
                    .setOverlay(overlay)
                    .setUv2(LightTexture.FULL_BRIGHT & 0xFFFF, LightTexture.FULL_BRIGHT >>> 16);
            if (withNormal) {
                v.setNormal(pose.last(), 0.0F, 0.0F, 1.0F);
            }
        }
    }
}
