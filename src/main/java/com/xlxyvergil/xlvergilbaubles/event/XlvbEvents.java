package com.xlxyvergil.xlvergilbaubles.event;

import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;

import com.xlxyvergil.xlvergilbaubles.altar.XlItemAchievements;

/**
 * S5 事件分派层的总入口。
 *
 * <p>本类只做一件事：把六个按事件域拆开的分派类挂到 Forge 游戏总线上，
 * 数据附件（S13）不需要挂载监听：附件类型注册挂在 mod 总线，由主类构造器收口。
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
     * @param gameBus Forge 游戏总线，通常是 {@code NeoForge.EVENT_BUS}
     */
    public static void register(IEventBus gameBus) {
        if (registered) {
            return;
        }
        registered = true;

        // 枪械域：EntityHurtByGunEvent.Pre / .Post、EntityKillByGunEvent
        gameBus.register(XlvbGunEvents.class);
        // 近战域：LivingIncomingDamageEvent（HIGH = 追加虚数伤害观察组，NORMAL = 数值改写组）
        gameBus.register(XlvbMeleeEvents.class);
        // 节拍域：PlayerTickEvent / ServerTickEvent
        gameBus.register(XlvbTickEvents.class);
        // 刷新域：CurioChange/Equip/Unequip、LivingEquipmentChange、MobEffect Added/Remove/Expired
        // → 脏标记 → ServerTickEvent(END) 冲销，补齐「派生属性随底层属性变化重算」的接线缺口。
        gameBus.register(XlvbRefreshEvents.class);
        // 配方产出的武器改装件绑定到触发合成的玩家（祭坛自定义配方在成品算出时另行绑定）。
        gameBus.register(XlvbBindingEvents.class);
        // 空白之键出手对齐：LivingHurt / EntityHurtByGunEvent.Pre（NORMAL），按源属性当前值重写联动修饰符。
        gameBus.register(XlvbKongbaiSyncEvents.class);
        // 杂项域：LivingHeal / LivingDeath / MobEffectEvent / 钓鱼 / 掉落 / 传送
        gameBus.register(XlvbMiscEvents.class);
        // 气息遮蔽域：MobEffectEvent.Added（三档渡鸦的脱战）+ LivingIncomingDamageEvent（出手即压时长）。
        // 由 mixin 承担「隐身可见度 / 索敌拦截」，事件层只做一次性的范围脱战。
        gameBus.register(QiXiZheBiHandler.class);
        // 免疫保护域：LivingAttackEvent（硬免疫，HIGHEST）+ ProjectileImpactEvent（弹射物穿透，LOWEST）
        // + LivingTickEvent（持续灭火，NORMAL）。这族在旧工程是 4 个独立处理器，新工程合成一个分派类；
        // 取消伤害与 LivingIncomingDamageEvent 的比例减伤是两件事，不能合并进 XlvbMeleeEvents。
        gameBus.register(XlvbImmunityEvents.class);
        // 事件饰品域（阶段 4）：渔获 / 吃鱼 / 佩戴计时 / 破坏 / 合成 / 繁殖 / 登录对账。
        // 击杀类不在这里 —— 它们按「通用击杀」与「枪杀」拆成两个独立处理器，各自持去重表。
        gameBus.register(XlvbEventCurioEvents.class);
        // 事件饰品·通用击杀：LivingDeathEvent(LOWEST) → kill / kill_undead / kill_arthropod
        // / kill_illager / kill_taller / kill_shorter
        gameBus.register(XlvbLivingDeathHandler.class);
        // 事件饰品·枪杀：LivingDeathEvent(LOWEST) + EntityKineticBullet 反查 → gunkill
        gameBus.register(XlvbGunKillHandler.class);
        // 记录残片：AnvilUpdateEvent，把残片上的 eventCond 铭刻进事件饰品。
        gameBus.register(RecordFragmentAnvilHandler.class);
        // 物品类成就：读取 config/xlvergilbaubles/item_achievements.json，按 ItemReq 匹配后放行 advancement。
        // 旧工程用 @Mod.EventBusSubscriber 自挂，1.21.1 统一走这里显式注册。
        gameBus.register(XlItemAchievements.class);
        // 1.21.1：实体级持久数据改用 data attachment（AttachmentType），不再需要
        // AttachCapabilitiesEvent 挂载监听 —— 类型注册在 mod 总线（XlCapabilityEvents.register），
        // 取用直接 player.getData(...)，默认实例由工厂给出。

    }
}
