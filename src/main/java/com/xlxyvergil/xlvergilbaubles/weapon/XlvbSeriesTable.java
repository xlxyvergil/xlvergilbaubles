package com.xlxyvergil.xlvergilbaubles.weapon;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * xlvb 逐火之蛾（flame_moth）↔ 神之键（divine_key）13 个系列组的宿主物品对照表。
 *
 * <p><b>纯 Java、只按宿主物品注册 ID 的 path 判定：</b>不读取物品栈 NBT、档位、变体 id、系列字符串或任何注册表。
 * 一个宿主物品承载同系列的三个档位/变体（如 {@code xiora}/{@code raven}/{@code island_boom_raven} 都装在
 * {@code xlvergilbaubles:xiora} 这个物品上），所以表里每格只列 26 个宿主物品 id 之一，同组内任意变体天然同组。</p>
 *
 * <p>本表同时记录每件宿主属于哪一侧（逐火之蛾 / 神之键）：安装方向校验只比较组号；卸载联动需要区分
 * 「同组逐火仍在逐火槽」与「同组神之键仍在神之键槽」，不能只看组号。事件计数件、其它模组的物品与未知 id 不在表中。</p>
 */
final class XlvbSeriesTable {

    /** 宿主物品承载的槽组侧别。 */
    enum Side {
        FLAME_MOTH,
        DIVINE_KEY
    }

    /**
     * 一个已登记宿主的配对结果。
     *
     * @param group 系列组号 1..{@link #GROUP_COUNT}
     * @param side  该宿主是逐火之蛾件还是神之键件
     */
    record Series(int group, Side side) {
    }

    /** 逐火之蛾 ↔ 神之键配对组总数。 */
    static final int GROUP_COUNT = 13;

    private static final Map<String, Series> BY_HOST;
    private static final Map<String, Series> BY_VARIANT = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        Map<String, Series> hosts = new LinkedHashMap<>();
        flame(hosts, 1, "xiora");
        divine(hosts, 1, "seven_thunders");
        flame(hosts, 2, "mebius");
        divine(hosts, 2, "wangshi_de_sheying");
        flame(hosts, 3, "eden");
        divine(hosts, 3, "eden_star");
        flame(hosts, 4, "summer_beach");
        divine(hosts, 4, "heaven_fire_judgment");
        flame(hosts, 5, "griseo");
        divine(hosts, 5, "qianjie_yicheng");
        flame(hosts, 6, "su");
        divine(hosts, 6, "wanwu_xiumian");
        flame(hosts, 7, "vill_v");
        divine(hosts, 7, "xukong_wancang");
        flame(hosts, 8, "hua");
        divine(hosts, 8, "yuduchen");
        flame(hosts, 9, "kosma");
        divine(hosts, 9, "dizang_yuhun");
        flame(hosts, 10, "kalpas");
        divine(hosts, 10, "imer");
        flame(hosts, 11, "aponia");
        divine(hosts, 11, "wangshi_de_kuqiu");
        flame(hosts, 12, "pado_philipis");
        divine(hosts, 12, "wangshi_de_huanmeng");
        flame(hosts, 13, "zhen_wo");
        divine(hosts, 13, "heiyuan_baihua");
        BY_HOST = Collections.unmodifiableMap(hosts);
    }

    private XlvbSeriesTable() {
    }

    private static void flame(Map<String, Series> hosts, int group, String hostPath) {
        put(hosts, hostPath, new Series(group, Side.FLAME_MOTH));
    }

    private static void divine(Map<String, Series> hosts, int group, String hostPath) {
        put(hosts, hostPath, new Series(group, Side.DIVINE_KEY));
    }

    private static void put(Map<String, Series> hosts, String hostPath, Series series) {
        if (hosts.put(hostPath, series) != null) {
            throw new IllegalStateException("duplicate xlvb host in series table: " + hostPath);
        }
    }

    /** 把宿主行为携带的完整变体 ID 绑定到该宿主的系列组；仅初始化期调用。 */
    static void bindVariants(String hostPath, java.util.Collection<net.minecraft.resources.ResourceLocation> variantIds) {
        Series series = BY_HOST.get(hostPath);
        if (series == null) {
            throw new IllegalArgumentException("Unknown xlvb series host: " + hostPath);
        }
        for (net.minecraft.resources.ResourceLocation id : variantIds) {
            if (id != null && BY_VARIANT.put(id.getPath(), series) != null) {
                throw new IllegalStateException("Variant bound twice: " + id);
            }
        }
    }

    /** 变体 path 或旧宿主 path → 系列组与侧别；未知或事件计数件返回 {@code null}。 */
    static Series seriesOfPath(String hostOrVariantPath) {
        if (hostOrVariantPath == null) {
            return null;
        }
        Series series = BY_VARIANT.get(hostOrVariantPath);
        return series != null ? series : BY_HOST.get(hostOrVariantPath);
    }

    /** 宿主物品注册 ID 的 path → 系列组号 1..13；未知路径返回 0（不参与本规则）。 */
    static int groupOfPath(String hostPath) {
        Series series = seriesOfPath(hostPath);
        return series == null ? 0 : series.group();
    }

    /** 只读的宿主 path → 系列视图（供数据一致性测试遍历）。 */
    static Map<String, Series> hosts() {
        return BY_HOST;
    }
}
