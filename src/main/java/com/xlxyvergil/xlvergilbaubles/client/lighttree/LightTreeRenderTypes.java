package com.xlxyvergil.xlvergilbaubles.client.lighttree;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

/**
 * 光树用到的三个渲染状态。
 *
 * <p><b>为什么不直接用 {@code RenderType.TRANSLUCENT}：</b>那需要一张贴图且强制背面剔除/深度规则，
 * 而光树是「无贴图的顶点色网格」，颜色和 alpha 全部来自顶点。</p>
 *
 * <p><b>为什么 RT 必须分两个：</b>干、枝、根是细长曲面，会互相遮挡，不写深度就会出现
 * 「后面的枝盖住前面的枝」；冠层是一大团重叠的球，同样要写深度才有实心云的体积感。
 * 两者唯一区别是冠层用的三角形、且需要更大的缓冲。</p>
 *
 * <p><b>关于 {@code RenderStateShard.X} 的可见性：</b>那些 static 常量是 {@code protected}，
 * 本工程没有 AT，所以在下面用它们的公开构造器各建一份实例。</p>
 *
 * <p><b>1.21.1</b>：{@code RenderType.create}、{@code RenderStateShard} 各 shard 的公开构造器、
 * {@code GlStateManager.SourceFactor/DestFactor} 都还在原位，类体与 1.20.1 一致。</p>
 */
public final class LightTreeRenderTypes {

    private LightTreeRenderTypes() {
    }

    private static final RenderStateShard.ShaderStateShard SHADER_COLOR =
            new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader);

    private static final RenderStateShard.TransparencyStateShard TRANSLUCENT =
            new RenderStateShard.TransparencyStateShard("xlvb_lighttree_translucent",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                                GlStateManager.SourceFactor.ONE,
                                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                    },
                    RenderSystem::disableBlend);

    private static final RenderStateShard.TransparencyStateShard ADDITIVE =
            new RenderStateShard.TransparencyStateShard("xlvb_lighttree_additive",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                                GlStateManager.DestFactor.ONE,
                                GlStateManager.SourceFactor.ONE,
                                GlStateManager.DestFactor.ONE);
                    },
                    RenderSystem::disableBlend);

    private static final RenderStateShard.WriteMaskStateShard COLOR_ONLY =
            new RenderStateShard.WriteMaskStateShard(true, false);

    private static final RenderStateShard.WriteMaskStateShard COLOR_DEPTH =
            new RenderStateShard.WriteMaskStateShard(true, true);

    private static final RenderStateShard.CullStateShard CULL =
            new RenderStateShard.CullStateShard(true);

    private static final RenderStateShard.CullStateShard NO_CULL =
            new RenderStateShard.CullStateShard(false);

    private static final RenderStateShard.LightmapStateShard NO_LIGHTMAP =
            new RenderStateShard.LightmapStateShard(false);

    /** 干 / 枝 / 根：实心网格，写深度，加算不写深度时的锯齿会少很多。 */
    public static final RenderType TRUNK = RenderType.create(
            "xlvb_lighttree_trunk",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            262144,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(SHADER_COLOR)
                    .setTransparencyState(TRANSLUCENT)
                    .setCullState(CULL)
                    .setWriteMaskState(COLOR_DEPTH)
                    .setLightmapState(NO_LIGHTMAP)
                    .createCompositeState(false));

    /** 地面法阵：和旧的圆形特效同一套状态，纯加算、不写深度、双面。 */
    public static final RenderType GLOW = RenderType.create(
            "xlvb_lighttree_glow",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            4096,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(SHADER_COLOR)
                    .setTransparencyState(ADDITIVE)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_ONLY)
                    .setLightmapState(NO_LIGHTMAP)
                    .createCompositeState(false));

    /** 冠层花云：一堆互相重叠的实体球，常规半透明 + 写深度 + 剔除背面。 */
    public static final RenderType CLOUD = RenderType.create(
            "xlvb_lighttree_cloud",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            1048576,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(SHADER_COLOR)
                    .setTransparencyState(TRANSLUCENT)
                    .setCullState(CULL)
                    .setWriteMaskState(COLOR_DEPTH)
                    .setLightmapState(NO_LIGHTMAP)
                    .createCompositeState(false));
}
