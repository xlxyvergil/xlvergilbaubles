package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.Aponia;
import com.xlxyvergil.xlvergilbaubles.items.AltarBlueprintItem;
import com.xlxyvergil.xlvergilbaubles.items.CollapseCrystal;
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
import com.xlxyvergil.xlvergilbaubles.items.RecordFragment;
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
import com.xlxyvergil.xlvergilbaubles.items.Yuduchen;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.List;

/**
 * 26 个变体饰品的物品注册表。
 *
 * <p><b>为什么每个 id 只有一个物品：</b>旧工程的 74 个物品 id 收拢成 26 个「系列宿主物品」，
 * T1/T2/T3 三档共用同一个物品，差异全部由物品 NBT（{@code tcc_variant} 等）加数据包定义
 * （{@code data/xlvergilbaubles/curio_variants/}）承载。物品 id 取该链 T1 的旧 id，
 * 保证旧存档里的物品 id 仍可对应（变体 id 也沿用旧 id 全集）。</p>
 *
 * <p><b>Properties 里不写稀有度：</b>稀有度由变体定义的 {@code rarity} 字段决定
 * （{@code CurioVariantItem#getRarity} 走 {@code LibRarities}），写死会盖掉 T2/T3。</p>
 */
public final class XlItems {

    /** 物品注册器；ModID 写死在 {@link Xlvergilbaubles#MODID}，禁止出现别的命名空间。 */
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, Xlvergilbaubles.MODID);

    // ---------------------------------------------------------------- tcc_3rd 的 13 个宿主物品

    public static final DeferredHolder<Item, Item> XIORA =
            ITEMS.register("xiora", () -> new Xiora(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> SUMMER_BEACH =
            // ：旧 SummerBeach / BrahmaBeasts / Salvation 三个类都带，三档共用本 id，不能丢
            ITEMS.register("summer_beach", () -> new SummerBeach(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> GRISEO =
            ITEMS.register("griseo", () -> new Griseo(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> KALPAS =
            ITEMS.register("kalpas", () -> new Kalpas(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> SU =
            ITEMS.register("su", () -> new Su(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> VILL_V =
            ITEMS.register("vill_v", () -> new VillV(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> APONIA =
            ITEMS.register("aponia", () -> new Aponia(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> EDEN =
            ITEMS.register("eden", () -> new Eden(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> KOSMA =
            ITEMS.register("kosma", () -> new Kosma(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> MEBIUS =
            ITEMS.register("mebius", () -> new Mebius(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> HUA =
            ITEMS.register("hua", () -> new Hua(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> PADO_PHILIPIS =
            ITEMS.register("pado_philipis", () -> new PadoPhilipis(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> ZHEN_WO =
            ITEMS.register("zhen_wo", () -> new ZhenWo(new Item.Properties().stacksTo(1)));

    // ---------------------------------------------------------------- tcc_tdk 的 13 个宿主物品

    public static final DeferredHolder<Item, Item> SEVEN_THUNDERS =
            ITEMS.register("seven_thunders", () -> new SevenThunders(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> HEAVEN_FIRE_JUDGMENT =
            ITEMS.register("heaven_fire_judgment",
                    () -> new HeavenFireJudgment(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> QIANJIE_YICHENG =
            ITEMS.register("qianjie_yicheng", () -> new QianjieYicheng(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> IMER =
            ITEMS.register("imer", () -> new Imer(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> WANWU_XIUMIAN =
            ITEMS.register("wanwu_xiumian", () -> new WanwuXiumian(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> XUKONG_WANCANG =
            ITEMS.register("xukong_wancang", () -> new XukongWancang(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> WANGSHI_DE_KUQIU =
            ITEMS.register("wangshi_de_kuqiu", () -> new WangshiDeKuqiu(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> EDEN_STAR =
            ITEMS.register("eden_star", () -> new EdenStar(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> DIZANG_YUHUN =
            ITEMS.register("dizang_yuhun", () -> new DizangYuhun(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> WANGSHI_DE_SHEYING =
            ITEMS.register("wangshi_de_sheying",
                    () -> new WangshiDeSheying(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> YUDUCHEN =
            ITEMS.register("yuduchen", () -> new Yuduchen(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> WANGSHI_DE_HUANMENG =
            ITEMS.register("wangshi_de_huanmeng",
                    () -> new WangshiDeHuanmeng(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> HEIYUAN_BAIHUA =
            ITEMS.register("heiyuan_baihua", () -> new HeiyuanBaihua(new Item.Properties().stacksTo(1)));

    // ---------------------------------------------------------------- 事件饰品（event 系列宿主）

    /**
     * 事件饰品：一件物品承载全部 {@code event_*} 变体。
     *
     * <p>它不是「进化链」的一员，而是同一物品挂 19 个变体定义（{@code curio_variants/event_*.json}），
     * 由 {@code tcc_variant} 区分，占 {@code tcc_event} 槽位。</p>
     *
     * <p><b>stack 上限 1：</b>计数与计时都存在物品 NBT 里，堆叠会让两份进度互相覆盖。
     * 稀有度不写死 —— 与别的宿主一样由变体定义的 {@code rarity} 决定。</p>
     */
    public static final DeferredHolder<Item, Item> EVENT_CHARM =
            ITEMS.register("event_charm", () -> new EventCharm(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<Item, Item> EVENT_KILL_BLANK = registerEventBlank("event_kill");
    public static final DeferredHolder<Item, Item> EVENT_GUNKILL_BLANK = registerEventBlank("event_gunkill");
    public static final DeferredHolder<Item, Item> EVENT_HEADSHOT_BLANK = registerEventBlank("event_headshot");
    public static final DeferredHolder<Item, Item> EVENT_DIMENSION_VISIT_BLANK = registerEventBlank("event_dimension_visit");

    private static DeferredHolder<Item, Item> registerEventBlank(String variant) {
        return ITEMS.register(variant + "_blank", () -> new com.xlxyvergil.xlvergilbaubles.items.EventRecordBlank(
                new Item.Properties(), variant));
    }

    // ---------------------------------------------------------------- 消耗品（不是变体宿主）

    /**
     * 崩坏结晶（合成终章饰品的钥匙）。
     *
     * <p><b>刻意不写进 {@link #orderedHosts()}：</b>那个列表是「26 个变体宿主」，创造页填充、
     * 客户端变体谓词、JEI 子类型解释器都按它遍历；结晶没有变体定义，混进去会让变体工具链
     * 去查一个不存在的变体。</p>
     *
     * <p>stack 上限 1：结晶体本身带 NBT 进度，堆叠会互相覆盖；也不设稀有度 —— 稀有度由
     * 「是否集满」等外部信息表达，写死会与终章的 {@code LibRarities} 档位语义打架。</p>
     */
    public static final DeferredHolder<Item, Item> COLLAPSE_CRYSTAL =
            ITEMS.register("collapse_crystal", () -> new CollapseCrystal(new Item.Properties().stacksTo(1)));

    // ---------------------------------------------------------------- 祭坛设计图（工具，不是变体宿主）

    /**
     * 祭坛设计图（旧工程 {@code tcc:altar_blueprint}）。
     *
     * <p>右键结构核心格：模板比对通过就把整座祭坛换成多方块结构，成型后再点一次解散。
     * 规则见 {@link AltarBlueprintItem}。</p>
     *
     * <p><b>不写进 {@link #orderedHosts()}：</b>它不是变体宿主（没有 {@code curio_variants}
     * 定义），混进去会让创造页填充与客户端变体谓词去查不存在的变体。创造页由
     * {@link XlCreativeTab} 单独追加。</p>
     */
    public static final DeferredHolder<Item, Item> ALTAR_BLUEPRINT =
            ITEMS.register("altar_blueprint",
                    () -> new AltarBlueprintItem(new Item.Properties().stacksTo(1)));

    // ---------------------------------------------------------------- 记录残片（消耗品，不是变体宿主）

    /**
     * 记录残片：一件物品承载全部残片，具体是哪一片写在自定义 NBT 的 {@code xlvb_fragment} 上。
     *
     * <p><b>stack 上限 16：</b>残片与变体宿主不同 —— 它们没有逐件进度，同一种残片本质上是
     * 可叠加的消耗品；上限取 16 而不是 64，是为了让商店按「单片 6 碎片」卖货时仍显得稀有，
     * 同时不会因为玩家一次买 8 片就散成 8 个格子。</p>
     *
     * <p><b>不写进 {@link #orderedHosts()}：</b>它不是变体宿主（没有 {@code curio_variants}
     * 定义），混进去会让创造页填充与客户端变体谓词去查不存在的变体。创造页由
     * {@link XlCreativeTab} 按数据包里的残片表逐片追加。</p>
     */
    public static final DeferredHolder<Item, Item> RECORD_FRAGMENT =
            ITEMS.register("record_fragment",
                    () -> new RecordFragment(new Item.Properties().stacksTo(16)));

    private XlItems() {
    }

    /** 挂 mod 总线（DeferredRegister 必须挂在 mod 事件总线上，不能挂 forge 总线）。 */
    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    /**
     * 按「先 tcc_3rd 后 tcc_tdk、组内按 WBS §1.2 系列顺序」列出全部 26 个宿主物品，
     * 末尾单独一组追加事件饰品。
     *
     * <p>创造页与客户端模型谓词都按这个顺序消费；改变顺序会直接改变创造页排版。</p>
     */
    public static List<DeferredHolder<Item, Item>> orderedHosts() {
        return List.of(
                XIORA, SUMMER_BEACH, GRISEO, KALPAS, SU, VILL_V, APONIA, EDEN, KOSMA, MEBIUS, HUA,
                PADO_PHILIPIS, ZHEN_WO,
                SEVEN_THUNDERS, HEAVEN_FIRE_JUDGMENT, QIANJIE_YICHENG, IMER, WANWU_XIUMIAN,
                XUKONG_WANCANG, WANGSHI_DE_KUQIU, EDEN_STAR, DIZANG_YUHUN, WANGSHI_DE_SHEYING,
                YUDUCHEN, WANGSHI_DE_HUANMENG, HEIYUAN_BAIHUA,
                // 事件饰品：19 个 event_* 变体共用这一个宿主，不与任何进化链相邻
                EVENT_CHARM);
    }
}
