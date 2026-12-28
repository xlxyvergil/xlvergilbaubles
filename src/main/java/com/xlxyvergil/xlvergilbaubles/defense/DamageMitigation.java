package com.xlxyvergil.xlvergilbaubles.defense;

import javax.annotation.Nullable;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.util.Mth;
import com.xlxyvergil.xlvergilbaubles.capability.XlAdaptationCapability;
import com.xlxyvergil.xlvergilbaubles.items.Griseo;
import com.xlxyvergil.xlvergilbaubles.items.Kalpas;
import com.xlxyvergil.xlvergilbaubles.items.Su;
import com.xlxyvergil.xlvergilbaubles.items.SummerBeach;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Shared mitigation stages; ordinary damage keeps its loader-specific event ordering. */
public final class DamageMitigation {
    private DamageMitigation() { }

    public static float factors(LivingEntity target, @Nullable DamageSource source, float amount) {
        if (!(amount > 0.0F) || !Float.isFinite(amount)) return amount;
        if (ZhenWo.isBarrierActiveWearer(target)) return 0.0F;
        if (source == null || (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !source.is(DamageTypeTags.BYPASSES_EFFECTS))) {
            Kalpas.Adaptation adaptation = Kalpas.adaptationOf(target);
            if (adaptation != null) {
                String category = source == null ? "direct:" : "type:" + source.typeHolder()
                        .unwrapKey().map(key -> key.location().toString()).orElse(source.getMsgId());
                int stacks = XlAdaptationCapability.recordHit(target, adaptation.id(), category,
                        adaptation.adaptFactor(), adaptation.decayTicks(), adaptation.maxCount());
                amount *= Kalpas.adaptDamageFactor(stacks, adaptation.adaptFactor());
            }
        }
        Float factor = Su.retainFactor(target, source, amount);
        if (factor != null) amount *= factor;
        factor = SummerBeach.retainFactor(target, source, amount);
        if (factor != null) amount *= factor;
        factor = ZhenWo.retainFactor(target, source, amount);
        if (factor != null) amount *= factor;
        return amount;
    }

    public static float cooldown(LivingEntity target, float amount) {
        if (!(amount > 0.0F) || !Float.isFinite(amount)) return amount;
        Integer ticks = Griseo.hurtCooldownTicks(target);
        if (ticks == null || ticks <= 0) return amount;
        return GriseoCooldowns.SERVER.active(target.getUUID(), target.level().getGameTime()) ? 0.0F : amount;
    }

    // 事件只判定已有窗口。吸收、取消或舍入后没有实际扣血的命中不消耗首击。
    private static void startCooldown(LivingEntity target) {
        Integer ticks = Griseo.hurtCooldownTicks(target);
        if (ticks != null && ticks > 0) {
            GriseoCooldowns.SERVER.start(target.getUUID(), target.level().getGameTime(), ticks);
        }
    }

    public static void markedWrite(LivingEntity entity, float value, Operation<Void> original) {
        float expected = Mth.clamp(value, 0.0F, entity.getMaxHealth());
        HealthWriteScope.run(entity, expected, () -> original.call(entity, value));
    }

    public static void normalWrite(LivingEntity entity, float value, Operation<Void> original) {
        float before = entity.getHealth();
        markedWrite(entity, value, original);
        if (!entity.level().isClientSide() && before <= entity.getMaxHealth() && entity.getHealth() < before) {
            startCooldown(entity);
        }
    }

    public static float direct(LivingEntity target, float amount) {
        return cooldown(target, factors(target, null, amount));
    }

    static float resultingHealth(float current, float requested, float reduced) {
        // 没有减免时原样返回，避免大数相减丢失小额生命值，或改变其他模组的写入。
        if (!Float.isFinite(reduced) || reduced >= current - requested) return requested;
        return Math.max(0.0F, current - Math.max(0.0F, reduced));
    }

    public static float directHealth(LivingEntity target, float current, float requested) {
        float result = resultingHealth(current, requested, direct(target, current - requested));
        if (result < current) startCooldown(target);
        return result;
    }
}
