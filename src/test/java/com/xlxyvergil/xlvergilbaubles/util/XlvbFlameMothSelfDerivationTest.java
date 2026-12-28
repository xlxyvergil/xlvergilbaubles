package com.xlxyvergil.xlvergilbaubles.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 自身闭合换算纯函数的可执行验证：Griseo T3 幸运、Hua T3 护甲/韧性比例、Kalpas T2/T3 最大生命值。
 * 这些函数只接收「本件自身虚数抗性」作为输入，生产代码以 XlvbFlameMothResonance.ownImaginaryResistance(self)
 * 的结果传入，并在原生 collectNativeModifiers 与 Tooltip 两处共用，不读取玩家实体总属性。
 */
class XlvbFlameMothSelfDerivationTest {

    @Test
    void griseoLuckIsFlooredFromOwnResistance() {
        // 默认 Griseo 系列自身声明抗性 52，每点幸运系数 1.0 → 52 点幸运
        assertEquals(52.0D, XlvbFlameMothResonance.selfLuckFromResistance(52.0D, 1.0D));
        // 向下取整：51.9 × 1.0 → 51
        assertEquals(51.0D, XlvbFlameMothResonance.selfLuckFromResistance(51.9D, 1.0D));
        // 每点系数 0.5：53 × 0.5 = 26.5 → 26
        assertEquals(26.0D, XlvbFlameMothResonance.selfLuckFromResistance(53.0D, 0.5D));
        // 0 抗性 → 0 幸运；同一输入重复计算稳定（无状态、无反馈）
        assertEquals(0.0D, XlvbFlameMothResonance.selfLuckFromResistance(0.0D, 1.0D));
        assertEquals(52.0D, XlvbFlameMothResonance.selfLuckFromResistance(52.0D, 1.0D));
    }

    @Test
    void huaArmorRatioComesFromOwnResistanceAndClampsNegative() {
        double perPoint = 0.01D;
        // 默认 Hua 自身声明抗性 66 → 总乘比例 0.66，即护甲/护甲韧性 +66%
        assertEquals(0.66D, XlvbFlameMothResonance.selfArmorRatioFromResistance(66.0D, perPoint), 1.0E-12D);
        assertEquals(66.0D, XlvbFlameMothResonance.selfArmorRatioFromResistance(66.0D, perPoint) * 100.0D, 1.0E-9D);
        // 90 点 → 0.90；负抗性按 0 处理，不产生负护甲比例
        assertEquals(0.90D, XlvbFlameMothResonance.selfArmorRatioFromResistance(90.0D, perPoint), 1.0E-12D);
        assertEquals(0.0D, XlvbFlameMothResonance.selfArmorRatioFromResistance(-10.0D, perPoint), 0.0D);
        assertEquals(0.0D, XlvbFlameMothResonance.selfArmorRatioFromResistance(0.0D, perPoint), 0.0D);
    }

    @Test
    void kalpasMaxHealthComesFromOwnResistanceWithFourDecimalRounding() {
        // 默认 Kalpas 自身声明抗性 72：花街之焰每点 1.0 → 72.00；殁每点 2.0 → 144.00
        assertEquals(72.0D, XlvbFlameMothResonance.selfMaxHealthFromResistance(72.0D, 1.0D), 0.0D);
        assertEquals(144.0D, XlvbFlameMothResonance.selfMaxHealthFromResistance(72.0D, 2.0D), 0.0D);
        // 四舍五入到 4 位：3.33333 × 1.0 → 3.3333；0.12345 × 0.5 = 0.061725 → 0.0617
        assertEquals(3.3333D, XlvbFlameMothResonance.selfMaxHealthFromResistance(3.33333D, 1.0D), 0.0D);
        assertEquals(0.0617D, XlvbFlameMothResonance.selfMaxHealthFromResistance(0.12345D, 0.5D), 0.0D);
        // 0 抗性/0 倍数 → 0；同一输入重复计算稳定
        assertEquals(0.0D, XlvbFlameMothResonance.selfMaxHealthFromResistance(0.0D, 1.0D), 0.0D);
        assertEquals(144.0D, XlvbFlameMothResonance.selfMaxHealthFromResistance(72.0D, 2.0D), 0.0D);
    }
}
