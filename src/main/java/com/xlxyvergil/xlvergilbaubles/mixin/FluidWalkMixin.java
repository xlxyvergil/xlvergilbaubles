package com.xlxyvergil.xlvergilbaubles.mixin;

import com.xlxyvergil.xlvergilbaubles.util.XlvbFluidWalk;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FluidState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 水面行走 / 岩浆面行走：覆盖实体「能否站在该流体上」的判定，并在每刻移动结算之后补一次托举。
 *
 * <p><b>为什么这一个 mixin 要住在内容模组而不是库里：</b>「谁能走哪种流体」由装配的神之键决定
 * （珂斯魔走岩浆、阿波尼亚走水面、真我两者皆可），那是本模组的内容知识；库只提供
 * {@link XlvbFluidWalk} 这套与具体改装件无关的判定与托举实现。库如果自己注入
 * {@code LivingEntity}，它就得知道"最后该问谁"，等于把内容语义搬进共用层。</p>
 *
 * <p><b>与旧实现同序</b>：{@code aiStep} 的 {@code TAIL} 位于 {@code travel} 与重力结算之后，
 * 与原版炽足兽的 {@code floatStrider} 同一时机；放 {@code HEAD} 会被当刻重力立刻抵消，
 * 表现为"站上去就往下沉"。</p>
 *
 * <p><b>{@code priority = 1500}</b>：略晚于默认 1000，保证其它模组先改判定时我们只做补充，
 * 而不是把它们的结论覆盖掉。</p>
 */
@Mixin(value = LivingEntity.class, priority = 1500)
public abstract class FluidWalkMixin {

    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void xlvb$canStandOnFluid(FluidState state, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (XlvbFluidWalk.canStandOnFluid(self, state)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void xlvb$fluidWalkTick(CallbackInfo ci) {
            XlvbFluidWalk.tickFluidWalk((LivingEntity) (Object) this);
    }
}
