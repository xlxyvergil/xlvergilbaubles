package com.xlxyvergil.xlvergilbaubles.attribute;

import com.xlxyvergil.taa.compat.attributeslib.AttributesLibCompat;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 本 mod 的属性注册与注入。
 *
 * <p>当前只有一条：虚数伤害抗性（imaginary_damage_resistance）。数值语义沿用旧工程
 * {@code TccAttributes}：默认 20，范围 -100 ~ 100，负值表示受到更多虚数伤害。
 * 创建走 TAA 的 {@link AttributesLibCompat#create} —— 装了 attributeslib 得到百分比属性
 * （tooltip 显示 20%），未装则退回原版 {@code RangedAttribute}，两种情况下 attribute id /
 * descriptionId 完全一致，存档不丢。</p>
 */
public final class XlAttributes {
    /** RangedAttribute 的 descriptionId 就是完整 lang key（不会再拼父路径）。 */
    public static final String IMAGINARY_DAMAGE_RESISTANCE_DESC =
            "attribute.name." + Xlvergilbaubles.MODID + ".imaginary_damage_resistance";

    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, Xlvergilbaubles.MODID);

    /** 默认 20、范围 -100 ~ 100（与旧工程 TccAttributes 逐字一致）。 */
    public static final RegistryObject<Attribute> IMAGINARY_DAMAGE_RESISTANCE =
            ATTRIBUTES.register("imaginary_damage_resistance", () -> AttributesLibCompat
                    .create(IMAGINARY_DAMAGE_RESISTANCE_DESC, 20.0D, -100.0D, 100.0D)
                    .setSyncable(true));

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
        Attribute resistance = IMAGINARY_DAMAGE_RESISTANCE.get();
        for (EntityType<? extends LivingEntity> type : event.getTypes()) {
            if (!event.has(type, resistance)) {
                event.add(type, resistance);
            }
        }
    }

    public static Attribute imaginaryDamageResistance() {
        return IMAGINARY_DAMAGE_RESISTANCE.get();
    }
}
