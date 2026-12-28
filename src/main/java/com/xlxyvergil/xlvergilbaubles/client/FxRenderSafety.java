package com.xlxyvergil.xlvergilbaubles.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Objects;

/** Scoped render-thread guard for the GL state used by the FX renderers. */
public final class FxRenderSafety {
    private FxRenderSafety() {}

    /** Captures on the render thread and restores on both normal and exceptional exits. */
    public static void run(Runnable draw) {
        RenderSystem.assertOnRenderThread();
        run(new RealAccess(), draw);
    }

    // Forge 1.20 allocates native storage without a close method. Reuse one private
    // render-thread buffer across the sequential, immediately uploaded FX batches.
    static final class Batch {
        static final BufferBuilder BUFFER = new BufferBuilder(16384);

        static void reset() {
            if (BUFFER.building()) {
                BufferBuilder.RenderedBuffer partial = BUFFER.endOrDiscardIfEmpty();
                if (partial != null) partial.release();
            }
            BUFFER.discard();
        }
    }

    interface Access {
        Snapshot capture();
        void restore(Snapshot state);
    }

    static void run(Access access, Runnable draw) {
        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(draw, "draw");
        Snapshot state = access.capture();
        // try-with-resources preserves a drawing exception if restoration also fails.
        try (Restore ignored = new Restore(access, state)) {
            draw.run();
        }
    }

    private static final class Restore implements AutoCloseable {
        private final Access access;
        private final Snapshot state;
        Restore(Access access, Snapshot state) { this.access = access; this.state = state; }
        @Override public void close() { access.restore(state); }
    }

    static final class Snapshot {
        boolean blend, cull, depthTest, depthMask;
        int depthFunc, srcRgb, dstRgb, srcAlpha, dstAlpha;
        int program, activeTexture, texture0, shaderTexture0;
        int readFramebuffer, drawFramebuffer;
        float shaderLineWidth;
        ShaderInstance shader;
    }

    private static final class RealAccess implements Access {
        @Override public Snapshot capture() {
            Snapshot s = new Snapshot();
            s.blend = GL11.glIsEnabled(GL11.GL_BLEND);
            s.cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            s.depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            s.depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            s.depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
            s.srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
            s.dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            s.srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
            s.dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            s.readFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            s.drawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            s.program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            s.activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            // Raw switches do not mutate GlStateManager's active-unit cache.
            try {
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                s.texture0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            } finally {
                GL13.glActiveTexture(s.activeTexture);
            }
            s.shader = RenderSystem.getShader();
            s.shaderTexture0 = RenderSystem.getShaderTexture(0);
            s.shaderLineWidth = RenderSystem.getShaderLineWidth();
            return s;
        }

        @Override public void restore(Snapshot s) {
            // Shader packs may bind the main framebuffer when clearing a shader.
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, s.readFramebuffer);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, s.drawFramebuffer);
            // Use the same wrappers as the draw calls so shader-pack hooks and MC caches agree.
            if (s.blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (s.cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (s.depthTest) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            RenderSystem.depthFunc(s.depthFunc);
            RenderSystem.depthMask(s.depthMask);
            RenderSystem.blendFuncSeparate(s.srcRgb, s.dstRgb, s.srcAlpha, s.dstAlpha);
            RenderSystem.lineWidth(s.shaderLineWidth);
            RenderSystem.setShader(() -> s.shader);
            RenderSystem.setShaderTexture(0, s.shaderTexture0);
            GlStateManager._glUseProgram(s.program);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(s.texture0);
            RenderSystem.activeTexture(s.activeTexture);
        }
    }
}
