package com.xlxyvergil.xlvergilbaubles.client;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.tcclib.client.TcclibClient;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 客户端初始化：给 26 个宿主物品挂上 tcclib 的变体模型谓词（{@code tcclib:variant}）。
 *
 * <p>谓词值读变体定义的 {@code modelPredicateValue}，因此同一物品的 T1/T2/T3 能各自指向不同贴图。
 * 注册必须发生在模型烘焙之前，走 {@link FMLClientSetupEvent#enqueueWork} 由 tcclib 代劳。</p>
 *
 * <p><b>为什么放在 {@code Dist.CLIENT} 的独立类里：</b>{@code ItemProperties} 属于
 * {@code net.minecraft.client} 包，专用服务器加载即崩；用 {@code @EventBusSubscriber(value = Dist.CLIENT)}
 * 让整类只在客户端加载。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class XlClientInit {

    private XlClientInit() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        Item[] hosts = XlItems.orderedHosts().stream()
                .map(DeferredHolder::get)
                .toArray(Item[]::new);
        TcclibClient.registerVariantModels(event, hosts);
        // 把「服务端同步数值」行挂到 tcclib 的 tooltip 扩展点上（幂等）。
        XlvbTooltipExtension.register();
    }
}
