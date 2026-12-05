package com.xlxyvergil.xlvergilbaubles.util;

import net.minecraft.world.effect.MobEffect;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.GunDamageSourcePart;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.items.XukongWancang;
import com.xlxyvergil.xlvergilbaubles.registry.XlMobEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * 将枪械伤害转为虚数伤害（Pre 阶段替换伤害源），并施加不限等级的虚数侵染。
 *
 * <p>本类是<b>转换原语 + 转换请求登记表</b>，不自己决定「这次命中要不要转」：
 * 「要不要转」由各饰品在静态初始化里登记 {@link #registerConversionGate(Predicate)}，
 * 由 {@code event.XlvbImaginaryHandler} 的 {@code EntityHurtByGunEvent.Pre}（HIGH）统一调用
 * {@link #isConversionRequested(EntityHurtByGunEvent.Pre)} → {@link #convertToImaginary}。
 * 没有登记者的枪械伤害原样通过（S3 的默认态：还没有任何饰品）。</p>
 */
public final class ImaginaryConversionHelper {

    /** 子弹 NBT 标记：表示该子弹已转为虚数伤害，Post 阶段据此施加侵染。 */
    public static final String INFECTION_KEY = "tcc_imaginary_infection_flag";

    /** 转伤请求登记表（S4 饰品往这里登记自己的判定）。 */
    private static final List<Predicate<EntityHurtByGunEvent.Pre>> CONVERSION_GATES = new CopyOnWriteArrayList<>();

    private ImaginaryConversionHelper() {
    }

    /** 登记一个「本发子弹要不要转虚数」的判定；由饰品在静态块里调用，判定须无副作用。 */
    public static void registerConversionGate(Predicate<EntityHurtByGunEvent.Pre> gate) {
        if (gate != null) {
            CONVERSION_GATES.add(gate);
        }
    }

    /** 是否有饰品要求把这一发转成虚数伤害。 */
    public static boolean isConversionRequested(EntityHurtByGunEvent.Pre event) {
        for (Predicate<EntityHurtByGunEvent.Pre> gate : CONVERSION_GATES) {
            if (gate.test(event)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 替换伤害源为虚数并标记子弹；在 Pre 阶段由 {@code XlvbImaginaryHandler} 调用。
     * 仅子弹伤害转换：该事件由 EntityKineticBullet 命中实体时发布，bullet 恒为子弹实体本身。
     * bullet 为 null 属于异常（如客户端同步包未能按 id 取回实体），此时不做转换。
     *
     * <p><b>与旧版的一处差异（S1 已定案）</b>：旧 {@code TccDamageSources.imaginaryDamage(level, bullet, attacker)}
     * 的三参重载把 {@code directEntity} 设成子弹；本工程的 {@link XlDamageSources} 只剩两参重载，
     * {@code directEntity == causingEntity == attacker}。语义影响：命中后在 {@code LivingIncomingDamageEvent}
     * 里 {@code getDirectEntity()} 是射手而不是子弹，因此不能再靠 {@code directEntity} 区分「枪伤 / 近战伤」。</p>
     */
    public static void convertToImaginary(EntityHurtByGunEvent.Pre event) {
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || !(attacker.level() instanceof ServerLevel)) {
            return;
        }
        if (event.getBullet() == null) {
            return;
        }
        event.setDamageSource(GunDamageSourcePart.NON_ARMOR_PIERCING,
                XlDamageSources.imaginaryDamage(attacker.level(), attacker));
        event.setDamageSource(GunDamageSourcePart.ARMOR_PIERCING,
                XlDamageSources.imaginaryDamage(attacker.level(), attacker));
        event.getBullet().getPersistentData().putBoolean(INFECTION_KEY, true);
    }

    /**
     * 为被击中目标施加不限等级虚数侵染；Post 阶段调用。
     * 仅子弹命中生效：依赖 Pre 阶段写入子弹的 {@link #INFECTION_KEY} 标记。
     */
    public static void applyInfection(EntityHurtByGunEvent.Post event, LivingEntity attacker) {
        if (attacker == null || !(attacker.level() instanceof ServerLevel)) {
            return;
        }
        if (event.getBullet() == null || !event.getBullet().getPersistentData().getBoolean(INFECTION_KEY)) {
            return;
        }
        Entity hurtEntity = event.getHurtEntity();
        if (!(hurtEntity instanceof LivingEntity target) || target.isDeadOrDying()) {
            return;
        }
        int duration = XukongWancang.isYzthWorn(attacker)
                ? XlvbConfig.XUKONG_WANCANG_YZTH_INFECTION_DURATION.get()
                : XlvbConfig.INFECTION_DURATION.get();
        MobEffectInstance instance = new MobEffectInstance(
                XlMobEffects.IMAGINARY_INFECTION,
                duration * 20,
                0,
                false, false, true
        );
        // 强制写入：原版实现直接操作 LivingEntity#activeEffects 字段，
        // 不经过可能被 mixin 覆盖为不可变 Map 的 getActiveEffectsMap()，
        // 同时绕过 MobEffectEvent.Added 被其他 mod 取消。
        target.forceAddEffect(instance, attacker);
    }

    /**
     * 为指定目标施加指定等级虚数侵染（持续 durationSeconds 秒）；用于戒律·神之键线的范围光环（每 1 秒刷新），
     * 高等级需绕过 maxLevel 限制。
     */
    public static void applyInfection(@Nullable LivingEntity target, @Nullable LivingEntity source,
                                      int level, int durationSeconds) {
        if (target == null || target.isDeadOrDying()) {
            return;
        }
        int amplifier = Math.max(0, level - 1);
        MobEffectInstance instance = new MobEffectInstance(
                XlMobEffects.IMAGINARY_INFECTION,
                durationSeconds * 20,
                amplifier,
                false, false, true
        );
        // 强制写入：理由同上。
        target.forceAddEffect(instance, source);
    }
}
