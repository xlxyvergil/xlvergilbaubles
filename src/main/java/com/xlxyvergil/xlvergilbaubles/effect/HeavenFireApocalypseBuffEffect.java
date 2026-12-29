package com.xlxyvergil.xlvergilbaubles.effect;

import com.xlxyvergil.xlvlib.util.AttributeHelper;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** 天火强化：枪械伤害提升。 */
public class HeavenFireApocalypseBuffEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.5D;

    /** 修饰符 UUID：保持固定不变，否则存档里已存在的同名修饰符会叠加而不是被替换。 */
    public static final String MODIFIER_UUID = "ba764054-9ad7-493e-b1bd-a6def116012d";

    public HeavenFireApocalypseBuffEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF5555);
    }

    /** 注册表就绪后绑定 TAA 的枪械伤害属性（TAA 为本模组硬依赖）。 */
    public void initModifiers() {
        Attribute attribute = AttributeHelper.BULLET_GUNDAMAGE;
        addAttributeModifier(attribute, MODIFIER_UUID, DEFAULT_VALUE_PER_LEVEL,
                AttributeModifier.Operation.MULTIPLY_BASE);
    }
}
