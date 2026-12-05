package com.xlxyvergil.xlvergilbaubles.util;

import net.minecraft.world.entity.ai.attributes.Attribute;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

/**
 * 虚数抗性的读侧工具（旧 {@code tcc.helpers.ImaginaryResistanceHelper} 的读侧部分）。
 *
 * <p><b>成长规则（{@code evolution_rules.json}）已主动舍弃</b>：旧版有 25 条规则让玩家凭
 * 击杀、生存天数、维度停留、附魔等行为给饰品积攒虚数抗性（数据 {@code tcc_defaults/evolution_rules.json}，
 * 读侧为 {@code getMaxExtraResistanceFromProgressRules(String itemId)}）。按设计决定不移植，
 * 因此本类里与"成长"相关的两个方法恒返回基础值，不再从物品 NBT 读取任何进度。</p>
 *
 * <p>保留 {@link #getExtraResistanceFromProgress(CompoundTag)} 与
 * {@link #calculateTotalResistance(int, CompoundTag)} 是因为 25 处调用点的语义都是
 * 「基础抗性 + 成长抗性」——成长恒 0 时就是基础抗性，删掉方法只会让调用点退化成裸字面量，
 * 反而看不出这里原本设计过成长。这两个方法的 javadoc 是这条设计决定的唯一记录点。</p>
 *
 * <p><b>旧存档的 {@code Progress_*} 键不迁移、不读取</b>：进化时由
 * {@code XlEvolutionExecutor} 调 {@code XlGrowthCounter#reset} 顺手清掉，避免旧键永远留在物品上
 * 让人误以为积攒有效。</p>
 */
public final class ImaginaryResistanceHelper {

    public static final String IMAGINARY_RESISTANCE_ATTRIBUTE = "xlvergilbaubles:imaginary_damage_resistance";

    private ImaginaryResistanceHelper() {
    }

    /**
     * 成长带来的额外虚数抗性，<b>恒为 0</b>。
     *
     * <p>成长规则功能已舍弃；参数保留只为不改 25 处调用点的主语（它们都写成
     * {@code 1.0 + getExtraResistanceFromProgress(tag)}）。</p>
     */
    public static double getExtraResistanceFromProgress(CompoundTag tag) {
        return 0.0;
    }

    /** 基础抗性 + 成长抗性（成长部分恒 0）。 */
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
        double resistance = entity.getAttributeValue(XlAttributes.IMAGINARY_DAMAGE_RESISTANCE);
        return Math.max(0.0, Math.min(1.0, resistance * factor));
    }

    /**
     * 读取实际虚数抗性数值（用作数值百分比），负值按 0 处理。
     */
    public static double getResistanceValue(LivingEntity entity) {
        if (entity == null) {
            return 0.0;
        }
        double resistance = entity.getAttributeValue(XlAttributes.IMAGINARY_DAMAGE_RESISTANCE);
        return Math.max(0.0, resistance);
    }
}
