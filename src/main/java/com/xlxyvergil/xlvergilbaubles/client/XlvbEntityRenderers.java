package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.block.AltarCoreRenderer;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * 实体 / 方块实体渲染器注册。
 *
 * <p>整个类标 {@code Dist.CLIENT} 的 {@code @EventBusSubscriber}：{@link EntityRenderersEvent}
 * 与渲染器本身都在客户端包里，专用服务器加载到这个类就会崩。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class XlvbEntityRenderers {

    private XlvbEntityRenderers() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // 整座 13×13×5 模型与金色核心都由这一个渲染器画，挂在成型后的占位方块实体上
        event.registerBlockEntityRenderer(XlBlocks.ALTAR_STRUCTURE_BE.get(),
                ctx -> new AltarCoreRenderer<>(ctx));
        // 法阵由 AltarSigilClient 在世界坐标渲染，不注册法阵的 BlockEntityRenderer
    }
}
