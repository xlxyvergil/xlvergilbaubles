package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRuneGeometry;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Client-only renderer for the altar's straight vertical light columns: one broad central ribbon
 * plus twelve thinner outer ribbons at the ritual rune positions. This class only submits batched
 * quads into the existing {@link SigilRenderTypes#sigilGlow(ResourceLocation)} buffer of the
 * {@code AFTER_PARTICLES} world pass; it performs no direct GL call, creates no RenderType,
 * shader, Bloom pass, particle or server state.
 *
 * <p>All columns are pure functions of the block entity's already-synchronised ritual timer and
 * the render partial tick ({@code AltarLightColumnGeometry}). The caller invokes this only inside
 * its verified eligible-host and 128-block gate, so the ribbons exist exactly while a loaded,
 * still-attached altar host is inside the existing ritual window. A spectator arriving late sees
 * every column whose beat has already passed; abort, unload, world change or timer reset stops
 * drawing immediately. The only field here is a reusable render-thread vertex scratch array:
 * every write overwrites its own prefix completely, it holds no ritual/world state and is never
 * read across frames before being rewritten.</p>
 *
 * <p>Coordinates follow the sigil pass: {@code pose} is already camera-relative, this renderer
 * translates it to the altar host origin at the centre of the block's bottom face and emits
 * altar-local coordinates. The external camera position is converted to that same local frame
 * for the camera-facing ribbon width axis and is used for nothing else.</p>
 */
public final class AltarLightColumns {

    /** Existing soft radial white-alpha glow texture shared with the sigil halo and shockwave. */
    private static final ResourceLocation GLOW_TEX =
            Xlvergilbaubles.id("textures/block/altar/glow.png");

    /** Render-thread-only reusable vertex output; sized for the largest single ribbon and fully overwritten per column. */
    private static final float[] VERTEX_SCRATCH = new float[AltarLightColumnGeometry.maxRibbonFloats()];

    private AltarLightColumns() {
    }

    /**
     * Draws the central ribbon and every outer ribbon whose beat has passed for this frame.
     *
     * @param pose        camera-relative world pose supplied by the {@code AFTER_PARTICLES} sigil pass
     * @param buffer      shared render buffer source (the caller flushes it at the end of the pass)
     * @param be          the eligible, loaded altar structure host
     * @param partialTick interpolated render partial tick for this frame
     * @param cam         world-space camera position of this frame
     */
    public static void render(PoseStack pose, MultiBufferSource buffer, AltarStructureBlockEntity be,
                              float partialTick, Vec3 cam) {
        if (pose == null || buffer == null || be == null || cam == null) {
            return;
        }
        int timer = be.getTimer();
        if (!be.isRunning() || timer < 0) {
            return;
        }
        AltarLightColumnGeometry.Column central = AltarLightColumnGeometry.centralColumn();
        float centralAlpha = AltarLightColumnGeometry.masterAlpha(central, timer, partialTick);
        if (!(centralAlpha > 0.0F)) {
            return;
        }

        BlockPos pos = be.getBlockPos();
        double originX = pos.getX() + 0.5D;
        double originY = pos.getY();
        double originZ = pos.getZ() + 0.5D;
        float camX = (float) (cam.x - originX);
        float camY = (float) (cam.y - originY);
        float camZ = (float) (cam.z - originZ);
        float timeTicks = timer + partialTick;

        VertexConsumer consumer = buffer.getBuffer(SigilRenderTypes.sigilGlow(GLOW_TEX));
        pose.pushPose();
        try {
            pose.translate(originX, originY, originZ);
            Matrix4f matrix = pose.last().pose();

            float[] scratch = VERTEX_SCRATCH;
            int length = AltarLightColumnGeometry.writeRibbon(central, timeTicks,
                    camX, camY, camZ, centralAlpha, scratch);
            emit(consumer, matrix, scratch, length);

            for (int k = 0; k < AltarRuneGeometry.RUNE_COUNT; k++) {
                AltarLightColumnGeometry.Column outer = AltarLightColumnGeometry.outerColumn(k);
                float outerAlpha = AltarLightColumnGeometry.masterAlpha(outer, timer, partialTick);
                if (!(outerAlpha > 0.0F)) {
                    continue;
                }
                length = AltarLightColumnGeometry.writeRibbon(outer, timeTicks,
                        camX, camY, camZ, outerAlpha, scratch);
                emit(consumer, matrix, scratch, length);
            }
        } finally {
            pose.popPose();
        }
    }

    /**
     * Writes {@code length} floats of ribbon vertex data produced by
     * {@link AltarLightColumnGeometry#writeRibbon} into the shared {@code sigilGlow} consumer. The
     * RenderType format is {@code POSITION_TEX_COLOR}; the 1.21.1 vertex builder is fed through
     * {@code addVertex}/{@code setColor}/{@code setUv} in the same form as the existing sigil glow
     * quads, plus the full-bright overlay/light values that builder carries.
     */
    private static void emit(VertexConsumer consumer, Matrix4f matrix, float[] vertices, int length) {
        int stride = AltarLightColumnGeometry.FLOATS_PER_VERTEX;
        for (int q = 0; q + AltarLightColumnGeometry.FLOATS_PER_QUAD <= length; q += AltarLightColumnGeometry.FLOATS_PER_QUAD) {
            for (int corner = 0; corner < AltarLightColumnGeometry.VERTICES_PER_QUAD; corner++) {
                int i = q + corner * stride;
                consumer.addVertex(matrix, vertices[i], vertices[i + 1], vertices[i + 2])
                        .setColor(channel(vertices[i + 5]), channel(vertices[i + 6]), channel(vertices[i + 7]), channel(vertices[i + 8]))
                        .setUv(vertices[i + 3], vertices[i + 4])
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setUv2(LightTexture.FULL_BRIGHT & 0xFFFF, LightTexture.FULL_BRIGHT >>> 16);
            }
        }
    }

    private static int channel(float value) {
        int i = Math.round(value * 255.0F);
        return i < 0 ? 0 : (i > 255 ? 255 : i);
    }
}
