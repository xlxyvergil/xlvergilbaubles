package com.xlxyvergil.xlvergilbaubles.event;

import com.xlxyvergil.xlvergilbaubles.capability.XlCapabilityEvents;

import net.minecraft.world.entity.Entity;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * S5 事件分派层的总入口。
 *
 * <p>本类只做一件事：把六个按事件域拆开的分派类挂到 Forge 游戏总线上，
 * 外加 S13 的能力挂载监听（{@link XlCapabilityEvents#onAttachCapabilities}）。
 * 本工程不使用 {@code @Mod.EventBusSubscriber} 注解（与 {@link XlvbImaginaryHandler}
 * 之外的历史风格保持一致，便于在构造器里显式控制注册顺序），所以由
 * {@link com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles} 的构造器显式调用
 * {@link #register(IEventBus)}。</p>
 *
 * <p><b>分派层的职责边界</b>：只做「守卫 → 取出佩戴者 → 转调」。所有数值
 * （伤害倍率、抗性换算、层数上限）都由 {@code items} 包内各饰品的 public static
 * 入口自己算，分派层不复制、不重算、不二次结算。</p>
 *
 * <p><b>优先级契约</b>见 {@code WORKBREAKDOWN.md} §2.0。与
 * {@link XlvbImaginaryHandler} 已占用的组合（Pre/HIGH、LivingHurt/LOW、
 * LivingHurt/LOWEST、Applicable/LOWEST、LivingHeal/LOWEST、GunPost/NORMAL）
 * 全部错开，各分派类的订阅方法均显式标注优先级，不使用默认值。
 * 免疫分派类（{@link XlvbImmunityEvents}）新增的是
 * LivingAttack/HIGHEST、ProjectileImpact/LOWEST、LivingTick/NORMAL 三个组合，
 * 同样不与上面任何一条重叠。</p>
 */
public final class XlvbEvents {

    /** 防止构造器被重复调用时二次注册（事件总线对同一实例重复注册会重复触发）。 */
    private static boolean registered;

    private XlvbEvents() {
    }

    /**
     * 把 S5 的四个分派类与 S6 的铁砧分派类注册到 Forge 游戏总线。
     *
     * <p>必须在 curios 槽位注册（IMC）之后调用：分派器里用
     * {@code CurioSearchHelper} 查佩戴，槽位标签先落地才不会漏掉白名单内的槽位。
     * 空白之键的数据包监听器（{@code CurioLinkRegistry::onAddReloadListener}）在
     * {@code Xlvergilbaubles} 里注册于本方法之后：重载只读物品注册表，紧随其后即可。</p>
     *
     * @param gameBus Forge 游戏总线，通常是 {@code MinecraftForge.EVENT_BUS}
     */
    public static void register(IEventBus gameBus) {
        if (registered) {
            return;
        }
        registered = true;

        // 枪械域：EntityHurtByGunEvent.Pre / .Post、EntityKillByGunEvent
        gameBus.register(XlvbGunEvents.class);
        // 近战域：LivingHurtEvent（HIGH = 追加虚数伤害观察组，NORMAL = 数值改写组）
        gameBus.register(XlvbMeleeEvents.class);
        // 节拍域：PlayerTickEvent / ServerTickEvent
        gameBus.register(XlvbTickEvents.class);
        // 刷新域：CurioChange/Equip/Unequip、LivingEquipmentChange、MobEffect Added/Remove/Expired
        // → 脏标记 → ServerTickEvent(END) 冲销，补齐「派生属性随底层属性变化重算」的接线缺口。
        gameBus.register(XlvbRefreshEvents.class);
        // 空白之键出手对齐：LivingHurt / EntityHurtByGunEvent.Pre（NORMAL），按源属性当前值重写联动修饰符。
        gameBus.register(XlvbKongbaiSyncEvents.class);
        // 杂项域：LivingHeal / LivingDeath / MobEffectEvent / 钓鱼 / 掉落 / 传送
        gameBus.register(XlvbMiscEvents.class);
        // 事件饰品域：CurioChangeEvent（survival_time 起表/结算）+ PlayerLoggedIn/Out（离线对账）。
        // 击杀/枪杀/钓鱼/袭击不在这里监听 —— 分别由 XlvbMiscEvents、XlvbGunEvents、RaidMixin 转调，
        // 避免同一条事件被两个 handler 各记一次。
        gameBus.register(XlvbEventCurioEvents.class);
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
