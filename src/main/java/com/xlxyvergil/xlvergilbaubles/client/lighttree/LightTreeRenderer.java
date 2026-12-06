package com.xlxyvergil.xlvergilbaubles.client.lighttree;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.entity.AltarTreeEntity;
import com.xlxyvergil.xlvergilbaubles.lighttree.LightTreeGeometry;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 光树渲染器：两趟绘制。
 *
 * <ol>
 *   <li>干 / 枝 / 根 —— 扫掠出来的管状网格，半透明 + 写深度 + 剔除背面</li>
 *   <li>冠层 —— 一堆重叠的球体堆成的花云，同样的状态，只是三角形</li>
 * </ol>
 *
 * <p>生长完全靠「画前 N 个图元」实现，因为 {@link LightTreeGeometry} 已经把顶点按到根距离排好序。
 * 这种做法不需要 morph、不需要骨骼，也不需要每帧重算几何。</p>
 *
 * <p><b>为什么不用 VertexBuffer 缓存：</b>生长动画要求「只画前一段」，而 VertexBuffer 只能整块画。
 * 想两者兼得就得把几何按段切成多个 buffer，收益远小于复杂度，等特效定稿后再优化。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code new ResourceLocation(ns, path)} 删除，改
 * {@link ResourceLocation#withDefaultNamespace(String)}；{@code EntityRenderer#render}
 * 与 {@code shadowRadius} 字段未变，顶点写入仍是 {@code PoseStack} + {@code VertexConsumer}。</p>
 */
public class LightTreeRenderer extends EntityRenderer<AltarTreeEntity> {

    /** 完全不透明会丢掉「光」的感觉，0.85 是既亮又能看出层次的值。 */
    private static final float ALPHA_PEAK = 0.85F;

    private static LightTreeGeometry.Baked baked;

    public LightTreeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    /** 首次渲染时烘焙一次，之后整个游戏进程共用。 */
    private static LightTreeGeometry.Baked baked() {
        if (baked == null) {
            long t0 = System.nanoTime();
            LightTreeGeometry.Params params = new LightTreeGeometry.Params();
            baked = LightTreeGeometry.bake(params);
            long ms = (System.nanoTime() - t0) / 1_000_000L;
            Xlvergilbaubles.LOGGER.info(
                    "[XLVB] 光树烘焙完成：枝条={} 枝梢={} 球={} 管面={} 云面={} 顶高={} 半径={} 用时={}ms",
                    baked.branches, baked.tips, baked.balls, baked.tubeQuads, baked.ballTris,
                    String.format("%.2f", baked.top), String.format("%.2f", baked.spread), ms);
        }
        return baked;
    }

    @Override
    public ResourceLocation getTextureLocation(AltarTreeEntity entity) {
        return ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png");
    }

    @Override
    public void render(AltarTreeEntity entity, float entityYaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        LightTreeGeometry.Baked b = baked();
        float grow = entity.progress(partialTick);
        float fade = entity.fade(partialTick);
        if (grow <= 0.0F || fade <= 0.0F) {
            return;
        }
        float alpha = fade * ALPHA_PEAK;

        pose.pushPose();

        int tubes = (int) (b.tubeQuads * grow);
        if (tubes > 0) {
            drawTubes(pose, buffers.getBuffer(LightTreeRenderTypes.TRUNK), b, tubes, alpha);
        }

        int tris = (int) (b.ballTris * grow);
        if (tris > 0) {
            drawCloud(pose, buffers.getBuffer(LightTreeRenderTypes.CLOUD), b, tris, alpha);
        }

        // 地面法阵：和树同步生长，树长满时法阵也正好闭合
        drawCircle(pose, buffers.getBuffer(LightTreeRenderTypes.GLOW), grow, fade);

        pose.popPose();
    }

    // ------------------------------------------------------------------ 网格

    private static void drawTubes(PoseStack pose, VertexConsumer buf, LightTreeGeometry.Baked b,
                                  int quads, float alpha) {
        PoseStack.Pose p = pose.last();
        float[] pos = b.tubePos;
        float[] col = b.tubeCol;
        for (int q = 0; q < quads; q++) {
            int o = q * 12;
            // 靠近生长前沿的部分略暗，读起来像「还在长」，而不是整块突然出现
            float k = 0.80F + 0.20F * (q / (float) quads);
            float a = alpha * k;
            for (int v = 0; v < 4; v++) {
                int i = o + v * 3;
                buf.addVertex(p.pose(), pos[i], pos[i + 1], pos[i + 2])
                        .setColor(col[i], col[i + 1], col[i + 2], a);
            }
        }
    }

    /** 冠层：三角形列表，颜色带逐顶点 alpha（球心更实、边缘略透）。 */
    private static void drawCloud(PoseStack pose, VertexConsumer buf, LightTreeGeometry.Baked b,
                                  int tris, float alpha) {
        PoseStack.Pose p = pose.last();
        float[] pos = b.ballPos;
        float[] col = b.ballCol;
        for (int t = 0; t < tris; t++) {
            int o = t * 9;
            int c = t * 12;
            // 生长前沿的球还没「点亮」，稍微透一点
            float k = 0.70F + 0.30F * (t / (float) tris);
            for (int v = 0; v < 3; v++) {
                int i = o + v * 3;
                int j = c + v * 4;
                buf.addVertex(p.pose(), pos[i], pos[i + 1], pos[i + 2])
                        .setColor(col[j], col[j + 1], col[j + 2], col[j + 3] * alpha * k);
            }
        }
    }

    // ------------------------------------------------------------------ 地面法阵

    /** 一圈外环 + 一圈反向内环 + 24 根刻度；角度随进度长，段数固定，所以闭合过程连续。 */
    private static void drawCircle(PoseStack pose, VertexConsumer buf, float progress, float fade) {
        float alpha = 0.55F * fade * Mth.clamp(progress * 1.2F, 0.0F, 1.0F);
        if (alpha <= 0.01F) {
            return;
        }
        PoseStack.Pose p = pose.last();
        float end = (float) (Math.PI * 2.0) * Mth.clamp(progress, 0.0F, 1.0F);
        ring(buf, p, 14.0F, 15.2F, end, alpha, 1.0F, 0.72F, 0.86F);
        ring(buf, p, 9.6F, 10.4F, end, alpha * 0.7F, 0.85F, 0.55F, 0.95F);
        for (int i = 0; i < 24; i++) {
            float a0 = i / 24.0F * (float) (Math.PI * 2.0);
            if (a0 > end) {
                break;
            }
            tick(buf, p, a0, 10.4F, 13.6F, alpha * 0.8F);
        }
    }

    private static void ring(VertexConsumer buf, PoseStack.Pose p, float r0, float r1,
                             float end, float alpha, float cr, float cg, float cb) {
        int segments = 128;
        float step = end / segments;
        float y = 0.03F;
        for (int i = 0; i < segments; i++) {
            float a0 = i * step;
            float a1 = (i + 1) * step;
            float s0 = Mth.sin(a0);
            float c0 = Mth.cos(a0);
            float s1 = Mth.sin(a1);
            float c1 = Mth.cos(a1);
            quad(buf, p, s0 * r0, y, c0 * r0, s0 * r1, y, c0 * r1,
                    s1 * r1, y, c1 * r1, s1 * r0, y, c1 * r0, cr, cg, cb, alpha);
        }
    }

    private static void tick(VertexConsumer buf, PoseStack.Pose p, float angle,
                             float r0, float r1, float alpha) {
        float w = 0.05F;
        float s0 = Mth.sin(angle - w);
        float c0 = Mth.cos(angle - w);
        float s1 = Mth.sin(angle + w);
        float c1 = Mth.cos(angle + w);
        float y = 0.03F;
        quad(buf, p, s0 * r0, y, c0 * r0, s1 * r0, y, c1 * r0,
                s1 * r1, y, c1 * r1, s0 * r1, y, c0 * r1, 1.0F, 0.90F, 0.96F, alpha);
    }

    private static void quad(VertexConsumer buf, PoseStack.Pose p,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float r, float g, float b, float a) {
        buf.addVertex(p.pose(), x0, y0, z0).setColor(r, g, b, a);
        buf.addVertex(p.pose(), x1, y1, z1).setColor(r, g, b, a);
        buf.addVertex(p.pose(), x2, y2, z2).setColor(r, g, b, a);
        buf.addVertex(p.pose(), x3, y3, z3).setColor(r, g, b, a);
    }
}
