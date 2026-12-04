package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.tcclib.variant.CurioVariantItem;

/**
 * {@code wangshi_de_huanmeng}（系列 {@code huanmeng_tdk} 的 T1 档）—— 变体饰品骨架。
 *
 * <p>档位差异全部来自物品 NBT 加数据包定义，本类不含业务逻辑。</p>
 */
public class WangshiDeHuanmeng extends CurioVariantItem {
    /** 本物品承载的变体系列键，必须与数据包 JSON 的 {@code series} 完全一致。 */
    public static final String SERIES = "huanmeng_tdk";

    public WangshiDeHuanmeng(Properties properties) {
        super(properties);
    }

    // TODO(S4): 按 tier 分档的业务——覆写 declareVariantModifiers / applySideEffects / appendVariantTooltip。
}
