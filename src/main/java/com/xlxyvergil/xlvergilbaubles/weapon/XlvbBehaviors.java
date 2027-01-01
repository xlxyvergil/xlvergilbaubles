package com.xlxyvergil.xlvergilbaubles.weapon;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.Aponia;
import com.xlxyvergil.xlvergilbaubles.items.DizangYuhun;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import com.xlxyvergil.xlvergilbaubles.items.EdenStar;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.items.Griseo;
import com.xlxyvergil.xlvergilbaubles.items.HeavenFireJudgment;
import com.xlxyvergil.xlvergilbaubles.items.HeiyuanBaihua;
import com.xlxyvergil.xlvergilbaubles.items.Hua;
import com.xlxyvergil.xlvergilbaubles.items.Imer;
import com.xlxyvergil.xlvergilbaubles.items.Kalpas;
import com.xlxyvergil.xlvergilbaubles.items.Kosma;
import com.xlxyvergil.xlvergilbaubles.items.Mebius;
import com.xlxyvergil.xlvergilbaubles.items.PadoPhilipis;
import com.xlxyvergil.xlvergilbaubles.items.QianjieYicheng;
import com.xlxyvergil.xlvergilbaubles.items.SevenThunders;
import com.xlxyvergil.xlvergilbaubles.items.Su;
import com.xlxyvergil.xlvergilbaubles.items.SummerBeach;
import com.xlxyvergil.xlvergilbaubles.items.VillV;
import com.xlxyvergil.xlvergilbaubles.items.WangshiDeHuanmeng;
import com.xlxyvergil.xlvergilbaubles.items.WangshiDeKuqiu;
import com.xlxyvergil.xlvergilbaubles.items.WangshiDeSheying;
import com.xlxyvergil.xlvergilbaubles.items.WanwuXiumian;
import com.xlxyvergil.xlvergilbaubles.items.Xiora;
import com.xlxyvergil.xlvergilbaubles.items.XukongWancang;
import com.xlxyvergil.xlvergilbaubles.items.XlBoundModItem;
import com.xlxyvergil.xlvergilbaubles.items.Yuduchen;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import com.xlxyvergil.xlvlib.weapon.api.VariantBehavior;
import com.xlxyvergil.xlvlib.weapon.api.VariantBehaviors;
import net.minecraft.resources.ResourceLocation;

/**
 * 按完整定义 ID 注册 XLVB 全部普通卡行为：26 个逐火之蛾/神之键家族与 62 个事件记录变体。
 * 行为对象无玩家/栈可变状态；宿主物品只有三个（flame_moth / divine_key / event_record）。
 */
public final class XlvbBehaviors {

    private XlvbBehaviors() {
    }

    public static void register() {
        registerHost("xiora", new Xiora());
        registerHost("summer_beach", new SummerBeach());
        registerHost("griseo", new Griseo());
        registerHost("kalpas", new Kalpas());
        registerHost("su", new Su());
        registerHost("vill_v", new VillV());
        registerHost("aponia", new Aponia());
        registerHost("eden", new Eden());
        registerHost("kosma", new Kosma());
        registerHost("mebius", new Mebius());
        registerHost("hua", new Hua());
        registerHost("pado_philipis", new PadoPhilipis());
        registerHost("zhen_wo", new ZhenWo());
        registerHost("seven_thunders", new SevenThunders());
        registerHost("heaven_fire_judgment", new HeavenFireJudgment());
        registerHost("qianjie_yicheng", new QianjieYicheng());
        registerHost("imer", new Imer());
        registerHost("wanwu_xiumian", new WanwuXiumian());
        registerHost("xukong_wancang", new XukongWancang());
        registerHost("wangshi_de_kuqiu", new WangshiDeKuqiu());
        registerHost("eden_star", new EdenStar());
        registerHost("dizang_yuhun", new DizangYuhun());
        registerHost("wangshi_de_sheying", new WangshiDeSheying());
        registerHost("yuduchen", new Yuduchen());
        registerHost("wangshi_de_huanmeng", new WangshiDeHuanmeng());
        registerHost("heiyuan_baihua", new HeiyuanBaihua());

        EventCharm eventCharm = new EventCharm();
        for (String path : EventCharm.EVENT_VARIANT_IDS) {
            registerExact(path, eventCharm);
        }
    }

    private static void registerHost(String hostPath, XlBoundModItem behavior) {
        XlvbSeriesTable.bindVariants(hostPath, behavior.variantIds());
        for (ResourceLocation id : behavior.variantIds()) {
            VariantBehaviors.register(id, behavior);
        }
    }

    private static void registerExact(String path, VariantBehavior behavior) {
        ResourceLocation id = ResourceLocation.tryParse(Xlvergilbaubles.MODID + ":" + path);
        if (id == null) {
            throw new IllegalStateException("Invalid xlvb variant: " + path);
        }
        VariantBehaviors.register(id, behavior);
    }
}
