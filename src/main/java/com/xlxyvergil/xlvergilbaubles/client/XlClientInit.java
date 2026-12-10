package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.tcclib.client.TcclibClient;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.lowdragmc.lowdraglib.LDLib;
import com.xlxyvergil.xlvergilbaubles.client.fx.AltarFxAssets;
import com.xlxyvergil.xlvergilbaubles.client.menu.XlCountingShopScreen;
import com.xlxyvergil.xlvergilbaubles.client.particles.AltarShardParticle;
import com.xlxyvergil.xlvergilbaubles.particle.XlParticles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.registry.XlMenus;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.RegistryObject;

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
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class XlClientInit {

    private XlClientInit() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        Item[] hosts = XlItems.orderedHosts().stream()
                .map(RegistryObject::get)
                .toArray(Item[]::new);
        TcclibClient.registerVariantModels(event, hosts);
        // 泰辛商店界面：1.20.1 没有 RegisterMenuScreensEvent，必须自己 enqueueWork，
        // 否则 MenuScreens 在屏幕构建时查不到 counting_bench 会抛 "Unknown menu type"。
        event.enqueueWork(() -> MenuScreens.register(XlMenus.COUNTING_BENCH.get(), XlCountingShopScreen::new));
        // 把「服务端同步数值」行挂到 tcclib 的 tooltip 扩展点上（幂等）。
        XlvbTooltipExtension.register();
        // 祭坛特效 .fx 资源：首次启动生成默认参数到 ldlib/ 目录（已存在不覆盖，
        // 玩家用 /photon_editor 调参导出的文件不会被冲掉）。
        event.enqueueWork(() -> AltarFxAssets.ensureAll(LDLib.getLDLibDir()));
    }

    /**
     * 祭坛碎屑的渲染工厂。
     *
     * <p>必须走 MOD 事件总线上的 {@link RegisterParticleProvidersEvent}，不能塞进
     * {@link FMLClientSetupEvent} —— 粒子注册表在客户端启动早期就要建好，晚一步原版
     * 在收到 {@code level_particles} 包时会因为找不到 provider 而丢掉整包。</p>
     */
    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(XlParticles.ALTAR_SHARD.get(), spriteSet -> new AltarShardParticle.Provider());
    }
}
