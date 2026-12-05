package com.xlxyvergil.xlvergilbaubles.attribute;

import net.neoforged.neoforge.common.NeoForge;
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
 * <p>当前只有一条：虚数伤害抗性（imaginary_damage_resistance）。数值语义沿用旧工程
 * {@code TccAttributes}：默认 20，范围 -100 ~ 100，负值表示受到更多虚数伤害。</p>
 *
 * <p><b>1.21.1 的差异（已核对 taa 1.21.1 jar）</b>：1.20.1 走的是
 * {@code com.xlxyvergil.taa.compat.attributeslib.AttributesLibCompat#create}
 * （装了 AttributesLib 时得到百分比属性、tooltip 显示 20%），但 <b>taa 的 1.21.1 产物
 * （curse fileId 9006058）已经删掉了整个 {@code compat.attributeslib} 包</b> —— 因为
 * AttributesLib 本身没有 1.21.1 版本。所以这里退回蓝本自带的兜底分支：原版
 * {@link RangedAttribute}。attribute id / descriptionId 完全一致，存档不丢，
 * 只是 tooltip 显示裸数值而非百分比。此项已写入迁移报告的「语义差异」。</p>
 */
public final class XlAttributes {
    /** RangedAttribute 的 descriptionId 就是完整 lang key（不会再拼父路径）。 */
    public static final String IMAGINARY_DAMAGE_RESISTANCE_DESC =
            "attribute.name." + Xlvergilbaubles.MODID + ".imaginary_damage_resistance";

    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, Xlvergilbaubles.MODID);

    /** 默认 20、范围 -100 ~ 100（与旧工程 TccAttributes 逐字一致）。 */
    public static final DeferredHolder<Attribute, Attribute> IMAGINARY_DAMAGE_RESISTANCE =
            ATTRIBUTES.register("imaginary_damage_resistance", () -> new RangedAttribute(
                    IMAGINARY_DAMAGE_RESISTANCE_DESC, 20.0D, -100.0D, 100.0D).setSyncable(true));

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
