package com.xlxyvergil.xlvergilbaubles.event;

import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.entity.ai.attributes.Attribute;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.GunDamageSourcePart;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.items.XukongWancang;
import com.xlxyvergil.xlvergilbaubles.registry.XlMobEffects;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryInfectionHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.minecraft.core.Holder;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * 虚数体系的<b>唯一</b>事件聚合点：转伤、抗性结算、施感染、治疗否决、效果施加否决全在这里。
 *
 * <p>设计来自 {@code WORKBREAKDOWN.md} §2.2.3「虚数感染是全局单点」：旧工程把这些逻辑摊在
 * {@code TccAttributeEvents} 里，与吸血/溢疗、效果保护混在一起；本类只收虚数部分。</p>
 *
 * <p><b>吸血 / 溢疗完全由 tcclib 的 {@code LifeStealOverhealHandler} 统一处理，本类不参与。</b>
 * 该类固定 {@code LOWEST}，并且对<b>所有</b> {@code LivingIncomingDamageEvent} 生效——它没有虚数伤害跳过分支
 * （只有类 javadoc 提到旧入口 {@code applyImaginary} 已被删）。因此本类<b>不得</b>再重实现或调用
 * 第二份吸血/溢疗，否则一发虚数伤害会结算两次。顺序天然正确：本类的抗性在 {@code LOW} 改写
 * {@code amount}，tcclib 的 {@code LOWEST} 读到的就是减抗后的最终值。</p>
 *
 * <p><b>优先级严格按 §2.0 契约</b>：</p>
 * <ol>
 *   <li>{@code EntityHurtByGunEvent.Pre} → {@code HIGH}：伤害构造成型前转虚数；</li>
 *   <li>{@code LivingIncomingDamageEvent} → {@code LOW}：抗性结算（改写 {@code amount}，<b>禁用 LOWEST</b>，
 *       且必须早于 tcclib 的 LOWEST 只读层）；</li>
 *   <li>{@code LivingIncomingDamageEvent} → {@code LOWEST}：只读观察，施感染，不改数值；</li>
 *   <li>{@code LivingHealEvent} → {@code LOWEST}：观察类，感染 / 崩解期间否决自然回血；</li>
 *   <li>{@code MobEffectEvent.Applicable} → {@code LOWEST}：不涉数值，只要最终发言权；</li>
 *   <li>{@code EntityHurtByGunEvent.Post} → {@code NORMAL}：<b>不是 LOWEST</b>——xlv 的蓄力清零类
 *       处理器在 LOWEST，凡是要读「尚未清零的状态」或在 LOWEST 之后还要发号施令的，必须留在 NORMAL。</li>
 * </ol>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class XlvbImaginaryHandler {

    /** 虚数侵染来源攻击者的 NBT 键（虚数崩解结算击杀归属时读它）。 */
    public static final String INFECTION_ATTACKER_KEY = "tcc_infection_attacker";

    /**
     * 同一 tick 内已施加过侵染的标记（值是 {@code gameTime + 1}，用 0 表示"没有记录"）。
     * 存在的理由：侵染有两个入口——{@code LivingIncomingDamageEvent} 的 LOWEST 观察者（覆盖全部虚数伤害）
     * 与 {@code EntityHurtByGunEvent.Post}（旧版的子弹标记入口）。两者都会对同一发子弹生效，
     * 没有这个闸门一发子弹会叠 2 层。
     */
    private static final String INFECTION_TICK_KEY = "xlvb_imaginary_infection_tick";

    /**
     * 重入防护：目标在 {@link #applyImaginaryDamage} 的 hurt 路径期间加入本集合，
     * 避免饰品监听器在附加伤害结算过程中再次发起附加伤害造成递归。
     */
    private static final Set<LivingEntity> BONUS_HURT_GUARD =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private XlvbImaginaryHandler() {
    }

    // ------------------------------------------------------------------ 1. 转虚数（HIGH）

    /**
     * 枪械伤害转虚数。本方法只做「原语分发」：要不要转由饰品通过
     * {@link ImaginaryConversionHelper#registerConversionGate} 登记，S3 没有登记者时原样通过。
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onGunHurtPre(EntityHurtByGunEvent.Pre event) {
        if (ImaginaryConversionHelper.isConversionRequested(event)) {
            ImaginaryConversionHelper.convertToImaginary(event);
        }
    }

    // ------------------------------------------------------------------ 2. 抗性结算（LOW）

    /**
     * 虚数伤害统一结算入口：显式入口（{@link #applyImaginaryDamage}）与直接走 hurt 管线的虚数伤害
     * 都在此应用抗性结算。抗性只在此处结算一次，避免重复结算。
     *
     * <p>必须 {@code LOW}：{@code LOWEST} 已被 tcclib 的只读层占用，改写 {@code amount} 的 handler
     * 放进去就等于绕过抗性（详见 §2.0 硬约束 2）。</p>
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurtResistance(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || target.isDeadOrDying()) return;

        DamageSource source = event.getSource();
        if (!source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG)) return;

        event.setAmount(resolveFinalImaginaryDamage(target, source, event.getAmount()));
        // 吸血 / 溢疗不在这里补：tcclib 的 LifeStealOverhealHandler 固定 LOWEST、对**所有** LivingIncomingDamageEvent
        // 生效（没有虚数跳过分支），它在 LOW 之后读到的 amount 就是上面这个减抗后的值。本类若再算一遍
        // 就是二次结算——S3 曾有一份「旧 applyImaginary」的重实现，已删除。
    }

    // ------------------------------------------------------------------ 3. 施感染（LOWEST 观察）

    /**
     * 只读观察：命中后按攻击者阶位施加虚数侵染。<b>不改 amount</b>，所以放 LOWEST 合规；
     * 同时它晚于抗性结算，目标血量判断用的是结算后的结果。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingHurtObserve(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || target.isDeadOrDying()) return;

        DamageSource source = event.getSource();
        if (!source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG)) return;
        if (source.getEntity() == target) return;
        if (!(source.getEntity() instanceof LivingEntity attacker)) return;

        applyInfection(target, attacker, ImaginaryInfectionHelper.resolveMaxLevel(attacker));
    }

    // ------------------------------------------------------------------ 4. 施加否决（LOWEST）

    /**
     * 虚数效果不受外部"不可施加"判定影响：别的 mod（免疫、疾病抗性、boss 免疫）在
     * {@code MobEffectEvent.Applicable} 里否掉时，本 mod 的效果仍强制放行。
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (event.getResult() == MobEffectEvent.Applicable.Result.APPLY) return;
        Holder<MobEffect> effect = event.getEffectInstance().getEffect();
        ResourceLocation key = BuiltInRegistries.MOB_EFFECT.getKey(effect.value());
        if (key != null && Xlvergilbaubles.MODID.equals(key.getNamespace())) {
            event.setResult(MobEffectEvent.Applicable.Result.APPLY);
        }
    }

    // ------------------------------------------------------------------ 5. 治疗否决（LOWEST）

    /**
     * 感染 / 崩解期间禁止自然回血（旧 {@code TccAttributeEvents.onLivingHeal} 搬运）。
     *
     * <p>{@code LOWEST}：观察类，只否决不改数值。{@code REGENERATION} 是唯一的例外，仍可回血。
     * 契约 §2.0 要求观察类走 LOWEST。</p>
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) return;
        if (!entity.hasEffect(XlMobEffects.IMAGINARY_INFECTION)
                && !entity.hasEffect(XlMobEffects.IMAGINARY_COLLAPSE)) {
            return;
        }
        if (entity.hasEffect(MobEffects.REGENERATION)) return;
        event.setCanceled(true);
    }

    // ------------------------------------------------------------------ 6. 枪击后（NORMAL）

    /**
     * 枪击后施感染（旧 {@code TccAttributeEvents.applyImaginaryInfection} 原样搬运）。
     *
     * <p>与 {@link #onLivingHurtObserve} 的关系：本方法沿旧版语义，从
     * {@code GunDamageSourcePart.NON_ARMOR_PIERCING} 的伤害源判定「这一发已被 Pre 转成虚数」；
     * 观察者按伤害类型判定，两者必然对同一发子弹都成立，靠 {@link #INFECTION_TICK_KEY} 去重，
     * 因此一发子弹只叠 1 层。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onGunHurtPost(EntityHurtByGunEvent.Post event) {
        if (event.getLogicalSide().isClient()) return;

        var hurtEntity = event.getHurtEntity();
        if (!(hurtEntity instanceof LivingEntity living) || living.isDeadOrDying()) return;

        DamageSource source = event.getDamageSource(GunDamageSourcePart.NON_ARMOR_PIERCING);
        if (!source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG)) return;
        if (source.getEntity() == hurtEntity) return;
        if (!(source.getEntity() instanceof LivingEntity attacker)) return;

        applyInfection(living, attacker, ImaginaryInfectionHelper.resolveMaxLevel(attacker));
    }

    // ------------------------------------------------------------------ 伤害入口

    /**
     * 虚数伤害入口（含崩解）：由饰品命中或崩解 DoT 调用，只传基础值，抗性结算统一由
     * {@link #onLivingHurtResistance} 处理。
     */
    public static boolean applyImaginaryDamage(LivingEntity target, DamageSource source, float intendedDamage) {
        if (intendedDamage <= 0) return false;
        if (BONUS_HURT_GUARD.contains(target)) return false;

        // 无需清空 invulnerableTime：虚数伤害类型挂了 minecraft:bypasses_cooldown，
        // 原版 hurt 会跳过无敌帧判断、直接走完整伤害分支。
        if (source.getEntity() instanceof LivingEntity attacker) {
            target.setLastHurtByMob(attacker);
        }

        BONUS_HURT_GUARD.add(target);
        try {
            return target.hurt(source, intendedDamage);
        } finally {
            BONUS_HURT_GUARD.remove(target);
        }
    }

    /** 崩解伤害入口：与其它虚数伤害一致，统一走常规 hurt。由 {@code ImaginaryCollapseEffect} 调用。 */
    public static boolean applyCollapseDamage(LivingEntity target, DamageSource source, float intendedDamage) {
        return applyImaginaryDamage(target, source, intendedDamage);
    }

    /**
     * 虚数抗性结算：{@code baseDamage × (1 - resistance / 100)}，抗性先 clamp 到 {@code [-100, 100]}，
     * 结果四舍五入到 4 位小数（与旧工程逐字一致，改精度会让旧存档的伤害数值漂移）。
     *
     * <p><b>本方法里没有、旧实现里也没有"按侵染层数乘算"的项。</b>旧
     * {@code ImaginaryCollapseEffect} 的层数只作 {@code level <= 0} 的触发闸门
     * （见旧 {@code ImaginaryCollapseEffect.java:38-43}）。侵染层数影响伤害只有一条路径：
     * 每层给目标扣 {@code -5.0} 虚数抗性（{@code ImaginaryInfectionEffect.java:19/27}），
     * 再经本方法的 {@code (1 - resistance / 100)} 被<b>间接</b>放大。
     *
     * <p>所以要调"侵染让伤害变高多少"，改的是每层的抗性削减量；<b>不要在这里乘层数</b>——
     * 那会与抗性扣减叠加成双重放大。
     */
    private static float resolveFinalImaginaryDamage(LivingEntity target, DamageSource source, float baseDamage) {
        if (baseDamage <= 0) return 0;

        double resistance = target.getAttributeValue(XlAttributes.IMAGINARY_DAMAGE_RESISTANCE);
        resistance = Math.max(-100.0, Math.min(100.0, resistance));

        float damageAfterResistance = (float) (baseDamage * (1.0 - resistance / 100.0));

        return (float) ((float) Math.round(damageAfterResistance * 10000.0) / 10000.0);
    }

    // 吸血 / 溢疗没有第二个入口：旧 applyImaginary 的重实现已删除，统一由 tcclib 的
    // LifeStealOverhealHandler（LOWEST、只读、对所有伤害生效）处理，见类 javadoc。

    // ------------------------------------------------------------------ 施加效果

    /** 施加（并堆叠）虚数侵染，层数上限由 {@code maxLevel} 决定；写入来源攻击者供崩解归属。 */
    public static void applyInfection(LivingEntity living, LivingEntity attacker, int maxLevel) {
        if (maxLevel <= 0) return;
        if (!markInfectionTick(living)) return;

        // 虚空万藏 T3 有独立的侵染时长配置，旧版在 applyInfection(Post) 里按变体取；这里补回。
        int duration = XukongWancang.isYzthWorn(attacker)
                ? XlvbConfig.XUKONG_WANCANG_YZTH_INFECTION_DURATION.get()
                : XlvbConfig.INFECTION_DURATION.get();

        Holder<MobEffect> imaginaryInfection = XlMobEffects.IMAGINARY_INFECTION;
        MobEffectInstance existingEffect = living.getEffect(imaginaryInfection);
        int newAmplifier = 0;
        if (existingEffect != null) {
            newAmplifier = Math.min(existingEffect.getAmplifier() + 1, maxLevel - 1);
        }
        MobEffectInstance newInstance = new MobEffectInstance(
                imaginaryInfection,
                duration * 20,
                newAmplifier,
                false, false, true
        );

        // 强制写入：原版实现直接操作 LivingEntity#activeEffects 字段，
        // 不经过可能被 mixin 覆盖为不可变 Map 的 getActiveEffectsMap()，
        // 同时绕过 MobEffectEvent.Added 被其他 mod 取消。
        living.forceAddEffect(newInstance, attacker);

        // 记录来源攻击者用于击杀归属（女仆则记其主人）。
        LivingEntity credited = MaidCompat.resolveOwnerPlayer(attacker);
        living.getPersistentData().putString(
                INFECTION_ATTACKER_KEY, (credited != null ? credited : attacker).getStringUUID());
    }

    /**
     * 施加剧增崩解：写入来源攻击者并施加崩解效果，供各饰品命中时调用。
     * 仅新施加时返回 true；目标已有崩解或已死亡返回 false。
     */
    public static boolean applyCollapse(LivingEntity target, LivingEntity attacker) {
        if (target == null || attacker == null) return false;
        if (target.isDeadOrDying()) return false;
        Holder<MobEffect> collapse = XlMobEffects.IMAGINARY_COLLAPSE;
        if (collapse == null || target.hasEffect(collapse)) return false;

        int duration = XlvbConfig.INFECTION_DURATION.get();
        target.forceAddEffect(new MobEffectInstance(
                collapse,
                duration * 20,
                0,
                false, false, true
        ), attacker);

        // 记录来源攻击者用于击杀归属（女仆则记其主人）。
        LivingEntity credited = MaidCompat.resolveOwnerPlayer(attacker);
        target.getPersistentData().putString(
                INFECTION_ATTACKER_KEY, (credited != null ? credited : attacker).getStringUUID());
        return true;
    }

    /**
     * 同 tick 去重：首次写入返回 {@code true}，同一 tick 内的第二次调用返回 {@code false}。
     * 值存 {@code gameTime + 1}，避免 {@code gameTime == 0} 与"没有记录"（默认 0）撞车。
     */
    private static boolean markInfectionTick(LivingEntity living) {
        long now = living.level().getGameTime() + 1L;
        CompoundTag data = living.getPersistentData();
        if (data.getLong(INFECTION_TICK_KEY) == now) {
            return false;
        }
        data.putLong(INFECTION_TICK_KEY, now);
        return true;
    }
}
