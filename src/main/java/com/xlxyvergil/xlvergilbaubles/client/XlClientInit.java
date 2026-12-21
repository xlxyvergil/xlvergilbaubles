package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.tcclib.client.ItemVariantModelProperties;
import com.xlxyvergil.tcclib.client.workbench.WeaponModStats;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelModules;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import net.minecraft.resources.ResourceLocation;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.lowdragmc.lowdraglib.LDLib;
import com.xlxyvergil.xlvergilbaubles.client.fx.AltarFxAssets;
import com.xlxyvergil.xlvergilbaubles.client.fx.AltarPhotonEffects;
import com.xlxyvergil.xlvergilbaubles.client.menu.XlCountingShopScreen;
import com.xlxyvergil.xlvergilbaubles.client.workbench.XlvbModPanelModule;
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
 * 客户端初始化入口：所有「只在客户端需要、且要在固定时机接线一次」的东西都收在这里。
 *
 * <p>当前接线四条：</p>
 * <ol>
 *   <li>{@linkplain ItemVariantModelProperties#registerAll 变体模型谓词}：26 个宿主物品的
 *       {@code tcclib:variant} 谓词，值读变体定义的 {@code modelPredicateValue}，
 *       让同一物品的 T1/T2/T3 各自指向不同贴图；必须在模型烘焙之前注册。</li>
 *   <li>泰辛商店界面：1.20.1 没有 {@code RegisterMenuScreensEvent}，只能自己在
 *       {@link FMLClientSetupEvent#enqueueWork} 里注册 {@link MenuScreens}。</li>
 *   <li>tooltip 扩展：把「服务端同步数值」行挂到 tcclib 的扩展点（幂等）。</li>
 *   <li>祭坛 Photon 特效：首次生成 {@code .fx}/{@code .fxproj} 到 {@code ldlib/}，
 *       并把「切世界/退服时复位特效状态」挂到游戏总线。</li>
 *   <li>xlvb 自有武器改装槽位面板模块：向 TCCLib 注册只认领逐火之蛾、神之键、事件计数三组的
 *       客户端模块，槽框/背景/物品由模块自绘，原生槽位交互仍走 TCCLib 菜单。</li>
 * </ol>
 *
 * <p><b>为什么放在 {@code Dist.CLIENT} 的独立类里：</b>{@code ItemProperties}、
 * {@code MenuScreens}、{@code ClientPlayerNetworkEvent} 都属于客户端包，
 * 专用服务器加载即崩；用 {@code @EventBusSubscriber(value = Dist.CLIENT)} 让整类只在客户端加载。</p>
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
        event.enqueueWork(() -> ItemVariantModelProperties.registerAll(
                new ResourceLocation("tcclib", "variant"), hosts));
        // 泰辛商店界面：1.20.1 没有 RegisterMenuScreensEvent，必须自己 enqueueWork，
        // 否则 MenuScreens 在屏幕构建时查不到 counting_bench 会抛 "Unknown menu type"。
        event.enqueueWork(() -> MenuScreens.register(XlMenus.COUNTING_BENCH.get(), XlCountingShopScreen::new));
        // 改装页自有槽位面板模块：只认领 xlvb 三个槽组，注册必须在客户端 setup 的工作线程完成。
        event.enqueueWork(() -> WeaponModPanelModules.register(XlvbModPanelModule.INSTANCE));
        // 把「服务端同步数值」行挂到 tcclib 的 tooltip 扩展点上（幂等）。
        XlvbTooltipExtension.register();
        // 虚数抗性是平值点数（原生值 1.0 = 一点），不是 0..1 的比例；登记给 tcclib 面板按 +1 显示。
        WeaponModStats.registerFormat(XlAttributes.imaginaryDamageResistance(), WeaponModStats.ValueFormat.FLAT_INTEGER);
        // 祭坛特效 .fx 资源：首次启动生成默认参数到 ldlib/ 目录（已存在不覆盖，
        // 玩家用 /photon_editor 调参导出的文件不会被冲掉）。
        event.enqueueWork(() -> AltarFxAssets.ensureAll(LDLib.getLDLibDir()));
        // 祭坛特效的跨世界复位。ACTIVE 按 BlockPos 索引、跨世界不会自己归零，
        // 旧 FXRuntime 又绑在已卸载的 Level 上；不显式清，下次进入世界时
        // ensureAmbient 会因「ambient 非空」直接返回，常驻法阵光效就再也不出现。
        // 两个入口各管一半：LoggingOut 覆盖「返回标题 / 退服」，Level 卸载覆盖「跨维度 / 换存档」。
        event.enqueueWork(() -> {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                    (net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e)
                            -> AltarPhotonEffects.clearAll());
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                    (net.minecraftforge.event.level.LevelEvent.Unload e) -> {
                        if (e.getLevel().isClientSide()) {
                            AltarPhotonEffects.clearAll();
                        }
                    });
        });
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
