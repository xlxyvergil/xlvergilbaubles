package com.xlxyvergil.xlvergilbaubles;

import com.xlxyvergil.tcclib.net.VariantSync;
import com.xlxyvergil.tcclib.registry.LibRarities;
import com.xlxyvergil.tcclib.util.LibEffectGuard;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.capability.XlCapabilityEvents;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.event.XlvbEvents;
import com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementDataStore;
import com.xlxyvergil.xlvergilbaubles.link.CurioLinkRegistry;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNetSync;
import com.xlxyvergil.xlvergilbaubles.recipe.XlRecipes;
import com.xlxyvergil.xlvergilbaubles.registry.XlCreativeTab;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.registry.XlMobEffects;
import com.xlxyvergil.xlvergilbaubles.variant.XlBoundVariantDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.InterModComms;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.theillusivec4.curios.api.SlotTypeMessage;

/**
 * Xlvergil's BH3 Baubles —— 碧蓝档案（Honkai Impact 3rd）系列 Curios 饰品。
 *
 * <p>本类只负责注册接线：属性 DeferredRegister 与注入监听、效果注册、配置装载、物品与创造页、
 * 配方序列化器、事件分派层、玩家能力、成就/进化装载、空白之键规则表、网络层 —— 全部集中在这里，
 * 不散落在各类的静态初始化里。</p>
 */
@Mod(Xlvergilbaubles.MODID)
public class Xlvergilbaubles {
    public static final String MODID = "xlvergilbaubles";
    public static final Logger LOGGER = LoggerFactory.getLogger("XlvergilBaubles");

