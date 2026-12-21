package com.xlxyvergil.xlvergilbaubles.client;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.xlxyvergil.tcclib.client.ItemVariantModelProperties;
import com.xlxyvergil.tcclib.client.workbench.WeaponModStats;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelModules;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import net.minecraft.resources.ResourceLocation;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient;
import com.xlxyvergil.xlvergilbaubles.client.fx.AltarFxAssets;
import com.xlxyvergil.xlvergilbaubles.client.fx.AltarPhotonEffects;
import com.xlxyvergil.xlvergilbaubles.client.menu.XlCountingShopScreen;
import com.xlxyvergil.xlvergilbaubles.client.particles.AltarShardParticle;
import com.xlxyvergil.xlvergilbaubles.client.workbench.XlvbModPanelModule;
import com.xlxyvergil.xlvergilbaubles.particle.XlParticles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.registry.XlMenus;

import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 客户端初始化。
 *
 * <p>两件事：</p>
 * <ol>
 *   <li><b>MOD 总线</b>：变体模型谓词（{@code FMLClientSetupEvent}）、粒子 provider
 *       （{@link RegisterParticleProvidersEvent}）、商店界面（{@link RegisterMenuScreensEvent}）、
 *       xlvb 自有武器改装槽位面板模块注册（{@code FMLClientSetupEvent} 的 {@code enqueueWork}，
 *       只认领逐火之蛾、神之键、事件计数三组，槽框/背景/物品由模块自绘，原生槽位交互仍走 TCCLib 菜单）。</li>
 *   <li><b>游戏总线</b>：法阵的世界坐标渲染（{@code RenderLevelStageEvent}），
 *       在 {@link FMLClientSetupEvent} 里用 {@link NeoForge#EVENT_BUS} 挂上去。</li>
 * </ol>
 *
 * <p>实体 / 方块实体渲染器仍由 {@link XlvbEntityRenderers} 自己的
 * {@code @EventBusSubscriber} 注册（单独一个类）—— 同一个
 * {@code EntityRenderersEvent.RegisterRenderers} 在两处注册会以「renderer 已存在」崩掉，
 * 所以那个事件只在那里处理。</p>
 *
 * <p><b>为什么整类标 {@code Dist.CLIENT}</b>：{@code ItemProperties} / {@code Screen} /
 * {@code ParticleProvider} 全在 {@code net.minecraft.client} 包，专用服务器加载即崩；
 * {@code @EventBusSubscriber(value = Dist.CLIENT)} 让整个类只在物理客户端加载。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code MenuScreens.register(...)} 静态注册改成
 * {@link RegisterMenuScreensEvent#register}；粒子 provider 注册从
 * {@code RegisterParticleProvidersEvent#register} 直接取，不再是 Forge 的
 * {@code RegisterParticleProvidersEvent#register(...)} 静态工厂；
 * 世界渲染监听器从 {@code @SubscribeEvent} 搬到 {@code NeoForge.EVENT_BUS.addListener}。</p>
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
        event.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                ResourceLocation.fromNamespaceAndPath("tcclib", "variant"), hosts));
        // 改装页自有槽位面板模块：只认领 xlvb 三个槽组，注册必须在客户端 setup 的工作线程完成。
        event.enqueueWork(() -> WeaponModPanelModules.register(XlvbModPanelModule.INSTANCE));
        // 把「服务端同步数值」行挂到 tcclib 的 tooltip 扩展点上（幂等）。
        XlvbTooltipExtension.register();
        // 虚数抗性是平值点数（原生值 1.0 = 一点），不是 0..1 的比例；登记给 tcclib 面板按 +1 显示。
        WeaponModStats.registerFormat(XlAttributes.imaginaryDamageResistance(), WeaponModStats.ValueFormat.FLAT_INTEGER);

        // 法阵走世界坐标渲染：没有 BE、没有视锥剔除，挂游戏总线（不是 MOD 总线）。
        NeoForge.EVENT_BUS.addListener(AltarSigilClient::onRenderLevel);

        // 祭坛特效 .fx 资源：首次启动生成默认参数到 ldlib2/ 目录（已存在不覆盖，
        // 玩家用 /photon_editor 调参导出的文件不会被冲掉）。
        event.enqueueWork(() -> AltarFxAssets.ensureAll(LDLib2.getAssetsDir()));

        // 祭坛特效的跨世界复位。ACTIVE 按 BlockPos 索引、跨世界不会自己归零，
        // 旧 FXRuntime 又绑在已卸载的 Level 上；不显式清，下次进入世界时
        // ensureAmbient 会因「ambient 非空」直接返回，常驻法阵光效就再也不出现。
        // 两个入口各管一半：LoggingOut 覆盖「返回标题 / 退服」，Level 卸载覆盖「跨维度 / 换存档」。
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) ->
                AltarPhotonEffects.clearAll());
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel().isClientSide()) {
                AltarPhotonEffects.clearAll();
            }
        });
    }

    /** 祭坛吸收碎屑的粒子工厂。 */
    @SubscribeEvent
    public static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpecial(XlParticles.ALTAR_SHARD.get(), new AltarShardParticle.Provider());
    }

    /** 计数台商店界面。 */
    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(XlMenus.COUNTING_BENCH.get(), XlCountingShopScreen::new);
    }
}
