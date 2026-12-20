package com.xlxyvergil.xlvergilbaubles.weapon;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.xlxyvergil.tcclib.weapon.WeaponModRules;
import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;

/**
 * xlvb 在 tcclib 武器改装引擎里注册的两个自有槽组（一把武器各 1 格）：
 * <ul>
 *   <li>{@code xlvergilbaubles:flame_moth} ← 逐火之蛾系列（原 Curios 槽 tcc_3rd）</li>
 *   <li>{@code xlvergilbaubles:divine_key} ← 神之键系列（原 Curios 槽 tcc_tdk）</li>
 * </ul>
 * 槽位内布局坐标相对普通槽网格左上角；两格横向并排放在面板右上方（标注红框位置），
 * 不与普通 2×4 网格及 TCC 的 special/arcane 槽冲突。框内底图沿用旧 TCC 时代的两张槽位底图
 * （逐火之蛾 {@code tcc_3rd.png}、神之键 {@code tcc_tdk.png}），纯色只作底图加载失败时的兜底。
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
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "textures/slot/tcc_kb.png");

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

    /** 公共入口调用一次：注册两个槽组 + 槽组解析器（幂等，客户端/服务端都需要）。 */
    public static void register() {
        WeaponModSlots.register(WeaponModSlotGroup.builder(FLAME_MOTH, 1)
                .columns(1)
                .offset(114, -26)
                .order(FLAME_MOTH_ORDER)
                .colors(0xFFC85A2E, 0xFF3A1A12, 0xFFFF8A5B, 0xFF5A2418)
                .texture(FLAME_MOTH_TEXTURE)
                .tooltip("xlvergilbaubles.weapon_mod.slot.flame_moth",
                        "xlvergilbaubles.weapon_mod.slot.flame_moth.desc")
                .build());
        WeaponModSlots.register(WeaponModSlotGroup.builder(DIVINE_KEY, 1)
                .columns(1)
                .offset(136, -26)
                .order(DIVINE_KEY_ORDER)
                .colors(0xFF8A6BE8, 0xFF1E1836, 0xFFB39BFF, 0xFF2C2350)
                .texture(DIVINE_KEY_TEXTURE)
                .tooltip("xlvergilbaubles.weapon_mod.slot.divine_key",
                        "xlvergilbaubles.weapon_mod.slot.divine_key.desc")
                .build());
        // 事件/计数改装件独立槽（原 Curios tcc_event 的改装件形态）：每把武器 1 格。
        WeaponModSlots.register(WeaponModSlotGroup.builder(EVENT_RECORD, 1)
                .columns(1)
                .offset(158, -26)
                .order(EVENT_RECORD_ORDER)
                .colors(0xFF4A90C2, 0xFF122430, 0xFF7CC7F2, 0xFF1B3A4D)
                .texture(EVENT_RECORD_TEXTURE)
                .tooltip("xlvergilbaubles.weapon_mod.slot.event_record",
                        "xlvergilbaubles.weapon_mod.slot.event_record.desc")
                .build());
        WeaponModRules.registerSlotGroupResolver(100, variantId ->
                variantId == null ? null
                        : variantId.startsWith("event_") ? Set.of(EVENT_RECORD)
                        : (VARIANT_GROUP.containsKey(variantId) ? Set.of(VARIANT_GROUP.get(variantId)) : null));
    }

    /** 该变体是否由 xlvb 的两个自有槽组承载。 */
    public static boolean isXlvbVariant(String variantId) {
        return variantId != null && VARIANT_GROUP.containsKey(variantId);
    }

    public static Set<String> allVariants() {
        return Set.copyOf(VARIANT_GROUP.keySet());
    }
}
