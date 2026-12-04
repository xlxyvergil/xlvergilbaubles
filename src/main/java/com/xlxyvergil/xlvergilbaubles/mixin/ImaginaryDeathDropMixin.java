package com.xlxyvergil.xlvergilbaubles.mixin;

import com.xlxyvergil.xlvergilbaubles.util.ZhenWoGuard;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 真我结界每秒清怪会产出海量经验球，堆在区块里拖垮服务端 TPS。因此凡是死在激活结界范围内的
 * 实体，不生成经验球。
 *
 * <p><b>为什么用「死亡瞬间打标记 + 掉落时读标记」两步，而不是直接在 {@code dropExperience} 里判距离：</b>
 * {@code dropExperience} 的调用时机在实体已经离开世界之后（{@code die} → {@code remove} → 掉落），
 * 此时查结界范围会漏掉"死在圈里但尸体被推开"的情况；而且标记只在本次死亡有效，
 * 复用同一个标签也不会污染活着的实体。</p>
 *
 * <p><b>只拦经验球</b>：物品与材料掉落走 {@code dropAllDeathLoot}，这里不碰 —— 结界清怪仍要给玩家战利品，
 * 否则玩家会把它当"刷怪反而没收益"的负效果。</p>
 */
@Mixin(LivingEntity.class)
public abstract class ImaginaryDeathDropMixin {

    /** 死亡瞬间打的标记：该实体死于激活结界范围内。 */
    private static final String SUPPRESS_ORB_TAG = "xlvb_suppress_orb_drop";

    @Inject(method = "die", at = @At("HEAD"))
    private void xlvb$markBarrierDeath(DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide) {
            return;
        }
        if (ZhenWoGuard.isInsideActiveBarrier(self)) {
            self.getPersistentData().putBoolean(SUPPRESS_ORB_TAG, true);
        }
    }

    @Inject(method = "dropExperience", at = @At("HEAD"), cancellable = true)
    private void xlvb$suppressOrbDrop(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.getPersistentData().getBoolean(SUPPRESS_ORB_TAG)) {
            ci.cancel();
        }
    }
}
