package com.xlxyvergil.xlvergilbaubles.event;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.util.HurtCooldownTracker;
import com.xlxyvergil.xlvergilbaubles.capability.XlAdaptationCapability;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.items.DizangYuhun;
import com.xlxyvergil.xlvergilbaubles.items.Griseo;
import com.xlxyvergil.xlvergilbaubles.items.HeiyuanBaihua;
import com.xlxyvergil.xlvergilbaubles.items.Imer;
import com.xlxyvergil.xlvergilbaubles.items.Kalpas;
import com.xlxyvergil.xlvergilbaubles.items.Su;
import com.xlxyvergil.xlvergilbaubles.items.SummerBeach;
import com.xlxyvergil.xlvergilbaubles.items.WangshiDeHuanmeng;
import com.xlxyvergil.xlvergilbaubles.items.Yuduchen;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * 近战 / 通用受击事件分派器。
 *
 * <p><b>为什么分两档（HIGH + NORMAL）</b>：{@code LivingHurtEvent} 的 LOW 与 LOWEST 已分别由
 * 虚数抗性（{@link XlvbImaginaryHandler}）与 tcclib 的吸血/溢疗只读层处理。按
 * 「改写 amount 的一律上移」规则，本类拿到两档：</p>
 * <ul>
 *   <li>{@code HIGH} = <b>观察组</b>：HeiyuanBaihua / DizangYuhun / Imer / Yuduchen 的
 *       近战追加虚数伤害。这四个入口<b>都不读</b> {@code event.getAmount()}，只做
 *       「目标被近战命中」的旁路结算，放哪一档都不影响本次伤害数值。</li>
 *   <li>{@code NORMAL} = <b>改写组</b>：王的幻梦增幅、苦痛适应、Su/SummerBeach/ZhenWo 减伤
 *       （都在 {@code LivingHurtEvent}，护甲之前，改的是原始伤害），以及 Griseo 受击冷却
 *       （在 {@code LivingDamageEvent}，护甲与吸收之后，改的是最终伤害 —— 阶段选择的理由见
 *       {@link #onLivingDamageCooldown}）。一次命中每条流水线只改一次 amount，
 *       不存在两个互不相知的处理器同时改同一份数值。</li>
 * </ul>
 */
public final class XlvbMeleeEvents {

    private XlvbMeleeEvents() {
    }

    // ------------------------------------------------------------------ HIGHEST：真我结界整次取消

    /**
     * 服务端在 {@code LivingAttackEvent} 取消结界持有者的本次伤害。
     * 这里只查激活集合，不检查安装槽，也不负责计时。直接改血和独立命中后效不经过此判定。
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttackBarrier(LivingAttackEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) {
            return;
        }
        // 激活时校验手持武器，受击时读取服务端按 UUID 维护的结界状态。
        if (ZhenWo.isBarrierActiveWearer(target)) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ HIGH：追加虚数伤害

    /**
     * 近战命中后追加虚数伤害（观察组，不改本次 amount）。
     *
     * <p>守卫链：服务端 → 受击者存活 → 伤害源是原版近战类型
     * （{@code player_attack} / {@code mob_attack}，排除子弹、魔法溅射、爆炸、虚数自伤）
     * → 攻击者可解析且不是受击者本人。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurtImaginaryBonus(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || target.isDeadOrDying()) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG)) {
            return;
        }
        LivingEntity attacker = resolveMeleeAttacker(source);
        if (attacker == null || attacker == target) {
            return;
        }
        HeiyuanBaihua.onMeleeHurt(attacker, target);
        DizangYuhun.onMeleeHurt(attacker, target);
        Imer.onMeleeHurt(attacker, target);
        Yuduchen.onMeleeHurt(attacker, target);
    }

    // ------------------------------------------------------------------ NORMAL：数值改写

    /**
     * 受击数值改写（NORMAL）。固定在一条流水线上，顺序如下：
     * <ol>
     *   <li>攻击方增幅（王的幻梦，含一次掷骰，一次命中只调一次）；</li>
     *   <li>受击方适应（苦痛，逐次叠层减伤）；</li>
     *   <li>受击方减免（Su / SummerBeach / ZhenWo 的 {@code retainFactor} 相乘）。</li>
     * </ol>
     *
     * <p>受击冷却<b>不在这条流水线里</b>：它要按「最终伤害」（护甲与吸收之后）判断并置 0，
     * 因此单独挂在 {@link #onLivingDamageCooldown}（{@code LivingDamageEvent}）。</p>
     *
     * <p>虚数伤害单独走一条，但<b>不是早退</b>：它的元素抗性由 {@link XlvbImaginaryHandler}
     * 在 LOW 结算一次（本类在它之前，故这里不碰抗性），而「王的幻梦增伤 / 适应 / 实体减免」
     * 三段照样要走 —— 旧 {@code DamageResistanceHandler} 对伤害来源没有任何过滤，
     * 虚数伤害同样吃这几段，漏掉就等于给虚数伤害开了免减伤的后门。</p>
     *
     * <p><b>本方法不取消事件</b>：它只按倍率改写 amount。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingHurtAmount(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || target.isDeadOrDying()) {
            return;
        }
        float amount = event.getAmount();
        if (amount <= 0.0F) {
            return;
        }
        DamageSource source = event.getSource();
        // 虚数伤害也要吃「王的幻梦」的增伤：旧 LaZhiYan 在 LivingHurtEvent 里经
        // isActiveAttackSource 认可虚数源，转虚数后的枪伤同样按倍率放大。
        // 抗性仍由 XlvbImaginaryHandler(LOW) 单独结算，这里只乘伤、不重复结算。
        if (source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG)) {
            LivingEntity imaginaryAttacker = resolveSourceEntity(source);
            if (imaginaryAttacker != null && imaginaryAttacker != target) {
                amount = WangshiDeHuanmeng.amplifyDamage(imaginaryAttacker, amount);
            }
            // 旧实现里虚数伤害同样吃适应/比例减伤（DamageResistanceHandler 无来源过滤），
            // 这里补回这两段；抗性已在 XlvbImaginaryHandler(LOW) 结算，不重复。
            float imaginaryAmount = amount;
            imaginaryAmount = applyAdaptation(target, source, imaginaryAmount);
            imaginaryAmount = applyRetention(target, source, imaginaryAmount);
            event.setAmount(imaginaryAmount);
            return;
        }

        LivingEntity attacker = resolveSourceEntity(source);
        if (attacker != null && attacker != target) {
            amount = WangshiDeHuanmeng.amplifyDamage(attacker, amount);
        }
        amount = applyAdaptation(target, source, amount);
        amount = applyRetention(target, source, amount);
        event.setAmount(amount);
    }

    /**
     * Griseo 的受击冷却（{@code LivingDamageEvent}）：冷却期内把<b>最终伤害置 0</b>，
     * 否则本次开始计时。
     *
     * <p><b>为什么挂在 {@code LivingDamageEvent}</b>（1.20.1 与 1.21.1 的阶段差异）：
     * 1.20.1 的 {@code LivingHurtEvent} 是 {@code actuallyHurt} 开头、护甲与吸收<b>之前</b>的事件，
     * 在那里把 amount 置 0 会让 {@code actuallyHurt} 直接 {@code return}（护甲耐久、吸收、
     * 魔法抗性结算全被跳过），而且拿到的只是「原始伤害」，不是最终伤害。{@code LivingDamageEvent}
     * 则是护甲 / 魔法吸收 / 吸收值都结算完、真正扣血之前的最后一站：{@code ForgeHooks.onLivingDamage}
     * 把改写后的值交回 {@code LivingEntity#actuallyHurt}（字节码顺序是
     * {@code f1 = onLivingDamage(...)} → {@code if (f1 != 0) setHealth(getHealth() - f1)}），
     * 所以这里 {@code setAmount(0F)} 的含义正是「这一击成立、但不扣血」。</p>
     *
     * <p><b>置 0 后仍走击退 / 动画</b>：{@code LivingDamageEvent} 在 {@code hurt()} 内部的
     * {@code actuallyHurt} 里派发，返回后 {@code hurt()} 继续执行 {@code markHurt()}（受击动画）、
     * 击退、受击音效，它们都不看本次扣血量。相比之下 1.21.1 的
     * {@code LivingIncomingDamageEvent} 只有「护甲之前」这一站，两个版本只能各取本地最合适的位置，
     * 语义（零伤害、保留后效、不进冷却）保持一致即可。</p>
     *
     * <p><b>完全免伤不启动冷却</b>：这里的 amount 已经是护甲与吸收之后的最终伤害，
     * 它 ≤ 0 说明这一击本来就不扣血，不该消耗冷却 —— 旧 {@code DamageResistanceHandler:48-52}
     * 同样是在 {@code combinedRetain <= 0} 时置 0 后直接 return、不进冷却。
     * 真我结界那种「整次取消」走的是 {@code LivingAttackEvent}，根本到不了这里，天然不消耗冷却。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingDamageCooldown(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || target.isDeadOrDying()) {
            return;
        }
        Integer cooldownTicks = Griseo.hurtCooldownTicks(target);
        if (cooldownTicks == null || cooldownTicks <= 0) {
            return;
        }
        if (HurtCooldownTracker.isInCooldown(target)) {
            event.setAmount(0.0F);
            return;
        }
        if (event.getAmount() <= 0.0F) {
            return;
        }
        HurtCooldownTracker.start(target, cooldownTicks);
    }

    // ------------------------------------------------------------------ 内部工具

    /**
     * 解析「造成伤害的生物」，不做近战/远程判断。
     */
    @Nullable
    private static LivingEntity resolveSourceEntity(DamageSource source) {
        if (source.getEntity() instanceof LivingEntity living) {
            return living;
        }
        if (source.getDirectEntity() instanceof LivingEntity living) {
            return living;
        }
        return null;
    }

    /**
     * 近战攻击源的解析：只有原版 {@code player_attack} / {@code mob_attack} 两种伤害类型算近战。
     *
     * <p>比旧实现（「直接实体是生物」）更严，理由是 S5 的溅射伤害用
     * {@link XlDamageSources#magicDamage} 构造、直接实体也是攻击者本人，若沿用旧判定，
     * 溅射会把四件近战改装件的后效整条链再触发一遍。</p>
     */
    @Nullable
    private static LivingEntity resolveMeleeAttacker(DamageSource source) {
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK)) {
            return null;
        }
        return resolveSourceEntity(source);
    }

    /**
     * 苦痛适应：同一伤害类型连续受击逐次叠层，层数在 {@code maxCount} 封顶，
     * {@code decayTicks} 内没再挨同一类型的打即过期（衰减由 {@code XlvbTickEvents} 驱动）。
     *
     * <p><b>族 id 取当前档位</b>（{@link Kalpas.Adaptation#id()}，即 {@code kalpas} /
     * {@code huajie_zhiyan} / {@code aomie}）：旧 {@code Kalpas} / {@code HuajieZhiyan} /
     * {@code AoMie} 每档注册一个独立 id，进化换档等于换族、从 0 重来。用全局常量会让三档共用一族，
     * 进化后直接继承旧层数。</p>
     *
     * <p><b>bypass 早退</b>：{@code BYPASSES_INVULNERABILITY} / {@code BYPASSES_EFFECTS} 的伤害
     * 不参与适应，也不叠层 —— 旧 {@code AdaptationEventHandler} 在叠层前就整段 return，
     * 否则虚空类（无视无敌帧 / 无视效果减免）的伤害也会把层数喂上去，等于免费叠减伤。</p>
     *
     * <p>未装配 / 主手不是近战时<b>不删条目</b>，只是本次不参与结算：条目会在
     * {@code decayTicks} 内被节拍清扫自然过期。这样「切一下枪再切回来」不会把已经攒下的
     * 层数清掉（旧版切武器不重登记，层数同样保留，只是它继续生效——那是旧版的 bug，
     * 本工程的门在 {@link Kalpas#adaptationOf} 里）。真正卸下改装件时才由
     * {@code Kalpas#removeVariantModifiers} 逐族注销。</p>
     */
    private static float applyAdaptation(LivingEntity target, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypeTags.BYPASSES_EFFECTS)) {
            return amount;
        }
        Kalpas.Adaptation adaptation = Kalpas.adaptationOf(target);
        if (adaptation == null) {
            return amount;
        }
        int stacks = XlAdaptationCapability.recordHit(
                target,
                adaptation.id(),
                source.getMsgId(),
                adaptation.adaptFactor(),
                adaptation.decayTicks(),
                adaptation.maxCount());
        return amount * Kalpas.adaptDamageFactor(stacks, adaptation.adaptFactor());
    }

    /** 受击方减免：三个 {@code retainFactor} 返回 null 表示「不参与」，非 null 时相乘。 */
    private static float applyRetention(LivingEntity target, DamageSource source, float amount) {
        float result = amount;
        Float su = Su.retainFactor(target, source, result);
        if (su != null) {
            result *= su;
        }
        Float summer = SummerBeach.retainFactor(target, source, result);
        if (summer != null) {
            result *= summer;
        }
        Float zhenWo = ZhenWo.retainFactor(target, source, result);
        if (zhenWo != null) {
            result *= zhenWo;
        }
        return result;
    }
}
