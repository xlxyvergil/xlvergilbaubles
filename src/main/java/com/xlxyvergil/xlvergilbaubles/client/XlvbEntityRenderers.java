package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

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
        // 祭坛整座模型 + 金色核心已改由 AltarSigilClient 在 RenderLevelStageEvent 世界渲染通路直绘
        //（AltarCoreRenderer.renderHost）。这里刻意不再为 ALTAR_STRUCTURE_BE 注册 BlockEntityRenderer：
        //  · 占位 BE 不再占用 BE 渲染调度/配额，RuOK 的按数量跳过渲染器影响不到整座模型；
        //  · 也不存在第二条 BER 绘制路径，不会与模型世界渲染双画；1.21.1 与 1.20.1 行为一致。
    }
}
