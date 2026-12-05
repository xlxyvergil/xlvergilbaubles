package com.xlxyvergil.xlvergilbaubles.registry;

import net.minecraft.core.Holder;
import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.effect.ImaginaryCollapseEffect;
import com.xlxyvergil.xlvergilbaubles.effect.ImaginaryInfectionEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 本 mod 的效果注册表。
 *
 * <p><b>只注册虚数两个效果。</b>其余 18 个旧 {@code tcc} 效果已在 {@code tcclib}
 * （{@code com.xlxyvergil.tcclib.registry.LibMobEffects}）注册，这里再注册一遍会直接抛
 * "duplicate registry entry"。本类只补 tcclib 没有的虚数体系：{@code imaginary_infection}
 * 与 {@code imaginary_collapse}。</p>
 */
public final class XlMobEffects {

    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, Xlvergilbaubles.MODID);

    /** 虚数侵染：每级 -5 虚数抗性，最高层数由 {@code imaginary_infection_by_tier} 决定。 */
    public static final DeferredHolder<MobEffect, MobEffect> IMAGINARY_INFECTION = MOB_EFFECTS.register(
            "imaginary_infection",
            ImaginaryInfectionEffect::new);

    /** 虚数崩解：每秒按目标最大生命 × percentPerLevel 造成虚数伤害，需目标已处于虚数侵染。 */
    public static final DeferredHolder<MobEffect, MobEffect> IMAGINARY_COLLAPSE = MOB_EFFECTS.register(
            "imaginary_collapse",
            ImaginaryCollapseEffect::new);

    private XlMobEffects() {
    }

    /** 挂 mod 总线（DeferredRegister 必须挂 mod 事件总线，不能挂 forge 总线）。 */
    public static void register(IEventBus modBus) {
        MOB_EFFECTS.register(modBus);
    }
}
