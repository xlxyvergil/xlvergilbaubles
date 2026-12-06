package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.block.AltarCoreRenderer;
import com.xlxyvergil.xlvergilbaubles.client.lighttree.LightTreeRenderer;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import com.xlxyvergil.xlvergilbaubles.registry.XlEntities;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 实体 / 方块实体渲染器注册。
 *
 * <p>整个类标 {@code Dist.CLIENT} 的 {@code @EventBusSubscriber}：{@link EntityRenderersEvent}
 * 与渲染器本身都在客户端包里，专用服务器加载到这个类就会崩。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class XlvbEntityRenderers {

    private XlvbEntityRenderers() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(XlEntities.ALTAR_TREE.get(), LightTreeRenderer::new);
        event.registerBlockEntityRenderer(XlBlocks.ALTAR_BE.get(), AltarCoreRenderer::new);
        // 法阵改由 AltarSigilClient 在世界坐标渲染，这里不再注册法阵的 BlockEntityRenderer
    }
}
