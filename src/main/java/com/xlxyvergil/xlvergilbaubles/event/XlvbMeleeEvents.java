package com.xlxyvergil.xlvergilbaubles.event;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.util.HurtCooldownTracker;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.items.DizangYuhun;
import com.xlxyvergil.xlvergilbaubles.items.Griseo;
import com.xlxyvergil.xlvergilbaubles.items.HeavenFireJudgment;
import com.xlxyvergil.xlvergilbaubles.items.HeiyuanBaihua;
import com.xlxyvergil.xlvergilbaubles.items.Imer;
import com.xlxyvergil.xlvergilbaubles.items.Kalpas;
import com.xlxyvergil.xlvergilbaubles.items.Su;
import com.xlxyvergil.xlvergilbaubles.items.SummerBeach;
import com.xlxyvergil.xlvergilbaubles.items.WangshiDeHuanmeng;
import com.xlxyvergil.xlvergilbaubles.items.Yuduchen;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * S5 的近战 / 通用受击事件分派器。
 *
 * <p><b>为什么分两档（HIGH + NORMAL）</b>：{@code WORKBREAKDOWN.md} §2.0 把
 * {@code LivingHurtEvent} 的 LOW 与 LOWEST 都分给了别人（LOW = 虚数抗性，
 * {@link XlvbImaginaryHandler}；LOWEST = tcclib 的吸血/溢疗只读层）。按 §2.0 的
 * 「改写 amount 的一律上移」规则，本类拿到两档：</p>
 * <ul>
 *   <li>{@code HIGH} = <b>观察组</b>：HeiyuanBaihua / DizangYuhun / Imer / Yuduchen 的
 *       近战追加虚数伤害。这四个入口<b>都不读</b> {@code event.getAmount()}，只做
 *       「目标被近战命中」的旁路结算，放哪一档都不影响本次伤害数值。</li>
 *   <li>{@code NORMAL} = <b>改写组</b>：王的幻梦增幅、苦痛适应、Su/SummerBeach/ZhenWo 减伤、
 *       Griseo 受击冷却、天火审判的血量刷新。一次事件只在本档改一次 amount，
 *       不存在两个互不相知的处理器同时改同一份数值。</li>
 * </ul>
 */
public final class XlvbMeleeEvents {

    /**
     * 苦痛（Kalpas）的适应记忆：{@code 目标 UUID → (伤害类型键, 已叠层数, 过期 gameTime)}。
     *
     * <p>{@link Kalpas#adaptationOf} 只给「配置侧参数」，记忆与衰减按该方法的 javadoc
     * 由 S5 持有。键用 {@link DamageSource#getMsgId()}：同一伤害类型连续命中才叠层，
     * 换类型即重头算（与旧实现的「按伤害类型记」一致）。</p>
     */
    private static final Map<UUID, AdaptationMemory> KALPAS_ADAPTATION = new HashMap<>();

    private XlvbMeleeEvents() {
    }

    /** 一条适应记忆。{@code expireAt} 是按 {@code decayTicks} 算出的过期游戏刻。 */
    private record AdaptationMemory(String sourceKey, int stackCount, long expireAt) {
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
     *   <li>受击方减免（Su / SummerBeach / ZhenWo 的 {@code retainFactor} 相乘）；</li>
     *   <li>受击冷却（Griseo：冷却期内伤害归零，否则本次开始计时）；</li>
     *   <li>天火审判的血量刷新（每档按当前血量重算效果）。</li>
     * </ol>
     *
     * <p>虚数伤害走早退：它的抗性由 {@link XlvbImaginaryHandler} 在 LOW 结算一次，
     * 若在这里再乘实体减免就是双重减伤。只保留「血量刷新」这一条与数值无关的副作用。</p>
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
        if (source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG)) {
            HeavenFireJudgment.onHealthChanged(target);
            return;
        }

        LivingEntity attacker = resolveSourceEntity(source);
        if (attacker != null && attacker != target) {
            amount = WangshiDeHuanmeng.amplifyDamage(attacker, amount);
        }
        amount = applyAdaptation(target, source, amount);
        amount = applyRetention(target, source, amount);
        amount = applyHurtCooldown(target, event, amount);
        if (event.isCanceled()) {
            return;
        }
        event.setAmount(amount);
        HeavenFireJudgment.onHealthChanged(target);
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
     * 溅射会把四件近战饰品的后效整条链再触发一遍。</p>
     */
    @Nullable
    private static LivingEntity resolveMeleeAttacker(DamageSource source) {
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK)) {
            return null;
        }
        return resolveSourceEntity(source);
    }

    /** 苦痛适应：同一伤害类型连续受击逐次叠层，层数在 {@code maxCount} 封顶，{@code decayTicks} 不挨打即过期。 */
    private static float applyAdaptation(LivingEntity target, DamageSource source, float amount) {
        Kalpas.Adaptation adaptation = Kalpas.adaptationOf(target);
        if (adaptation == null) {
            KALPAS_ADAPTATION.remove(target.getUUID());
            return amount;
        }
        long gameTime = target.level().getGameTime();
        String sourceKey = source.getMsgId();
        AdaptationMemory memory = KALPAS_ADAPTATION.get(target.getUUID());
        int stackCount;
        if (memory == null
                || memory.expireAt() < gameTime
                || !memory.sourceKey().equals(sourceKey)) {
            stackCount = 1;
        } else {
            stackCount = Math.min(Math.max(1, adaptation.maxCount()), memory.stackCount() + 1);
        }
        long expireAt = gameTime + Math.max(1, adaptation.decayTicks());
        KALPAS_ADAPTATION.put(target.getUUID(), new AdaptationMemory(sourceKey, stackCount, expireAt));
        return amount * Kalpas.adaptDamageFactor(stackCount, adaptation.adaptFactor());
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

    /**
     * Griseo 的受击冷却：{@code hurtCooldownTicks} 返回非 null 时，先看目标是否仍在冷却，
     * 在冷却则本次伤害归零并取消事件，否则本次开始计时。
     */
    private static float applyHurtCooldown(LivingEntity target, LivingHurtEvent event, float amount) {
        Integer cooldownTicks = Griseo.hurtCooldownTicks(target);
        if (cooldownTicks == null || cooldownTicks <= 0) {
            return amount;
        }
        if (HurtCooldownTracker.isInCooldown(target)) {
            event.setCanceled(true);
            return 0.0F;
        }
        HurtCooldownTracker.start(target, cooldownTicks);
        return amount;
    }

    /** 服务端节拍调用：清掉过期的适应记忆，避免长期在线玩家把 map 撑大。 */
    static void pruneAdaptation(long gameTime) {
        KALPAS_ADAPTATION.entrySet().removeIf(entry -> entry.getValue().expireAt() < gameTime);
    }
}
