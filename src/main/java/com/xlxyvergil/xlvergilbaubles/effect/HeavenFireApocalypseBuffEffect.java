package com.xlxyvergil.xlvergilbaubles.effect;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** 天火强化：枪械伤害提升。 */
public class HeavenFireApocalypseBuffEffect extends MobEffect {

    public static final double DEFAULT_VALUE_PER_LEVEL = 0.5D;

    /** 旧版修饰符 UUID：保持常量记录；1.21.1 使用效果 id 作为修饰符 id。 */
    public static final String MODIFIER_UUID = "ba764054-9ad7-493e-b1bd-a6def116012d";

    public HeavenFireApocalypseBuffEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF5555);
    }

    /** 注册表就绪后绑定 TAA 的枪械伤害属性（TAA 为本模组硬依赖）。 */
    public void initModifiers() {
        Holder<Attribute> attribute = AttributeHelper.BULLET_GUNDAMAGE;
        addAttributeModifier(attribute, Xlvergilbaubles.id("heaven_fire_apocalypse_buff"),
                DEFAULT_VALUE_PER_LEVEL, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }
}
