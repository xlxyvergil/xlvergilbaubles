package com.xlxyvergil.xlvergilbaubles;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.tcclib.registry.LibRarities;
import com.xlxyvergil.tcclib.util.LibEffectGuard;
import com.xlxyvergil.xlvergilbaubles.altar.XlAltarRecipes;
import com.xlxyvergil.xlvergilbaubles.altar.multiblock.MultiBlockManager;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.capability.XlCapabilityEvents;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.event.XlvbEvents;
import com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry;
import com.xlxyvergil.xlvergilbaubles.link.CurioLinkRegistry;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNetSync;
import com.xlxyvergil.xlvergilbaubles.particle.XlParticles;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import com.xlxyvergil.xlvergilbaubles.registry.XlCreativeTab;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.registry.XlMenus;
import com.xlxyvergil.xlvergilbaubles.registry.XlMobEffects;
import com.xlxyvergil.xlvergilbaubles.registry.XlSounds;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.InterModComms;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.InterModEnqueueEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.theillusivec4.curios.api.SlotTypeMessage;

/**
 * Xlvergil's BH3 Baubles —— 碧蓝档案（Honkai Impact 3rd）系列 Curios 饰品。
 *
 * <p>本类只负责注册接线：属性 DeferredRegister 与注入监听、效果注册、配置装载、物品与创造页、
 * 菜单 / 粒子 / 配方序列化器、方块与实体类型、Curios 槽位、事件分派层、玩家能力、
 * 空白之键规则表、网络层 —— 全部集中在这里，不散落在各类的静态初始化里。</p>
 *
 * <p><b>注册顺序</b>与 1.20.1 源工程逐条对齐（见构造器内的注释）：改动顺序会改变创造页排版、
 * 数据包装载时机与事件归属，不是纯风格问题。</p>
 */
@Mod(Xlvergilbaubles.MODID)
public class Xlvergilbaubles {
    public static final String MODID = "xlvergilbaubles";
    public static final Logger LOGGER = LoggerFactory.getLogger("XlvergilBaubles");

