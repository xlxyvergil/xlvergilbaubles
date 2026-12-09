package com.xlxyvergil.xlvergilbaubles.mixin;

import com.xlxyvergil.tcclib.util.LibEffectGuard;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 效果保护的「按名移除」那一层（旧工程 {@code tcc/mixin/LivingEntityEffectProtectionMixin.java} 的迁移）。
 *
 * <p><b>为什么本工程仍然缺这一层</b>：tcclib 的 {@code GuardedEffectMap} +
 * {@code LivingEntityActiveEffectsGuardMixin} 只兜住「取到 effects 表再删」这一条路径；
 * 所有直接调 {@code LivingEntity#removeEffect(MobEffect)} 的第三方代码（净化、驱散、其它模组
 * 的 debuff 清理）走的是 {@code activeEffects.remove(effect)} 的<b>私直接路径</b>，不经过 getter
 * 视图，仍能移除受保护效果。这一层是 tcclib 文档里明确写着「由内容模组自己补」的 API 级保护。</p>
 *
 * <p><b>与 tcclib 判定口径一致</b>：只调 {@link LibEffectGuard#isProtectedEffect}（命名空间集合），
 * 不另写一份 {@code namespace.equals("...")}；死亡豁免的条件与 {@code GuardedEffectMap#protect}
 * 相同（{@code owner.isDeadOrDying()} 时放行），避免留下遗体清不掉的死锁。</p>
 *
 * <p><b>priority = 1</b>：与旧实现一致 —— 让本处理器排在所有默认优先级（1000）的 HEAD 注入
 * 之前生效，其它模组的 HEAD 取消在这里之后仍可覆盖我们（取消语义本来就该由更晚的一方决定）。</p>
 *
 * <p><b>目标方法签名证据</b>：1.21.1 的 {@code LivingEntity#removeEffect} 形参已经从
 * {@code MobEffect} 改成 {@code Holder<MobEffect>}（{@code LivingEntity.java:1013
 * public boolean removeEffect(Holder<MobEffect>)}），描述符是
 * {@code (Lnet/minecraft/core/Holder;)Z}。旧工程的 refmap 里那条
 * {@code (Lnet/minecraft/world/effect/MobEffect;)Z} 在 1.21.1 已经不成立，
 * 写错会让 {@code @Inject} 找不到目标方法，{@code required=true} 直接抛
 * {@code MixinApplyError} 崩在 {@code LivingEntity} 首次加载。</p>
 */
@Mixin(value = LivingEntity.class, priority = 1)
public abstract class LivingEntityEffectProtectionMixin {

    @Inject(method = "removeEffect(Lnet/minecraft/core/Holder;)Z",
            at = @At("HEAD"), cancellable = true)
    private void xlvb$guardRemoveEffect(Holder<MobEffect> effect, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        // 死亡时放行：遗体/复活流程必须能把效果清干净（与 GuardedEffectMap#protect 同一条件）
        if (self.isDeadOrDying()) {
            return;
        }
        if (effect == null || !LibEffectGuard.isProtectedEffect(effect.value())) {
            return;
        }
        // 假装「没删掉」：调用方拿到的返回值与原版一致（false = 该效果本来就不在/没被移除）
        cir.setReturnValue(false);
        cir.cancel();
    }
}
