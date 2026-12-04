package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.tcclib.variant.CurioVariantItem;

/**
 * {@code zhen_wo}（系列 {@code finale_3rd} 的唯一一档，special 阶）—— 变体饰品骨架。
 *
 * <p>终章件没有 T1/T2 前置，变体 JSON 里不写档位，special 阶由 {@code key_tiers.json} 的
 * {@code special} 组给出。变体差异来自物品 NBT 加数据包定义，本类不含业务逻辑。</p>
 */
public class ZhenWo extends CurioVariantItem {
    /** 本物品承载的变体系列键，必须与数据包 JSON 的 {@code series} 完全一致。 */
    public static final String SERIES = "finale_3rd";

    public ZhenWo(Properties properties) {
        super(properties);
    }

    // TODO(S4): 按 tier 分档的业务——覆写 declareVariantModifiers / applySideEffects / appendVariantTooltip。
}
