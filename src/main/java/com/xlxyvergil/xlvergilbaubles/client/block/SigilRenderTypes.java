package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * 法阵专用渲染类型。
 *
 * <p>贴图 + 普通 alpha 混合 + 全亮。不用加法混合：加法会把背景色（草地绿）一起加进来，
 * 粉色调不纯、看起来发米黄；普通混合才能保住 tint 本色。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code RenderType.create} 与 {@code RenderStateShard} 各 shard 的
 * 公开构造器形态与 1.20.1 一致，所以这里保持 1.20.1 的写法；顶点格式改用原版现成的
 * {@link DefaultVertexFormat#POSITION_TEX_COLOR}（= Position+UV0+Color，
 * 少一份自己的 {@code ImmutableMap} 维护）。</p>
 *
 * <p><b>为什么自己拿 Map 缓存</b>：{@code RenderType.create} 每次都新建（它的内部缓存只对
 * 原版静态实例有效），而法阵每帧要画 15 张图；不缓存就是每帧 15 次 RenderType 构造 + 15 个
 * 丢弃的 BufferBuilder。</p>
 */
public final class SigilRenderTypes {

    /** 一张贴图一条 RenderType。 */
    private static final Map<ResourceLocation, RenderType> CACHE = new HashMap<>();

    /** 辉光层单独一套缓存：同贴图的主层与辉光层是两条不同的 RenderType。 */
    private static final Map<ResourceLocation, RenderType> GLOW_CACHE = new HashMap<>();

    /**
     * 法阵贴图都是「纯白 + alpha」的直通贴图，用 position_tex_color 着色器。
     *
     * <p>1.21.1 的着色器命名以顶点属性顺序为准：{@code POSITION_TEX_COLOR} 配
     * {@code getPositionTexColorShader}（1.20.1 的 {@code position_color_tex} 已不存在）。</p>
     */
    private static final RenderStateShard.ShaderStateShard SHADER_TEX =
            new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader);

    /** 普通 alpha 混合（源工程同名 shard 的语义：不是加法）。 */
    private static final RenderStateShard.TransparencyStateShard TRANSLUCENT =
            new RenderStateShard.TransparencyStateShard("xlvb_sigil_translucent",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.defaultBlendFunc();
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    /** 写颜色 + 写深度：法阵之间互相遮挡才对。 */
    private static final RenderStateShard.WriteMaskStateShard WRITE_COLOR_DEPTH =
            new RenderStateShard.WriteMaskStateShard(true, true);

    /** 不吃方块光照，亮度全靠顶点色。 */
    private static final RenderStateShard.LightmapStateShard NO_LIGHTMAP =
            new RenderStateShard.LightmapStateShard(false);

    /** 双面：法阵是水平面，从下方看也要能看见。 */
    private static final RenderStateShard.CullStateShard NO_CULL =
            new RenderStateShard.CullStateShard(false);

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
                        RenderSystem.enableBlend();
                        RenderSystem.blendFunc(
                                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    private SigilRenderTypes() {
    }

    /**
     * 取某个法阵贴图的 RenderType（按贴图缓存）。
     */
    public static RenderType sigil(ResourceLocation texture) {
        RenderType cached = CACHE.get(texture);
        if (cached != null) {
            return cached;
        }
        RenderType created = RenderType.create(
                "xlvb_sigil/" + texture.getPath(),
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(SHADER_TEX)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(TRANSLUCENT)
                        .setWriteMaskState(WRITE_COLOR_DEPTH)
                        .setLightmapState(NO_LIGHTMAP)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
        CACHE.put(texture, created);
        return created;
    }

    /**
     * 加法辉光层：画在主纹样之上的一圈「光」，不写深度、不受光照。
     * 与 {@link #sigil} 分开两条 RenderType，主层保持普通混合保住 tint 本色。
     */
    public static RenderType sigilGlow(ResourceLocation texture) {
        RenderType cached = GLOW_CACHE.get(texture);
        if (cached != null) {
            return cached;
        }
        RenderType created = RenderType.create(
                "xlvb_sigil_glow/" + texture.getPath(),
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(SHADER_TEX)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                        .setTransparencyState(ADDITIVE_GLOW)
                        .setWriteMaskState(WRITE_COLOR_ONLY)
                        .setLightmapState(NO_LIGHTMAP)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
        GLOW_CACHE.put(texture, created);
        return created;
    }
}
