package com.xlxyvergil.xlvergilbaubles.client.block;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

/**
 * 法阵专用渲染类型。
 *
 * <p>贴图 + 加法混合 + 全亮。加法是必须的：法阵在白天的天空背景下，
 * 普通 alpha 混合会被天色冲淡成灰黄，加法才能保住金色。</p>
 *
 * <p>{@code RenderType} 没有把父类 {@code RenderStateShard} 的静态字段暴露成 public，
 * 所以这里用公开构造器自己造 shard，不用 {@code RenderType.TRANSLUCENT_TRANSPARENCY} 那一套。</p>
 */
public final class SigilRenderTypes {

    private static final VertexFormat FORMAT_TEX = new VertexFormat(
            ImmutableMap.<String, VertexFormatElement>builder()
                    .put("Position", DefaultVertexFormat.ELEMENT_POSITION)
                    .put("Color", DefaultVertexFormat.ELEMENT_COLOR)
                    .put("UV0", DefaultVertexFormat.ELEMENT_UV0)
                    .build());


    private static final RenderStateShard.ShaderStateShard POSITION_COLOR_TEX_SHADER =
            new RenderStateShard.ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionColorTexShader);

    private static final RenderStateShard.TransparencyStateShard ADDITIVE =
            new RenderStateShard.TransparencyStateShard("xlvb_sigil_additive",
                    () -> {
                        // 普通 alpha 混合：加法会把背景色（草地绿）一起加进来，
                        // 粉色调不纯、看起来发米黄。普通混合才能保住 tint 本色。
                        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                    },
                    () -> {
                        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
                        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                    });

    private static final RenderStateShard.WriteMaskStateShard WRITE_COLOR =
            new RenderStateShard.WriteMaskStateShard(true, true);

    /** 辉光层只写颜色不写深度：光晕不该挡住它背后的实体。 */
    private static final RenderStateShard.WriteMaskStateShard WRITE_COLOR_ONLY =
            new RenderStateShard.WriteMaskStateShard(true, false);

    /**
     * 真加法混合（SRC_ALPHA, ONE）：辉光专用。叠加处只会更亮，
     * 多层光晕叠在一起也不会互相压暗 —— 普通混合做不到这一点。
     */
    private static final RenderStateShard.TransparencyStateShard ADDITIVE_GLOW =
            new RenderStateShard.TransparencyStateShard("xlvb_sigil_glow_additive",
                    () -> {
                        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                        com.mojang.blaze3d.systems.RenderSystem.blendFunc(
                                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
                    },
                    () -> {
                        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
                        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                    });

    private static final RenderStateShard.LightmapStateShard NO_LIGHTMAP =
            new RenderStateShard.LightmapStateShard(false);

    /**
     * 加法混合的法阵层。每个贴图一条 RenderType（MC 的 RenderType 缓存以贴图为键）。
     */
    public static RenderType sigil(net.minecraft.resources.ResourceLocation texture) {
        return RenderType.create(
                "xlvb_sigil/" + texture.getPath(),
                FORMAT_TEX,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_TEX_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(ADDITIVE)
                        .setWriteMaskState(WRITE_COLOR)
                        .setLightmapState(NO_LIGHTMAP)
                        .setCullState(new RenderStateShard.CullStateShard(false))
                        .createCompositeState(false));
    }

    /**
     * 加法辉光层：画在主纹样之上的一圈「光」，不写深度、不受光照。
     * 与 {@link #sigil} 分开两条 RenderType，主层保持普通混合保住 tint 本色。
     */
    public static RenderType sigilGlow(net.minecraft.resources.ResourceLocation texture) {
        return RenderType.create(
                "xlvb_sigil_glow/" + texture.getPath(),
                FORMAT_TEX,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_TEX_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(ADDITIVE_GLOW)
                        .setWriteMaskState(WRITE_COLOR_ONLY)
                        .setLightmapState(NO_LIGHTMAP)
                        .setCullState(new RenderStateShard.CullStateShard(false))
                        .createCompositeState(false));
    }

    private SigilRenderTypes() {
    }
}