    /**
     * Forge 47.x 起支持构造器注入 {@link FMLJavaModLoadingContext}（替代已过时的
     * 无参构造器 + {@code FMLJavaModLoadingContext.get()} 静态取值）。
     */
    public Xlvergilbaubles(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();

        // 属性注册（DeferredRegister 必须挂 mod 总线）
        XlAttributes.register(modBus);
        // 属性注入：对所有 LivingEntity 类型补齐，不能只补 Player（否则狼 / 僵尸当攻击者会抛
        // "Can't find attribute ..."，旧工程实测崩溃）
        modBus.addListener(XlAttributes::injectIntoEntities);

        // 配置：COMMON，S3 只建虚数三段，S9 在同一 SPEC 上扩展（见 XlvbConfig 类注释）
        XlvbConfig.register(context);

        // 效果注册：本切片只挂虚数两件，其余 18 件在 tcclib
        XlMobEffects.register(modBus);

        // 效果保护：把本模组的命名空间登记进 tcclib 的守卫集合（「哪些效果受保护」的唯一判据）。
        // 不登记就只有 tcclib 自己的效果受保护 —— xlvb 的 imaginary_collapse / imaginary_infection
        // 会同时逃过「直接改表」与「按名移除」两条路径（三层保护见 LibEffectGuard 类文档）。
        // 必须早于任何效果施加/移除，放在注册处最自然；registerNamespace 幂等。
        LibEffectGuard.registerNamespace(Xlvergilbaubles.MODID);

        // 变体稀有度：minecraft:rare / minecraft:epic 需要在启用阶段之前登记进 LibRarities，
        // 否则 CurioVariantItem#getRarity 取不到 id 会静默回落 COMMON（declare 幂等）
        LibRarities.declare();

        // 档位已并入每份变体 JSON 的 tier 字段。共用库不认识这个字段，所以由本模组提供
        // 变体定义的构造方式（子类 XlBoundVariantDefinition），必须早于数据包重载。
        VariantDatapackSource.setDefinitionFactory(XlBoundVariantDefinition::parse);

        // 26 个变体饰品宿主与创造页
        XlItems.register(modBus);
        XlCreativeTab.register(modBus);

        // 崩坏结晶的自定义配方类型。必须在数据包装载之前进 DeferredRegister —— 配方 JSON 里的
        // "type": "xlvergilbaubles:collapse_crystal_craft" 在 ReloadableResourceManager 同步
        // 加载时就要求序列化器已注册，晚一步整个数据包会以「Unknown recipe serializer」失败。
        XlRecipes.register(modBus);

        // Curios 槽位（tcc_3rd / tcc_tdk / tcc_kb 保持旧 id，只换注册方）
        modBus.addListener(Xlvergilbaubles::intermodStuff);

        // S5 事件分派层。顺序理由：① 必须在 curios 槽位 IMC 之后 —— 分派器用
        // CurioSearchHelper 查佩戴，槽位标签先落地才不会漏掉白名单内的槽位；
        // ② 在下面的空白之键 AddReloadListenerEvent 之前 —— 数据包重载会读饰品变体定义，
        // 分派器先接线可以保证重载期间的 tick 与伤害事件已有归属。
        XlvbEvents.register(MinecraftForge.EVENT_BUS);

        // S13 玩家能力：RegisterCapabilitiesEvent 属 mod 总线（能力注册必须在 mod 加载期完成，
        // 晚了 CapabilityManager 就查不到）；AttachCapabilitiesEvent<Entity> 的挂载监听由
        // XlvbEvents.register 内部挂到 game 总线 —— 保持「事件接线只有一个入口」。
        XlCapabilityEvents.register(modBus);

        // S6 成就 / 进化定义：数据源已从数据包搬到 config 目录
        // （config/xlvergilbaubles/achievement_definitions.json，jar 内种子首启释放）。
        // 不再走 AddReloadListenerEvent —— 那份文件不属于数据包，重载时机由 XlAchievementDataStore
        // 自己挂 OnDatapackSyncEvent 控制。ServerAboutToStartEvent 保证专服（无玩家）也出装载日志。
        MinecraftForge.EVENT_BUS.addListener(XlAchievementDataStore::onServerAboutToStart);

        // 空白之键联动规则：同样是 AddReloadListenerEvent（game bus），挂在上面那条之后 ——
        // 规则表只依赖物品注册表，与进化链解析互不影响，顺序上放在后面便于日志排查。
        MinecraftForge.EVENT_BUS.addListener(CurioLinkRegistry::onAddReloadListener);

        // 开发期调试命令（/xlvbdebug）在独立 debug 源码集（src/debug/java，独立 'debug' source set）：
        // 只进 runClient / runServer 的 dev 类路径，不进发布 jar。注册入口是 debug 源码集里的
        // XlvbDebugRegistration（@Mod.EventBusSubscriber），本类因此对 debug 包零引用 ——
        // 否则发布产物里没有那个类，类加载阶段就会 NoClassDefFoundError。
        // 命令本身仍受 -Dxlvb.debug=true 控制（gradle.properties 的 xlvb_debug，交付态 false）。

        // S8 网络层：通道与包注册（幂等，重复调用无副作用）。必须早于下面的同步触发点接线，
        // 否则 PlayChannelHandler 还没注册，登录事件里发第一个包就会抛「missing channel」。
        XlvbNet.register();
        // 配置同步触发点：① ModConfigEvent 属 mod 总线（只在本模组那份 SPEC 重载时发出）；
        // ② 登录/退出属 game 总线。离线玩家天然不在 getPlayers() 里，无需额外判定。
        modBus.addListener(XlvbNetSync::onConfigReload);
        MinecraftForge.EVENT_BUS.addListener(XlvbNetSync::onPlayerLogin);
        MinecraftForge.EVENT_BUS.addListener(XlvbNetSync::onPlayerLogout);

        // 变体定义（服务端 → 客户端，按命名空间）：OnDatapackSyncEvent 同时覆盖玩家登录与 /reload，
        // 客户端拿不到定义时变体物品会渲染成紫黑缺贴图格、tooltip 报「数据缺失」、创造页为空。
        // 必须用 addListener(Class, Consumer) 的重载 —— 裸 lambda 在泛型擦除下推断不出事件类型。
        MinecraftForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) ->
                VariantSync.onDatapackSync(e, "xlvergilbaubles"));

        // 空白之键联动规则同步：同一个 OnDatapackSyncEvent（登录 + /reload 都覆盖）。
        MinecraftForge.EVENT_BUS.addListener(XlvbNetSync::onDatapackSync);

        // 成就 / 进化定义的下发：OnDatapackSyncEvent 覆盖登录与 /reload（/reload 时 getPlayer()==null
        // 会先重读 config 文件），PlayerLoggedInEvent 再补一次 —— 两者同 tick 由去重表保证只发一份。
        MinecraftForge.EVENT_BUS.addListener(XlAchievementDataStore::onDatapackSync);
        MinecraftForge.EVENT_BUS.addListener(XlAchievementDataStore::onPlayerLogin);
        // 下线清去重表，避免重连后 UUID + tick 恰好撞上被误判成「刚发过」
        MinecraftForge.EVENT_BUS.addListener(XlAchievementDataStore::onPlayerLogout);

        LOGGER.info("Xlvergil's BH3 Baubles initialising");
    }

    /**
     * Curios 槽位注册（IMC）。槽位 id、尺寸、是否隐藏、图标路径全部沿用旧工程，避免旧存档与
     * 数据包里的 {@code curio_variants.slot} / 标签目录对不上。
     */
    private static void intermodStuff(InterModEnqueueEvent event) {
        registerCurioType("tcc_3rd", 1, false, id("slot/tcc_3rd"));
        registerCurioType("tcc_tdk", 1, false, id("slot/tcc_tdk"));
        // 空白之键：女仆刻意不支持（产品口径）。槽位实体数据（data/xlvergilbaubles/curios/entities/tcc_kb.json）
        // 只列 player，KongbaiZhijian.canEquip 也只接受 Player，故女仆不可佩戴；将来接 MaidCompat 需两处同时放开。
        registerCurioType("tcc_kb", 1, false, id("item/kongbai_zhijian"));
    }

    private static void registerCurioType(final String identifier, final int slots,
                                          final boolean isHidden, final ResourceLocation icon) {
        final SlotTypeMessage.Builder message = new SlotTypeMessage.Builder(identifier);
        message.size(slots);
        if (isHidden) {
            message.hide();
        }
        if (icon != null) {
            message.icon(icon);
        }
        InterModComms.sendTo("curios", SlotTypeMessage.REGISTER_TYPE, () -> message.build());
    }

    /** 统一的资源路径构造，namespace 恒为 {@link #MODID}。 */
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
