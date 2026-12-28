package com.xlxyvergil.xlvergilbaubles.attribute;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 本 mod 的属性注册与注入。
 *
 * <p>当前只有一条：虚数伤害抗性（imaginary_damage_resistance）。它是<b>纯数值点数属性</b>，
 * 自身基础默认值 0 点、范围 -100 ~ 100（范围保持不变），负值表示受到更多虚数伤害；既不是 0..1 比例，
 * 也不做百分比显示。两版都直接注册原版 {@link RangedAttribute}，不经过任何百分比属性包装：原生 tooltip
 * 与属性界面直接显示点数（例如基础 0 加上某逐火之蛾系列配置的 52 点修正显示为 52）。attribute id /
 * descriptionId 沿用旧工程，存档不丢。</p>
 */
public final class XlAttributes {
    /** RangedAttribute 的 descriptionId 就是完整 lang key（不会再拼父路径）。 */
    public static final String IMAGINARY_DAMAGE_RESISTANCE_DESC =
            "attribute.name." + Xlvergilbaubles.MODID + ".imaginary_damage_resistance";

    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, Xlvergilbaubles.MODID);

    /** 纯数值点数：自身基础默认 0 点，范围 -100 ~ 100；原生 tooltip 与属性界面直接显示点数。 */
    public static final DeferredHolder<Attribute, Attribute> IMAGINARY_DAMAGE_RESISTANCE =
            ATTRIBUTES.register("imaginary_damage_resistance", () -> new RangedAttribute(
                    IMAGINARY_DAMAGE_RESISTANCE_DESC, 0.0D, -100.0D, 100.0D).setSyncable(true));

    private XlAttributes() {
    }

    /** 挂到 mod 总线。 */
    public static void register(IEventBus modBus) {
        ATTRIBUTES.register(modBus);
    }

    /**
     * 对 {@link EntityAttributeModificationEvent#getTypes()} 里的全部实体类型注入属性。
     *
     * <p>必须全量注入，不能只注入 {@code Player}：伤害事件是通用的 LivingEntity 事件，
     * 狼 / 僵尸 / 傀儡等当攻击者时也要读这条属性，缺属性会抛
     * {@code IllegalStateException: Can't find attribute}（旧工程实测崩溃过）。</p>
     */
    public static void injectIntoEntities(EntityAttributeModificationEvent event) {
        // 1.21.1 的 add/has 第二个参数是 Holder<Attribute>：DeferredHolder 本身即 Holder，不取 .get()
        Holder<Attribute> resistance = IMAGINARY_DAMAGE_RESISTANCE;
        for (EntityType<? extends LivingEntity> type : event.getTypes()) {
            if (!event.has(type, resistance)) {
                event.add(type, resistance);
            }
        }
    }

    public static Holder<Attribute> imaginaryDamageResistance() {
        return IMAGINARY_DAMAGE_RESISTANCE;
    }
}
