package com.xlxyvergil.xlvergilbaubles.util;

import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import net.minecraft.world.entity.LivingEntity;

/**
 * 虚数抗性的读侧工具（旧 {@code tcc.helpers.ImaginaryResistanceHelper} 的读侧部分）。
 *
 * <p><b>成长进度功能已删除</b>：虚数抗性只有固定的基础点数，不存在「击杀 / 生存天数 / 维度停留 /
 * 附魔 → 虚数抗性」进度，也不读取任何 {@code Progress_*} NBT。各逐火之蛾系列的常驻抗性由各自的独立配置提供
 * （见 {@link XlvbFlameMothResonance.Series}），真我使用自己的配置；本类只读取实体此刻的属性值。</p>
 */
public final class ImaginaryResistanceHelper {

    public static final String IMAGINARY_RESISTANCE_ATTRIBUTE = "xlvergilbaubles:imaginary_damage_resistance";

    private ImaginaryResistanceHelper() {
    }

    /**
     * 实际虚数抗性 ÷100 转为概率，负值按 0%，100+ 封顶 100%。
     */
    public static double getResistanceProbability(LivingEntity entity) {
        return getResistanceProbability(entity, 0.01);
    }

    /**
     * 实际虚数抗性 × 系数转为概率，负值按 0%，结果封顶 100%。
     * 系数由调用方配置（如舍沙的 buffRemovalFactor）。
     */
    public static double getResistanceProbability(LivingEntity entity, double factor) {
        if (entity == null) {
            return 0.0;
        }
        double resistance = entity.getAttributeValue(XlAttributes.IMAGINARY_DAMAGE_RESISTANCE.get());
        return Math.max(0.0, Math.min(1.0, resistance * factor));
    }

    /**
     * 读取实际虚数抗性数值（用作数值百分比），负值按 0 处理。
     */
    public static double getResistanceValue(LivingEntity entity) {
        if (entity == null) {
            return 0.0;
        }
        double resistance = entity.getAttributeValue(XlAttributes.IMAGINARY_DAMAGE_RESISTANCE.get());
        return Math.max(0.0, resistance);
    }
}
