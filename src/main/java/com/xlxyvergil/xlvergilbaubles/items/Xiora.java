package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.tcclib.variant.CurioVariantItem;

/**
 * {@code xiora}（系列 {@code raven_3rd} 的 T1 档）—— 变体饰品骨架。
 *
 * <p>变体差异全部来自物品 NBT（{@code tcc_variant} / {@code tcc_series}）
 * 加数据包定义（{@code data/xlvergilbaubles/curio_variants/}），档位由 {@code key_tiers.json} 给出，
 * 本类不含业务逻辑。</p>
 */
public class Xiora extends CurioVariantItem {
    /** 本物品承载的变体系列键，必须与数据包 JSON 的 {@code series} 完全一致。 */
    public static final String SERIES = "raven_3rd";

    public Xiora(Properties properties) {
        super(properties);
    }

    // TODO(S4): 按 tier 分档的业务——覆写 declareVariantModifiers / applySideEffects / appendVariantTooltip。
}
