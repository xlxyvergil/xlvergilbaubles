package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.effect.HeavenFireApocalypseBuffEffect;
import com.xlxyvergil.xlvergilbaubles.effect.ImaginaryCollapseEffect;
import com.xlxyvergil.xlvergilbaubles.effect.ImaginaryInfectionEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 本 mod 的效果注册表：虚数两个效果与天火强化。
 *
 * <p>通用标记效果 {@code qi_xi_zhe_bi} 仍在 {@code xlvlib}
 * （{@code com.xlxyvergil.xlvlib.registry.LibMobEffects}）；其余内容专用效果均由所属内容模组注册，
 * 这里不重复注册。</p>
 */
public final class XlMobEffects {

    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, Xlvergilbaubles.MODID);

    /** 虚数侵染：每级 -5 虚数抗性，最高层数由 {@code imaginary_infection_by_tier} 决定。 */
    public static final RegistryObject<MobEffect> IMAGINARY_INFECTION = MOB_EFFECTS.register(
            "imaginary_infection",
            ImaginaryInfectionEffect::new);

    /** 虚数崩解：每秒按目标最大生命 × percentPerLevel 造成虚数伤害，需目标已处于虚数侵染。 */
    public static final RegistryObject<MobEffect> IMAGINARY_COLLAPSE = MOB_EFFECTS.register(
            "imaginary_collapse",
            ImaginaryCollapseEffect::new);

    /** 天火强化：每级使枪械伤害提高 50%，属性修饰符在 common setup 后绑定。 */
    public static final RegistryObject<MobEffect> HEAVEN_FIRE_APOCALYPSE_BUFF = MOB_EFFECTS.register(
            "heaven_fire_apocalypse_buff",
            HeavenFireApocalypseBuffEffect::new);

    private XlMobEffects() {
    }

    /** 挂 mod 总线（DeferredRegister 必须挂 mod 事件总线，不能挂 forge 总线）。 */
    public static void register(IEventBus modBus) {
        MOB_EFFECTS.register(modBus);
        // 属性修饰符不能在效果构造器里挂：效果和属性是两条独立注册事件，先后不定。
        // 统一挪到注册全部完成之后，见 ImaginaryInfectionEffect#initModifiers。
        modBus.addListener(XlMobEffects::onCommonSetup);
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            if (IMAGINARY_INFECTION.get() instanceof ImaginaryInfectionEffect effect) {
                effect.initModifiers();
            }
            if (HEAVEN_FIRE_APOCALYPSE_BUFF.get() instanceof HeavenFireApocalypseBuffEffect effect) {
                effect.initModifiers();
            }
        });
    }
}
