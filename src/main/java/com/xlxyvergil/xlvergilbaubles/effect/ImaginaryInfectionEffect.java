package com.xlxyvergil.xlvergilbaubles.effect;

import net.minecraft.world.entity.ai.attributes.Attribute;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import java.util.Set;
import net.neoforged.neoforge.common.EffectCure;
import java.util.List;
import java.util.UUID;

/**
 * 虚数侵染标记：每级降低目标虚数抗性，伤害由虚数崩解独立处理。
 *
 * <p><b>本类不得订阅事件。</b>旧工程有把 {@code EVENT_BUS.register(this)} 写在效果构造器里的反面
 * 写法（效果实例被总线强引用、且每个实例一份监听器），这里一律把需要聚合的逻辑放到
 * {@code event.XlvbImaginaryHandler} 的静态方法里。</p>
 *
 * <p>颜色 / UUID / 每级数值与旧 {@code tcc:imaginary_infection} 逐字一致，旧存档里的效果实例
 * 与属性修饰 UUID 因此可以原样继承。</p>
 */
public class ImaginaryInfectionEffect extends MobEffect {
    /** 每级数值。注册期读不到配置，所以写死在常量里；tooltip 复用同一个常量。 */
    public static final double VALUE_PER_LEVEL = 5.0D;

    /** 与旧工程一致：虚数抗性 -5/级 的修饰符 UUID。 */
    private static final UUID RESISTANCE_REDUCTION_UUID = UUID.fromString("c5e93bb9-7164-4ed3-b2fb-b103a80496b0");

    public ImaginaryInfectionEffect() {
        super(MobEffectCategory.NEUTRAL, 0x8B0000);
        this.addAttributeModifier(XlAttributes.IMAGINARY_DAMAGE_RESISTANCE,
                AttributeHelper.modifierId(RESISTANCE_REDUCTION_UUID),
                -VALUE_PER_LEVEL,
                AttributeModifier.Operation.ADD_VALUE);
    }

    /**
     * 空 curativeItems 阻止 Goety / Warlock / Codger 等 boss 的 "剥离效果" 机制
     * （它们通过往 curativeItems 里塞牛奶类物品来清正面效果，中性效果也会被扫到）。
     */
    /** 1.21.1：以「不注册任何 {@link EffectCure}」复刻旧版空 curativeItems 的语义（见 ImaginaryCollapseEffect）。 */
    @Override
    public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance effectInstance) {
        // 故意留空：不注册任何 cure
    }
    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        // 属性修饰由 addAttributeModifier 自动管理，无需手动处理
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }
}
