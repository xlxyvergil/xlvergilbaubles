package com.xlxyvergil.xlvergilbaubles.event;

import net.minecraft.server.level.ServerLevel;

import net.neoforged.neoforge.common.NeoForge;
import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.registry.LibMobEffects;
import com.xlxyvergil.xlvergilbaubles.mixin.MobEffectInstanceDurationAccessor;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * 「气息遮蔽」的服务端逻辑（旧工程 {@code tcc/event/QiXiZheBiHandler.java} 的迁移）。
 *
 * <p>三档渡鸦（{@code xiora} / {@code raven} / {@code island_boom_raven}，见
 * {@code items/Xiora.java}）的核心卖点不是「隐身图标」，而是<b>脱战</b>：
 * 施加的同一刻把 64 格内所有以佩戴者为目标的生物解绑，之后靠
 * {@link com.xlxyvergil.xlvergilbaubles.mixin.QiXiZheBiTargetingMixin} +
 * {@link com.xlxyvergil.xlvergilbaubles.mixin.QiXiZheBiMixin} 拦住重新锁定；
 * 一旦佩戴者出手（任何生物以它为伤害来源受伤），剩余时长压到 5 秒收尾。</p>
 *
 * <p><b>效果本体不在这里</b>：{@code LibMobEffects.QI_XI_ZHE_BI}（tcclib）是纯标记效果，
 * 本类只监听它的施加与佩戴者的伤害，不注册、不改时长上限、不动配置。</p>
 *
 * <p><b>优先级</b>：两个监听都用 NORMAL —— 不与他人的同事件判定抢先后，
 * 脱战与压时长都是「独立可重入」的增量逻辑（同一 tick 被别的监听先改目标也不影响结果）。</p>
 */
public final class QiXiZheBiHandler {

    /** 脱战半径（格）：与旧实现逐字一致，距离内所有正在锁佩戴者的生物一起解绑。 */
    private static final double AGGRO_CLEAR_RADIUS = 64.0D;

    /**
     * 出手后剩余的宽限时长（tick）：留出击杀结算窗口。TACZ 的击杀事件与伤害同 tick 发出，
     * 但多段命中时致死的第二段可能落在破隐之后 —— 旧实现因此不用 {@code removeEffect}（该效果
     * 受效果保护拦截），而是把时长压到 100 tick，让效果自然过期。
     */
    private static final int BREAK_GRACE_TICKS = 100;

    private QiXiZheBiHandler() {
    }

    private static Holder<MobEffect> own() {
        return LibMobEffects.QI_XI_ZHE_BI;
    }

    /**
     * 效果刚被施加：立刻隐身 + 清视野内所有仇恨。
     *
     * <p>顺序不能反：先 {@code setInvisible} 再清仇恨 —— 清仇恨时若原版视线判定已经跑过，
     * 部分 Goal 会在同一 tick 内按「看得见」把目标重新锁回来，先隐身可以少一轮抖动。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEffectAdded(MobEffectEvent.Added event) {
        MobEffectInstance instance = event.getEffectInstance();
        if (instance == null || !own().equals(instance.getEffect())) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        entity.setInvisible(true);
        clearAggro(entity);
    }

    /**
     * 只清一次：之后靠隐身 + 索敌拦截（mixin）拦住重新锁定，不再逐 tick 扫描。
     *
     * <p>四条路径都要断：近战/远程用的 {@code getTarget}、复仇用的 {@code lastHurtByMob}、
     * {@code Goal} 自身的运行态（{@code WrappedGoal#stop}，不停会让正在执行的攻击动作继续）、
     * 以及新 AI（监守者、猪灵一类）的 {@code ATTACK_TARGET} 记忆。</p>
     */
    private static void clearAggro(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        level.getEntitiesOfClass(Mob.class, entity.getBoundingBox().inflate(AGGRO_CLEAR_RADIUS))
                .forEach(mob -> {
                    if (mob.getTarget() != entity && mob.getLastHurtByMob() != entity) {
                        return;
                    }
                    mob.setTarget(null);
                    mob.setLastHurtMob(null);
                    mob.setLastHurtByMob(null);
                    mob.targetSelector.getAvailableGoals().forEach(WrappedGoal::stop);
                    mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
                });
    }

    /**
     * 佩戴者出手：把剩余时长压到 {@link #BREAK_GRACE_TICKS}。
     *
     * <p>为什么用「压时长」而不是移除：效果在 tcclib 的保护命名空间里（见
     * {@code LivingEntityEffectProtectionMixin} / {@code GuardedEffectMap}），
     * {@code removeEffect} 会被拦下；直接改 {@code duration} 字段不经过任何守卫，语义也正好是
     * 「破隐倒计时」。只对「已经比宽限期长」的实例动手，避免把更短的剩余时间反向拉长。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity attacker = hurtSourceAttacker(event);
        if (attacker == null || attacker.level().isClientSide) {
            return;
        }
        MobEffectInstance instance = attacker.getEffect(own());
        if (instance != null && instance.getDuration() > BREAK_GRACE_TICKS) {
            // duration 在 1.20.1 官方映射下是 private：通过 mixin 的 @Accessor 写，
            // 不用 addEffect（update 只接受更长的时长，会被静默忽略）。
            ((MobEffectInstanceDurationAccessor) (Object) instance).xlvb$setDuration(BREAK_GRACE_TICKS);
        }
    }

    /** 伤害来源实体必须是生物（投射物的直接来源是箭矢实体，不算佩戴者「出手」）。 */
    @Nullable
    private static LivingEntity hurtSourceAttacker(LivingIncomingDamageEvent event) {
        return event.getSource().getEntity() instanceof LivingEntity living ? living : null;
    }
}
