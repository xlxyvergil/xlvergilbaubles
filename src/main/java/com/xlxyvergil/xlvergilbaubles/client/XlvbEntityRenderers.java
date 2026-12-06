package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.block.AltarCoreRenderer;
import com.xlxyvergil.xlvergilbaubles.client.lighttree.LightTreeRenderer;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import com.xlxyvergil.xlvergilbaubles.registry.XlEntities;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * 实体 / 方块实体渲染器注册。
 *
 * <p>整个类标 {@code Dist.CLIENT} 的 {@code @EventBusSubscriber}：{@link EntityRenderersEvent}
 * 与渲染器本身都在客户端包里，专用服务器加载到这个类就会崩。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code net.minecraftforge.*} 全部换成
 * {@code net.neoforged.neoforge.*}（事件包为 {@code net.neoforged.neoforge.client.event}），
 * {@code @Mod.EventBusSubscriber} 换成 {@code @EventBusSubscriber}（同为 MOD 总线 + CLIENT）。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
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
