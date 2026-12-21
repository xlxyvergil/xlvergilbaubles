package com.xlxyvergil.xlvergilbaubles.weapon;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;

/**
 * xlvb 的三个武器改装槽组只读标识与变体索引工具。槽组定义与归属全部由数据包提供，
 * 这里不再向 tcclib 注册任何槽组或解析器：
 * <ul>
 *   <li>{@code xlvergilbaubles:flame_moth} ← 逐火之蛾系列（原 Curios 槽 tcc_3rd）</li>
 *   <li>{@code xlvergilbaubles:divine_key} ← 神之键系列（原 Curios 槽 tcc_tdk）</li>
 *   <li>{@code xlvergilbaubles:event_record} ← 事件/计数改装件系列</li>
 * </ul>
 * 实际坐标、颜色、贴图和文案键见 {@code data/xlvergilbaubles/weapon_mod_slots/*.json}；
 * 每件改装件的可安装槽见 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 {@code slotGroups}。
 */
public final class XlvbWeaponSlots {

    public static final ResourceLocation FLAME_MOTH = ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "flame_moth");
    public static final ResourceLocation DIVINE_KEY = ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "divine_key");
    public static final ResourceLocation EVENT_RECORD = ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "event_record");

    public static final int FLAME_MOTH_ORDER = 300;
    public static final int DIVINE_KEY_ORDER = 310;
    public static final int EVENT_RECORD_ORDER = 320;

    /** 旧 TCC 时代的 Curios 槽位底图，随 xlvb 资源保留；作为新武器改装槽的框内图案。 */
    public static final ResourceLocation FLAME_MOTH_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "textures/slot/tcc_3rd.png");
    public static final ResourceLocation DIVINE_KEY_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "textures/slot/tcc_tdk.png");
    public static final ResourceLocation EVENT_RECORD_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "textures/slot/event_record.png");

    private static final List<String> FLAME_MOTH_VARIANTS = List.of(
            "aomie", "aponia", "brahma_beasts", "cuiyao_zhi_ge",
            "duchen_zhi_yu", "eden", "fanxing", "fusheng",
            "griseo", "hua", "huajie_zhiyan", "huangjin",
            "huishi_zhijuan", "island_boom_raven", "jielv", "juezhe",
            "kalpas", "kongmeng", "kosma", "liming_zhi_shao",
            "lueji_zhi_shou", "luoxuan", "mebius", "pado_philipis",
            "raven", "salvation", "shenzui_zhijian", "shijie_zhi_she",
            "su", "summer_beach", "tianhui", "vill_v",
            "wuxian", "xiora", "xuguang", "yuxi_zhixia",
            "zhen_wo"
            );

    private static final List<String> DIVINE_KEY_VARIANTS = List.of(
            "bushi_shiwu", "dizang_yuhun", "dominance_key", "eden_star",
            "fanchen_nandu", "heaven_fire_apocalypse", "heaven_fire_apocalypse_endless", "heaven_fire_judgment",
            "heiyuan_baihua", "imer", "judgement_key", "la_zhi_yan",
            "meta_morph", "qianjie_yicheng", "qidian_chonggou", "qinshi_zhijian",
            "qishi_zhijian", "seven_thunders", "seven_thunders_thunder_seen", "shenen_jiejie",
            "shesha", "shijie_fanyan", "si_zhi_yi", "tingzhi_zhijian",
            "tuntian_zhijian", "wangshi_de_huanmeng", "wangshi_de_kuqiu", "wangshi_de_kuqiu_mingzhiqi",
            "wangshi_de_sheying", "wanwu_xiumian", "xukong_wancang", "xukong_wancang_yzth",
            "ye_zhi_tong", "yinguo_zhuanlun", "yongjie_zhijian", "yuduchen",
            "yuhun_shixian"
            );

    private static final Map<String, ResourceLocation> VARIANT_GROUP = new LinkedHashMap<>();

    static {
        for (String id : FLAME_MOTH_VARIANTS) {
            VARIANT_GROUP.put(id, FLAME_MOTH);
        }
        for (String id : DIVINE_KEY_VARIANTS) {
            VARIANT_GROUP.put(id, DIVINE_KEY);
        }
    }

    private XlvbWeaponSlots() {
    }

    /** 该变体是否由 xlvb 的两个系列槽组承载（只读查询，不参与安装判定）。 */
    public static boolean isXlvbVariant(String variantId) {
        return variantId != null && VARIANT_GROUP.containsKey(variantId);
    }

    public static Set<String> allVariants() {
        return Set.copyOf(VARIANT_GROUP.keySet());
    }
}
