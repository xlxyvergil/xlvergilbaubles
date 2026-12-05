package com.xlxyvergil.xlvergilbaubles.mixin;

import net.minecraft.world.effect.MobEffect;
import com.xlxyvergil.tcclib.registry.LibMobEffects;

import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 「气息遮蔽」的可见度与盔甲暴露面（旧工程 {@code tcc/mixin/QiXiZheBiMixin.java} 的迁移）。
 *
 * <p><b>为什么必须用 mixin 而不是事件</b>：原版 {@code LivingEntity#updateInvisibilityStatus()}
 * 每 tick 按「最近是否有生物看见自己」自行改写 {@code invisible} 标记，效果本身只是一条标记
 * （{@code QiXiZheBiEffect} 没有任何 tick 逻辑），没有任何 Forge 事件可以在这两处插嘴。
 * 同理 {@code getArmorCoverPercentage()} 决定「护甲是否仍然暴露玩家」，是音波侦测与
 * 监守者一类机制的输入，不归零则隐身只对眼睛生效、对声音无效。</p>
 *
 * <p><b>目标方法签名证据</b>（本工程构建后 refmap 应与之一致）：
 * <ul>
 *   <li>{@code updateInvisibilityStatus} → {@code m_8034_()V}</li>
 *   <li>{@code getArmorCoverPercentage} → {@code m_21207_()F}</li>
 * </ul>
 * 两条取自旧工程 {@code build/tmp/compileJava/tcc.refmap.json}（同为 1.20.1 / Forge 47）。</p>
 *
 * <p><b>不重复注册效果</b>：效果本体在 tcclib（{@code LibMobEffects.QI_XI_ZHE_BI}），
 * 本类只读它，不持任何数值。</p>
 */
@Mixin(LivingEntity.class)
public abstract class QiXiZheBiMixin {

    /**
     * 原版每 tick 会重新判定可见度：只要附近有生物「看得见」自己就强制显形。
     * 效果在身时在 TAIL 把它按回隐身 —— 位置与旧实现一致（TAIL，覆盖原版本 tick 的判定结果）。
     */
    @Inject(method = "updateInvisibilityStatus", at = @At("TAIL"))
    private void xlvb$forceInvisible(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.hasEffect(LibMobEffects.QI_XI_ZHE_BI)) {
            self.setInvisible(true);
        }
    }

    /**
     * 盔甲覆盖面积归零：原版用它算「盔甲声/反光暴露」，幽灵类生物（如幻翼）就靠这条隐身。
     * 返回 0 后，穿甲的气息遮蔽玩家在音波与生物听觉里等同于裸身且无声。
     */
    @Inject(method = "getArmorCoverPercentage", at = @At("HEAD"), cancellable = true)
    private void xlvb$noArmorExposure(CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.hasEffect(LibMobEffects.QI_XI_ZHE_BI)) {
            cir.setReturnValue(0.0F);
        }
    }
}
