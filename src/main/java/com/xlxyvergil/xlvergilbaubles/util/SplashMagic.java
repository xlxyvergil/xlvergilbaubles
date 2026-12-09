package com.xlxyvergil.xlvergilbaubles.util;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * S5 的溅射派发器（旧工程里分散在各 {@code *Key} / {@code *SplashHandler} 里的范围结算）。
 *
 * <p>{@code WangshiDeSheying} 与 {@code SevenThunders} 的 javadoc 都把「拿到数值之后怎么派发」
 * 划给 S5，并约定入口形状为 {@code apply(attacker, hurtEntity, radius, amount)}；
 * 这里就是这个入口的唯一实现。</p>
 *
 * <p><b>为什么在 {@code util} 而不在 {@code event}</b>：本类不订阅任何事件、不含任何
 * {@code @SubscribeEvent}，只是被 {@code XlvbGunEvents} 调用的纯工具；放在 {@code event} 包
 * 会让人误以为它是一个监听器。</p>
 *
 * <p><b>口径</b>：以受击者为中心、半径 {@code radius} 的球形范围（先取 AABB 再过一次距离，
 * 避免方块状范围比表现大）；排除攻击者本人与直接受击者；只结算存活、非观察者生物。
 * 伤害源用 {@link XlDamageSources#magicDamage}——归属攻击者、走原版 {@code magic} 类型，
 * 因此不会进入虚数抗性结算（{@code XlvbImaginaryHandler} 只处理虚数标签），
 * 也不会被 {@code XlvbMeleeEvents} 的近战白名单重新识别为近战攻击（那会造成后效链自激）。</p>
 */
public final class SplashMagic {

    private SplashMagic() {
    }

    /**
     * 对 {@code hurtEntity} 周围半径 {@code radius} 内的其他生物派发 {@code amount} 点魔法伤害。
     *
     * @param attacker   攻击者（非空才结算）
     * @param hurtEntity 直接受击者，范围以它为中心
     * @param radius     半径（格），非正数直接跳过
     * @param amount     每目标伤害，非正数直接跳过
     * @return 实际被波及的目标数量
     */
    public static int apply(@Nullable LivingEntity attacker, @Nullable Entity hurtEntity,
                            double radius, double amount) {
        if (attacker == null || hurtEntity == null) {
            return 0;
        }
        if (amount <= 0.0D || radius <= 0.0D) {
            return 0;
        }
        if (!(attacker.level() instanceof ServerLevel level) || attacker.level().isClientSide) {
            return 0;
        }
        AABB area = hurtEntity.getBoundingBox().inflate(radius);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != attacker && entity != hurtEntity
                        && entity instanceof Mob && entity.isAlive() && !entity.isSpectator());
        if (candidates.isEmpty()) {
            return 0;
        }
        DamageSource source = XlDamageSources.magicDamage(level, attacker);
        double radiusSqr = radius * radius;
        int hitCount = 0;
        for (LivingEntity candidate : candidates) {
            if (candidate.distanceToSqr(hurtEntity) > radiusSqr) {
                continue;
            }
            // 旧 TccAttributeEvents.applyMagicDamage 在 hurt 前把无敌帧清零，保证第二笔结算必定落地。
            candidate.invulnerableTime = 0;
            candidate.hurt(source, (float) amount);
            hitCount++;
        }
        return hitCount;
    }
}
