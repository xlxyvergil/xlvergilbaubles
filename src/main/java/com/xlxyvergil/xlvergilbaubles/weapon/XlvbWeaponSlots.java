package com.xlxyvergil.xlvergilbaubles.weapon;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;

import net.minecraft.resources.ResourceLocation;

/**
 * xlvb 的三个武器改装槽组标识、代码注册定义与变体索引工具。槽组不再由数据包提供：
 * {@link #registerGroups()} 在模组 common 构造期（双端）把三组的数量、位置、颜色、贴图与文案键
 * 注册进 TCCLib 的代码注册表；每件改装件的可安装槽仍由 {@code data/xlvergilbaubles/weapon_mods/*.json}
 * 的 {@code slotGroups} 声明（只写槽组 id，不写几何/格数）：
 * <ul>
 *   <li>{@code xlvergilbaubles:flame_moth} ← 逐火之蛾系列（原 Curios 槽 tcc_3rd）</li>
 *   <li>{@code xlvergilbaubles:divine_key} ← 神之键系列（原 Curios 槽 tcc_tdk）</li>
 *   <li>{@code xlvergilbaubles:event_record} ← 事件/计数改装件系列</li>
 * </ul>
 * 三组的实际坐标、颜色、贴图和文案键在下方 {@link #registerGroups()} 中按原数据包定义逐字段保留。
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

    /**
     * common 构造期（服务端与客户端都执行）调用：向 TCCLib 代码注册 xlvb 三个槽组。
     * 各字段与此前 {@code data/xlvergilbaubles/weapon_mod_slots/*.json} 完全一致；同定义重复调用幂等。
     */
    public static void registerGroups() {
        WeaponModSlots.register(WeaponModSlotGroup.builder(FLAME_MOTH, 1)
                .columns(1)
                .offset(0, 56)
                .order(FLAME_MOTH_ORDER)
                .colors(0xFFC85A2E, 0xFF3A1A12, 0xFFFF8A5B, 0xFF5A2418)
                .texture(FLAME_MOTH_TEXTURE)
                .tooltip("xlvergilbaubles.weapon_mod.slot.flame_moth",
                        "xlvergilbaubles.weapon_mod.slot.flame_moth.desc")
                .build());
        WeaponModSlots.register(WeaponModSlotGroup.builder(DIVINE_KEY, 1)
                .columns(1)
                .offset(22, 56)
                .order(DIVINE_KEY_ORDER)
                .colors(0xFF8A6BE8, 0xFF1E1836, 0xFFB39BFF, 0xFF2C2350)
                .texture(DIVINE_KEY_TEXTURE)
                .tooltip("xlvergilbaubles.weapon_mod.slot.divine_key",
                        "xlvergilbaubles.weapon_mod.slot.divine_key.desc")
                .build());
        WeaponModSlots.register(WeaponModSlotGroup.builder(EVENT_RECORD, 1)
                .columns(1)
                .offset(44, 56)
                .order(EVENT_RECORD_ORDER)
                .colors(0xFF4A90C2, 0xFF122430, 0xFF7CC7F2, 0xFF1B3A4D)
                .texture(EVENT_RECORD_TEXTURE)
                .tooltip("xlvergilbaubles.weapon_mod.slot.event_record",
                        "xlvergilbaubles.weapon_mod.slot.event_record.desc")
                .build());
    }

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
