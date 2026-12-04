package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.tcclib.variant.CurioVariantItem;

/**
 * {@code heiyuan_baihua}（系列 {@code finale_tdk} 的唯一一档，special 阶）—— 变体饰品骨架。
 *
 * <p>终章件没有 T1/T2 前置，档位直接写在变体 JSON 里（{@code "tier": "special"}），
 * 由 {@code KeyTier} 经 {@code XlBoundVariantDefinition} 读出。变体差异来自物品 NBT 加数据包定义，
 * 本类不含业务逻辑。</p>
 */
public class HeiyuanBaihua extends CurioVariantItem {
    /** 本物品承载的变体系列键，必须与数据包 JSON 的 {@code series} 完全一致。 */
    public static final String SERIES = "finale_tdk";

    public HeiyuanBaihua(Properties properties) {
        super(properties);
    }

    // TODO(S4): 按 tier 分档的业务——覆写 declareVariantModifiers / applySideEffects / appendVariantTooltip。
}
