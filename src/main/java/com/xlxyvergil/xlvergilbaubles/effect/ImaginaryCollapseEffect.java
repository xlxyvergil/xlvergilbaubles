package com.xlxyvergil.xlvergilbaubles.effect;

import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.registry.XlMobEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 虚数崩解：每秒造成 目标最大血量 × percentPerLevel 的虚数伤害；
 * 侵染等级仅用于判定是否触发崩解，不参与伤害放大。抗性结算统一由虚数伤害通用入口
 * （{@code XlvbImaginaryHandler} 的 {@code LivingHurtEvent} LOW 档）处理。
 *
 * <p><b>本类不得订阅事件</b>（理由同 {@link ImaginaryInfectionEffect}）。</p>
 */
public class ImaginaryCollapseEffect extends MobEffect {

    public ImaginaryCollapseEffect() {
        super(MobEffectCategory.NEUTRAL, 0x4B0082);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide) return;

        int infectionLevel = 0;
        MobEffectInstance infection = entity.getEffect(XlMobEffects.IMAGINARY_INFECTION.get());
        if (infection != null) {
            infectionLevel = infection.getAmplifier() + 1;
        }
        if (infectionLevel <= 0) return;

        double percentPerLevel = XlvbConfig.COLLAPSE_PERCENT_PER_LEVEL.get();

        float finalDamage = (float) ((float) Math.round(entity.getMaxHealth() * percentPerLevel * 10000.0) / 10000.0);

        if (finalDamage > 0) {
            // 沿用原版受伤追踪读取实际最近攻击者：每跳以该来源造成伤害时，
            // applyImaginaryDamage 会刷新目标的 lastHurtByMob，使后续跳伤持续保有来源。
            LivingEntity attacker = entity.getLastHurtByMob();
            if (attacker == null) {
                attacker = entity.getKillCredit();
            }
            XlvbImaginaryHandler.applyCollapseDamage(
                    entity,
                    XlDamageSources.imaginaryDamage(entity.level(), attacker),
                    finalDamage);
        }
    }


    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }
}
