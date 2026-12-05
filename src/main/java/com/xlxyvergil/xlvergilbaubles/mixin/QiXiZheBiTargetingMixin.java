package com.xlxyvergil.xlvergilbaubles.mixin;

import net.minecraft.world.effect.MobEffect;
import com.xlxyvergil.tcclib.registry.LibMobEffects;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 「气息遮蔽」的主动索敌拦截（旧工程 {@code tcc/mixin/QiXiZheBiTargetingMixin.java} 的迁移）。
 *
 * <p>原版所有「怪物挑目标」的判定最终都汇到 {@code TargetingConditions#test(LivingEntity, LivingEntity)}：
 * 近战/远程攻击目标、{@code NearestAttackableTargetGoal}、灾厄村民的复仇目标都在这里收敛。
 * 隐身标记只能让「看得见」的判定失败，而听觉、僵尸的嗅觉、监守者的振动感知走的是另一条
 * 「是否可被感知」的分支，因此这里直接在源头上把结果改写成 {@code false}。</p>
 *
 * <p><b>为什么不能只靠事件</b>：Forge 没有「怪物选目标」的可取消事件（{@code LivingChangeTargetEvent}
 * 只在已经锁上之后才发），拦不住 {@code Goal#canUse} 阶段的判定。</p>
 *
 * <p><b>目标方法签名证据</b>：{@code test(LivingEntity, LivingEntity)Z} →
 * {@code m_26885_(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)Z}
 * （旧工程 {@code tcc.refmap.json}）。带完整描述符注入，避免命中同名的三参重载。</p>
 */
@Mixin(TargetingConditions.class)
public abstract class QiXiZheBiTargetingMixin {

    @Inject(method = "test(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)Z",
            at = @At("RETURN"), cancellable = true)
    private void xlvb$untargetable(LivingEntity observer, LivingEntity target,
                                   CallbackInfoReturnable<Boolean> cir) {
        // 先看原版结论：本来就是 false 的直接放行，不为「已经选中不了」的目标多做一次效果查询
        if (!Boolean.TRUE.equals(cir.getReturnValue())) {
            return;
        }
        if (!target.hasEffect(LibMobEffects.QI_XI_ZHE_BI)) {
            return;
        }
        cir.setReturnValue(false);
    }
}