    /**
     * 1.21.1（NeoForge）：构造器由 mod 加载器注入 {@link IEventBus} 与 {@link ModContainer}。
     *
     * <p>旧的「加载上下文」入口类已随版本移除；配置文件也不再由全局上下文登记，
     * 而是登记到本模组自己的容器上（见 {@link XlvbConfig#register(ModContainer)}）。</p>
     */
    public Xlvergilbaubles(IEventBus modBus, ModContainer modContainer) {

        // 属性注册（DeferredRegister 必须挂 mod 总线）
        XlAttributes.register(modBus);
        // 属性注入：对所有 LivingEntity 类型补齐，不能只补 Player（否则狼 / 僵尸当攻击者会抛
        // "Can't find attribute ..."，旧工程实测崩溃）
        modBus.addListener(XlAttributes::injectIntoEntities);

        // 配置：COMMON，只在本模组自己的 SPEC 上扩展（见 XlvbConfig 类注释）
        XlvbConfig.register(modContainer);

        // 效果注册：本切片只挂虚数两件，其余 18 件在 tcclib
        XlMobEffects.register(modBus);
        XlSounds.register(modBus);

        // 效果保护：把本模组的命名空间登记进 tcclib 的守卫集合（「哪些效果受保护」的唯一判据）。
        // 不登记就只有 tcclib 自己的效果受保护 —— xlvb 的 imaginary_collapse / imaginary_infection
        // 会同时逃过「直接改表」与「按名移除」两条路径（三层保护见 LibEffectGuard 类文档）。
        // 必须早于任何效果施加/移除，放在注册处最自然；registerNamespace 幂等。
        LibEffectGuard.registerNamespace(Xlvergilbaubles.MODID);

        // 变体稀有度：minecraft:rare / minecraft:epic 需要在启用阶段之前登记进 LibRarities，
        // 否则 CurioVariantItem#getRarity 取不到 id 会静默回落 COMMON（declare 幂等）
        LibRarities.registerVanillaDefaults();

        // tcclib 0.3.0 武器改装件引擎：登记通用 weapon_mods 数据源并注册 xlvb 的两个自有槽组
        // （逐火之蛾/神之键）；tcclib 只在 TCC 安装时自行 init，xlvb 单独安装也必须登记。
        com.xlxyvergil.tcclib.weapon.WeaponModDefinitions.init();
        com.xlxyvergil.xlvergilbaubles.weapon.XlvbWeaponSlots.register();

        // 档位（tier）是每份变体 JSON 里的私有字段，由本模组自己的 XlBoundVariantDefinition
        // 从 ItemVariantDatapackSource.findRawJson(...) 现读现校验；共用库不认识它，也不需要任何登记。

        // 26 个变体饰品宿主与创造页
        XlItems.register(modBus);
        XlCreativeTab.register(modBus);

        // 菜单类型（泰辛商店）。必须挂在 mod 总线上，且要早于任何 openScreen ——
        // 开屏包里含 menuType 的注册名，晚注册会在客户端抛 "Unknown menu type"。
        // 阶段 1 只挂空壳注册器，条目由阶段 3 填入。
        XlMenus.register(modBus);
        // 自定义粒子类型（祭坛物品碎屑）。阶段 1 只挂空壳注册器，条目由阶段 2 填入。
        XlParticles.register(modBus);

        // 自定义配方序列化器。必须在数据包装载之前进 DeferredRegister —— 配方 JSON 里的
        // "type": "xlvergilbaubles:<serializer>" 在 ReloadableResourceManager 同步
        // 加载时就要求序列化器已注册，晚一步整个数据包会以「Unknown recipe serializer」失败。
        XlAltarRecipes.register(modBus);
        // 商店商品条目：同样是「借配方系统做数据包」的一条 RecipeType
        // （data/<ns>/recipe/shop/*.json），随原版配方加载并同步客户端。
        com.xlxyvergil.xlvergilbaubles.shop.XlShopRecipes.register(modBus);
        // 服务器起来就把商店目录算热：首屏不用等玩家开界面才惰性构建，
        // 启动日志里也能直接看到「上架几条」。
        NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.server.ServerStartedEvent event)
                        -> com.xlxyvergil.xlvergilbaubles.shop.XlShopCatalog.rebuild());

        // 多方块结构注册表：只填静态列表，不碰注册表。漏了这一步设计图右键会静默无反应
        // （列表为空 → 循环不进入 → 落到「已成型」分支，日志一句都没有）。必须早于任何交互。
        MultiBlockManager.init();

        // Patchouli 手册（可选前置）：多方块结构图解。外层 isLoaded 是软检测，没装手册的玩家
        // 连监听器都不注册，也绝不会触碰 Patchouli 的类；注册放 common setup 是因为
        // PatchouliAPI.get() 要等 Patchouli 自己完成静态初始化。祭坛本体不依赖手册。
        if (net.neoforged.fml.ModList.get().isLoaded("patchouli")) {
            modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) ->
                    event.enqueueWork(com.xlxyvergil.xlvergilbaubles.compat.patchouli.PatchouliCompat::init));
        }

        // Curios 仅保留两个残留饰品槽（tcc_kb / tcc_event）；逐火之蛾与神之键已改为武器改装件
        modBus.addListener(Xlvergilbaubles::intermodStuff);

        // 方块：祭坛 / 基座 / 泰辛工作台。必须在事件分派层之前接线 ——
        // 分派器与商店会按注册表查这些 id。阶段 1 是空注册器。
        XlBlocks.register(modBus);

        // S5 事件分派层。顺序理由：① 必须在 curios 槽位 IMC 之后 —— 分派器用
        // CurioSearchHelper 查佩戴，槽位标签先落地才不会漏掉白名单内的槽位；
        // ② 在下面的空白之键 AddReloadListenerEvent 之前 —— 数据包重载会读饰品变体定义，
        // 分派器先接线可以保证重载期间的 tick 与伤害事件已有归属。
        XlvbEvents.register(NeoForge.EVENT_BUS);

        // S13 玩家能力：RegisterCapabilitiesEvent 属 mod 总线（能力注册必须在 mod 加载期完成，
        // 晚了能力注册器就查不到）；AttachCapabilitiesEvent<Entity> 的挂载监听由
        // XlvbEvents.register 内部挂到 game 总线 —— 保持「事件接线只有一个入口」。
        XlCapabilityEvents.register(modBus);

        // 空白之键联动规则：同样是 AddReloadListenerEvent（game bus），挂在上面那条之后 ——
        // 规则表只依赖物品注册表，与进化链解析互不影响，顺序上放在后面便于日志排查。
        NeoForge.EVENT_BUS.addListener(CurioLinkRegistry::onAddReloadListener);

        // 记录残片表：同样是 AddReloadListenerEvent（game bus）。残片条件是数据包定义的，
        // 增删残片只改 data/<ns>/record_fragments/*.json，不用动代码。
        NeoForge.EVENT_BUS.addListener(RecordFragmentRegistry::onAddReloadListener);

        // 开发期调试命令（/xlvbdebug）在独立 debug 源码集（src/debug/java，独立 'debug' source set）：
        // 只进 runClient / runServer 的 dev 类路径，不进发布 jar。注册入口是 debug 源码集里的
        // XlvbDebugRegistration（@Mod.EventBusSubscriber），本类因此对 debug 包零引用 ——
        // 否则发布产物里没有那个类，类加载阶段就会 NoClassDefFoundError。
        // 命令本身仍受 -Dxlvb.debug=true 控制（gradle.properties 的 xlvb_debug，交付态 false）。

        // S8 网络层：通道与包注册（幂等，重复调用无副作用）。必须早于下面的同步触发点接线，
        // 否则 PlayChannelHandler 还没注册，登录事件里发第一个包就会抛「missing channel」。
        modBus.addListener(XlvbNet::register);
        // 配置同步触发点：① ModConfigEvent 属 mod 总线（只在本模组那份 SPEC 重载时发出）；
        // ② 登录/退出属 game 总线。离线玩家天然不在 getPlayers() 里，无需额外判定。
        modBus.addListener(XlvbNetSync::onConfigReload);
        NeoForge.EVENT_BUS.addListener(XlvbNetSync::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(XlvbNetSync::onPlayerLogout);

        // 空白之键联动规则同步：OnDatapackSyncEvent（登录 + /reload 都覆盖）。
        NeoForge.EVENT_BUS.addListener(XlvbNetSync::onDatapackSync);

        LOGGER.info("Xlvergil's BH3 Baubles initialising");
    }

    /**
     * Curios 槽位注册（IMC）。槽位 id、尺寸、是否隐藏、图标路径全部沿用旧工程，避免旧存档与
     * 数据包里的 {@code curio_variants.slot} / 标签目录对不上。
     */
    private static void intermodStuff(InterModEnqueueEvent event) {
        // 空白之键：女仆刻意不支持（产品口径）。槽位实体数据（data/xlvergilbaubles/curios/entities/tcc_kb.json）
        // 只列 player，KongbaiZhijian.canEquip 也只接受 Player，故女仆不可佩戴；将来接 MaidCompat 需两处同时放开。
        registerCurioType("tcc_kb", 1, false, id("item/kongbai_zhijian"));
        // 事件饰品槽位（tcc_event）：1 格、不隐藏、图标复用 event_charm。
        // 缺了这条 IMC，或缺 data/curios/tags/items/tcc_event.json，右键装备会静默失败。
        registerCurioType("tcc_event", 1, false, id("item/event_charm"));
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
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
