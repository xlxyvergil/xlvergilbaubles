package com.xlxyvergil.xlvergilbaubles.event;

import javax.annotation.Nullable;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.items.DizangYuhun;
import com.xlxyvergil.xlvergilbaubles.items.Imer;
import com.xlxyvergil.xlvergilbaubles.items.Yuduchen;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** XLVB-specific barrier cancellation and melee bonus; amount handling lives in TCCLib. */
public final class XlvbMeleeEvents {
    private XlvbMeleeEvents() { }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttackBarrier(LivingAttackEvent event) {
        LivingEntity target = event.getEntity();
        if (!target.level().isClientSide && ZhenWo.isBarrierActiveWearer(target)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurtImaginaryBonus(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || target.isDeadOrDying()) return;
        DamageSource source = event.getSource();
        if (source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG)) return;
        LivingEntity attacker = resolveMeleeAttacker(source);
        if (attacker == null || attacker == target) return;
        DizangYuhun.onMeleeHurt(attacker, target);
        Imer.onMeleeHurt(attacker, target);
        Yuduchen.onMeleeHurt(attacker, target);
    }

    @Nullable
    private static LivingEntity resolveMeleeAttacker(DamageSource source) {
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK)) return null;
        if (source.getEntity() instanceof LivingEntity living) return living;
        if (source.getDirectEntity() instanceof LivingEntity living) return living;
        return null;
    }
}
