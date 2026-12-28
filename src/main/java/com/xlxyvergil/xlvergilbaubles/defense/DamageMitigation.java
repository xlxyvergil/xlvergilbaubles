package com.xlxyvergil.xlvergilbaubles.defense;

import javax.annotation.Nullable;
import com.xlxyvergil.xlvlib.combat.CombatRegistry;
import com.xlxyvergil.xlvlib.combat.CombatRule;
import com.xlxyvergil.xlvergilbaubles.capability.XlAdaptationCapability;
import com.xlxyvergil.xlvergilbaubles.items.Griseo;
import com.xlxyvergil.xlvergilbaubles.items.HeiyuanBaihua;
import com.xlxyvergil.xlvergilbaubles.items.Kalpas;
import com.xlxyvergil.xlvergilbaubles.items.Su;
import com.xlxyvergil.xlvergilbaubles.items.SummerBeach;
import com.xlxyvergil.xlvergilbaubles.items.WangshiDeHuanmeng;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** XLVB's rule in the shared combat pipeline. */
public final class DamageMitigation implements CombatRule {
    public static void register() { CombatRegistry.register("xlvergilbaubles:combat", new DamageMitigation()); }

    @Override
    public float amplify(LivingEntity target, @Nullable DamageSource source, float amount) {
        if (source == null) return amount;
        LivingEntity attacker = null;
        if (source.getEntity() instanceof LivingEntity living) attacker = living;
        else if (source.getDirectEntity() instanceof LivingEntity living) attacker = living;
        return attacker != null && attacker != target ? WangshiDeHuanmeng.amplifyDamage(attacker, amount) : amount;
    }

    @Override
    public float mitigate(LivingEntity target, @Nullable DamageSource source, float amount) {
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

    @Override
    public int cooldownTicks(LivingEntity target) {
        Integer ticks = Griseo.hurtCooldownTicks(target);
        return ticks == null ? 0 : ticks;
    }

    @Override
    public void afterDamage(LivingEntity target, DamageSource source) {
        HeiyuanBaihua.afterDamage(target, source);
    }
}
