package com.xlxyvergil.xlvergilbaubles.event;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.defense.DamageMitigation;
import com.xlxyvergil.xlvergilbaubles.items.DizangYuhun;
import com.xlxyvergil.xlvergilbaubles.items.HeiyuanBaihua;
import com.xlxyvergil.xlvergilbaubles.items.Imer;
import com.xlxyvergil.xlvergilbaubles.items.WangshiDeHuanmeng;
import com.xlxyvergil.xlvergilbaubles.items.Yuduchen;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * S5 的近战 / 通用受击事件分派器。
 *
 * <p><b>为什么分两档（HIGH + NORMAL）</b>：{@code WORKBREAKDOWN.md} §2.0 把
 * {@code LivingIncomingDamageEvent} 的 LOW 与 LOWEST 都分给了别人（LOW = 虚数抗性，
 * {@link XlvbImaginaryHandler}；LOWEST = tcclib 的吸血/溢疗只读层）。按 §2.0 的
 * 「改写 amount 的一律上移」规则，本类拿到两档：</p>
 * <ul>
 *   <li>{@code HIGH} = <b>观察组</b>：HeiyuanBaihua / DizangYuhun / Imer / Yuduchen 的
 *       近战追加虚数伤害。这四个入口<b>都不读</b> {@code event.getAmount()}，只做
 *       「目标被近战命中」的旁路结算，放哪一档都不影响本次伤害数值。</li>
 *   <li>{@code NORMAL} = <b>改写组</b>：王的幻梦增幅、苦痛适应、Su/SummerBeach/ZhenWo 减伤、
 *       Griseo 受击冷却。一次事件只在本档改一次 amount，
 *       不存在两个互不相知的处理器同时改同一份数值。</li>
 * </ul>
 */
public final class XlvbMeleeEvents {

    private XlvbMeleeEvents() {
    }

    // ------------------------------------------------------------------ HIGHEST：真我结界整次取消

    /**
     * 服务端在 {@code LivingIncomingDamageEvent} 取消结界持有者的本次伤害。
     * 这里只查激活集合，不检查安装槽，也不负责计时。直接改血和独立命中后效不经过此判定。
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttackBarrier(LivingIncomingDamageEvent event) {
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
    public static void onLivingHurtImaginaryBonus(LivingIncomingDamageEvent event) {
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
     *   <li>受击冷却（Griseo：冷却期内把最终伤害置 0，否则实际扣血后开始计时）。</li>
     * </ol>
     *
     * <p>虚数伤害单独走一条，但<b>不是早退</b>：它的元素抗性由 {@link XlvbImaginaryHandler}
     * 在 LOW 结算一次（本类在它之前，故这里不碰抗性），而「王的幻梦增伤 / 适应 / 实体减免 /
     * 受击冷却」四段照样要走 —— 旧 {@code DamageResistanceHandler} 对伤害来源没有任何过滤，
     * 虚数伤害同样吃这几段，漏掉就等于给虚数伤害开了免减伤的后门。</p>
     *
     * <p><b>本方法不再取消事件</b>：冷却期内是「把最终伤害置 0」，不是 {@code setCanceled}。
     * 仅在实际扣血后开始计时。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingHurtAmount(LivingIncomingDamageEvent event) {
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
            // 旧实现里虚数伤害同样吃适应/比例减伤/受击冷却（DamageResistanceHandler 无来源过滤），
            // 这里补回这三段；抗性已在 XlvbImaginaryHandler(LOW) 结算，不重复。
            amount = DamageMitigation.factors(target, source, amount);
            event.setAmount(DamageMitigation.cooldown(target, amount));
            return;
        }

        LivingEntity attacker = resolveSourceEntity(source);
        if (attacker != null && attacker != target) {
            amount = WangshiDeHuanmeng.amplifyDamage(attacker, amount);
        }
        amount = DamageMitigation.factors(target, source, amount);
        event.setAmount(DamageMitigation.cooldown(target, amount));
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
}
