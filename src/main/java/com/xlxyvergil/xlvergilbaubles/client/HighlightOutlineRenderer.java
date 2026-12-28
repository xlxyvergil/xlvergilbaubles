package com.xlxyvergil.xlvergilbaubles.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.Collection;

/**
 * 方块线框的公共绘制器（仅客户端）：把一批 {@link BlockPos} 画成 12 条棱的描边盒。
 *
 * <p>与旧工程同名类逐行等价（常量、相机相对坐标、{@code DEBUG_LINES} 顶点格式一致）；
 * 唯一改动是把 {@code Level} 的空判去掉 —— 由调用方保证可绘制。</p>
 *
 * <p>刻意关掉深度测试：目标可能被地形挡住（半埋的刷怪笼、墙后的箱子），
 * 这正是「高亮」要解决的问题；代价是线框会穿墙，所以 alpha 给满、线宽 2.0 让它不至于
 * 糊成一团。</p>
 */
public final class HighlightOutlineRenderer {

    /** 线宽（像素）。 */
    private static final float LINE_WIDTH = 2.0F;

    /** 盒子外扩量：避免与方块自身的面共面导致 Z-fighting。 */
    private static final double INFLATE = 0.002D;

    /** 线框透明度：不透明，穿墙时才看得清。 */
    private static final float ALPHA = 1.0F;

    private HighlightOutlineRenderer() {
    }

    /**
     * 在 {@link RenderLevelStageEvent.Stage#AFTER_ENTITIES} 阶段画一批盒子。
     *
     * @param event     渲染阶段事件（提供相机位置与已含相机变换的 pose）
     * @param positions 世界坐标系下的方块坐标
     * @param red       线框红分量 0..1
     * @param green     线框绿分量 0..1
     * @param blue      线框蓝分量 0..1
     */
    public static void render(RenderLevelStageEvent event, Collection<BlockPos> positions,
                              float red, float green, float blue) {
        if (positions == null || positions.isEmpty() || Minecraft.getInstance().level == null) {
            return;
        }

        // RenderLevelStageEvent 的 pose 已经是「相机空间」：顶点用世界坐标减相机位置即可
        Matrix4f mat = event.getPoseStack().last().pose();
        Vec3 camPos = event.getCamera().getPosition();

        FxRenderSafety.run(() -> {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            // The outline intentionally remains visible through walls.
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.lineWidth(LINE_WIDTH);
            try (ByteBufferBuilder storage = new ByteBufferBuilder((Math.min(positions.size(), 4096) * 24 + 1) * 16)) {
                BufferBuilder builder = new BufferBuilder(storage, VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
                for (BlockPos pos : positions) {
                    renderBoxEdges(builder, mat,
                            pos.getX() - camPos.x, pos.getY() - camPos.y, pos.getZ() - camPos.z,
                            red, green, blue);
                }
                try (MeshData mesh = builder.build()) {
                    if (mesh != null) BufferUploader.drawWithShader(mesh);
                }
            }
        });
    }

    /** 一个单位立方体的 12 条棱（相机相对坐标）。 */
    private static void renderBoxEdges(BufferBuilder builder, Matrix4f mat,
                                       double x, double y, double z,
                                       float red, float green, float blue) {
        double x0 = x - INFLATE;
        double y0 = y - INFLATE;
        double z0 = z - INFLATE;
        double x1 = x + 1.0D + INFLATE;
        double y1 = y + 1.0D + INFLATE;
        double z1 = z + 1.0D + INFLATE;

        // 下底面
        edge(builder, mat, x0, y0, z0, x1, y0, z0, red, green, blue);
        edge(builder, mat, x1, y0, z0, x1, y0, z1, red, green, blue);
        edge(builder, mat, x1, y0, z1, x0, y0, z1, red, green, blue);
        edge(builder, mat, x0, y0, z1, x0, y0, z0, red, green, blue);
        // 上底面
        edge(builder, mat, x0, y1, z0, x1, y1, z0, red, green, blue);
        edge(builder, mat, x1, y1, z0, x1, y1, z1, red, green, blue);
        edge(builder, mat, x1, y1, z1, x0, y1, z1, red, green, blue);
        edge(builder, mat, x0, y1, z1, x0, y1, z0, red, green, blue);
        // 竖棱
        edge(builder, mat, x0, y0, z0, x0, y1, z0, red, green, blue);
        edge(builder, mat, x1, y0, z0, x1, y1, z0, red, green, blue);
        edge(builder, mat, x1, y0, z1, x1, y1, z1, red, green, blue);
        edge(builder, mat, x0, y0, z1, x0, y1, z1, red, green, blue);
    }

    /** 一条线段（DEBUG_LINES 需要成对顶点）。 */
    private static void edge(BufferBuilder builder, Matrix4f mat,
                             double ax, double ay, double az,
                             double bx, double by, double bz,
                             float red, float green, float blue) {
        builder.addVertex(mat, (float) ax, (float) ay, (float) az).setColor(red, green, blue, ALPHA);
        builder.addVertex(mat, (float) bx, (float) by, (float) bz).setColor(red, green, blue, ALPHA);
    }
}
