package com.xlxyvergil.xlvergilbaubles.event;

import com.xlxyvergil.xlvergilbaubles.capability.XlCapabilityEvents;

import net.minecraft.world.entity.Entity;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * S5 事件分派层的总入口。
 *
 * <p>本类只做一件事：把按事件域拆开的各个分派类挂到 Forge 游戏总线上。
 * 本工程不使用 {@code @Mod.EventBusSubscriber} 注解（便于在构造器里显式控制注册顺序），
 * 所以由 {@link com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles} 的构造器显式调用
 * {@link #register(IEventBus)}。</p>
 *
 * <p><b>分派层的职责边界</b>：只做「守卫 → 取出持有者 → 转调」。所有数值
 * （伤害倍率、抗性换算、层数上限）都由 {@code items} 包内各改装件的 public static
 * 入口自己算，分派层不复制、不重算、不二次结算。</p>
 */
public final class XlvbEvents {

    /** 防止构造器被重复调用时二次注册（事件总线对同一实例重复注册会重复触发）。 */
    private static boolean registered;

    private XlvbEvents() {
    }

    /**
     * 把各分派类注册到 Forge 游戏总线。
     *
     * <p>必须在 武器改装槽组注册之后调用：分派器里用
     * {@code XlvbModLookup} 查装配，槽位标签先落地才不会漏掉白名单内的槽位。
     * {@code Xlvergilbaubles} 里注册于本方法之后：重载只读物品注册表，紧随其后即可。</p>
     *
     * @param gameBus Forge 游戏总线，通常是 {@code MinecraftForge.EVENT_BUS}
     */
    public static void register(IEventBus gameBus) {
        if (registered) {
            return;
        }
        registered = true;
        com.xlxyvergil.xlvergilbaubles.defense.DamageMitigation.register();
        // 安装成功快照钩子（读取实际安装者属性；不在准入试探/绑定玩家处采样）
        XlvbBoundSnapshotInstaller.register();

        // 枪械域：EntityHurtByGunEvent.Pre / .Post、EntityKillByGunEvent
        gameBus.register(XlvbGunEvents.class);
        // 近战域：LivingHurtEvent（HIGH = 追加虚数伤害观察组，NORMAL = 数值改写组）
        gameBus.register(XlvbMeleeEvents.class);
        // 节拍域：PlayerTickEvent / ServerTickEvent
        gameBus.register(XlvbTickEvents.class);
        // 刷新域：LivingEquipmentChange、MobEffect Added/Remove/Expired
        // → 脏标记 → ServerTickEvent(END) 冲销，补齐「派生属性随底层属性变化重算」的接线缺口。
        gameBus.register(XlvbRefreshEvents.class);
        // 仅在原版 tooltip 收集期间隐藏真我/梅比乌斯全属性生成的逐属性原生修饰符行。
        gameBus.register(com.xlxyvergil.xlvergilbaubles.attribute.XlvbHiddenFullAttributeTooltips.class);
        // 配方产出的武器改装件绑定到触发合成的玩家（祭坛自定义配方在成品算出时另行绑定）。
        // 杂项域：LivingHeal / LivingDeath / MobEffectEvent / 钓鱼 / 掉落 / 传送
        gameBus.register(XlvbMiscEvents.class);
        // 事件改装件域：survival_time 逐 tick 结算 + PlayerLoggedIn/Out（离线对账）。
        // 击杀/枪杀/钓鱼/袭击不在这里监听 —— 分别由 XlvbMiscEvents、XlvbGunEvents、RaidMixin 转调，
        // 避免同一条事件被两个 handler 各记一次。
        gameBus.register(XlvbEventHandlers.class);
        gameBus.register(XlvbLivingDeathHandler.class);
        gameBus.register(XlvbGunKillHandler.class);
        // 气息遮蔽域：MobEffectEvent.Added（三档渡鸦的脱战）+ LivingHurtEvent（出手即压时长）。
        // 由 mixin 承担「隐身可见度 / 索敌拦截」，事件层只做一次性的范围脱战。
        gameBus.register(QiXiZheBiHandler.class);
        // 免疫保护域：LivingAttackEvent（硬免疫，HIGHEST）+ ProjectileImpactEvent（弹射物穿透，LOWEST）
        // + LivingTickEvent（持续灭火，NORMAL）。这族在旧工程是 4 个独立处理器，新工程合成一个分派类；
        // 取消伤害与 LivingHurtEvent 的比例减伤是两件事，不能合并进 XlvbMeleeEvents。
        gameBus.register(XlvbImmunityEvents.class);
        // 能力挂载域：AttachCapabilitiesEvent<Entity>（只给 Player 挂 S13 的两个能力）。
        // 这是「泛型事件」，必须用 addGenericListener(Entity.class, …)：普通 addListener 在
        // 泛型擦除后拿不到 Event 子类，运行期直接抛
        // IllegalArgumentException: Cannot register a generic event listener with addListener。
        // 用方法引用而不是 .class 注册：XlCapabilityEvents 里还有只该走 mod 总线的
        // RegisterCapabilitiesEvent 监听，按类整挂会把它丢进游戏总线（那一条注册不上能力）。
        gameBus.addGenericListener(Entity.class, XlCapabilityEvents::onAttachCapabilities);
    }
}



