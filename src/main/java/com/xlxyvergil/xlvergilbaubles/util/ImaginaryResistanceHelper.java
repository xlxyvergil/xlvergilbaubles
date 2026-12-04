package com.xlxyvergil.xlvergilbaubles.util;

import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

/**
 * 虚数抗性的读侧工具（旧 {@code tcc.helpers.ImaginaryResistanceHelper} 原样搬运）。
 *
 * <p>属性引用改成本工程的 {@link XlAttributes#IMAGINARY_DAMAGE_RESISTANCE}；属性 id 常量换成
 * {@code xlvergilbaubles:} 命名空间，以便 {@code evolution_rules.json} 的
 * {@code progress.attribute} 与之逐字对应（§9.3）。</p>
 *
 * <p><b>NBT 键 {@code Progress_tcc_imaginary_damage_resistance} 保持旧字符串不动</b>：
 * §9.4 会把读侧整体改成「按物品的 {@code Progress_<item_id>}」，那属于 evolution 切片（S6）；
 * 在此之前保留旧键，才能把旧存档的进度值 1:1 迁移过来（§9.5）。</p>
 *
 * <p>旧版的 {@code getMaxExtraResistanceFromProgressRules(String itemId)} 依赖
 * {@code EvolutionRegistry}（S6 才搬），本切片未搬，见 §7.1。</p>
 */
public final class ImaginaryResistanceHelper {

    public static final String IMAGINARY_RESISTANCE_ATTRIBUTE = "xlvergilbaubles:imaginary_damage_resistance";
    public static final String IMAGINARY_RESISTANCE_NBT_KEY = "Progress_tcc_imaginary_damage_resistance";

    private ImaginaryResistanceHelper() {
    }

    /** 从物品 NBT 读成长带来的额外虚数抗性。 */
    public static double getExtraResistanceFromProgress(CompoundTag tag) {
        if (tag == null) {
            return 0.0;
        }
        return tag.getDouble(IMAGINARY_RESISTANCE_NBT_KEY);
    }

    /** 基础抗性 + 成长抗性。 */
    public static double calculateTotalResistance(int baseResistance, CompoundTag tag) {
        return baseResistance + getExtraResistanceFromProgress(tag);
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
