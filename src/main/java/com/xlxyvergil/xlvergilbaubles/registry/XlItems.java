package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.AltarBlueprintItem;
import com.xlxyvergil.xlvergilbaubles.items.Aponia;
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
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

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

    public static final RegistryObject<Item> XIORA =
            ITEMS.register("xiora", () -> new Xiora(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SUMMER_BEACH =
            // ：旧 SummerBeach / BrahmaBeasts / Salvation 三个类都带，三档共用本 id，不能丢
            ITEMS.register("summer_beach", () -> new SummerBeach(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> GRISEO =
            ITEMS.register("griseo", () -> new Griseo(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> KALPAS =
            ITEMS.register("kalpas", () -> new Kalpas(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> SU =
            ITEMS.register("su", () -> new Su(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> VILL_V =
            ITEMS.register("vill_v", () -> new VillV(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> APONIA =
            ITEMS.register("aponia", () -> new Aponia(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> EDEN =
            ITEMS.register("eden", () -> new Eden(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> KOSMA =
            ITEMS.register("kosma", () -> new Kosma(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> MEBIUS =
            ITEMS.register("mebius", () -> new Mebius(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> HUA =
            ITEMS.register("hua", () -> new Hua(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> PADO_PHILIPIS =
            ITEMS.register("pado_philipis", () -> new PadoPhilipis(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ZHEN_WO =
            ITEMS.register("zhen_wo", () -> new ZhenWo(new Item.Properties().stacksTo(1)));

    // ---------------------------------------------------------------- tcc_tdk 的 13 个宿主物品

    public static final RegistryObject<Item> SEVEN_THUNDERS =
            ITEMS.register("seven_thunders", () -> new SevenThunders(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> HEAVEN_FIRE_JUDGMENT =
            ITEMS.register("heaven_fire_judgment",
                    () -> new HeavenFireJudgment(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> QIANJIE_YICHENG =
            ITEMS.register("qianjie_yicheng", () -> new QianjieYicheng(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> IMER =
            ITEMS.register("imer", () -> new Imer(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> WANWU_XIUMIAN =
            ITEMS.register("wanwu_xiumian", () -> new WanwuXiumian(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> XUKONG_WANCANG =
            ITEMS.register("xukong_wancang", () -> new XukongWancang(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> WANGSHI_DE_KUQIU =
            ITEMS.register("wangshi_de_kuqiu", () -> new WangshiDeKuqiu(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> EDEN_STAR =
            ITEMS.register("eden_star", () -> new EdenStar(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> DIZANG_YUHUN =
            ITEMS.register("dizang_yuhun", () -> new DizangYuhun(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> WANGSHI_DE_SHEYING =
            ITEMS.register("wangshi_de_sheying",
                    () -> new WangshiDeSheying(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> YUDUCHEN =
            ITEMS.register("yuduchen", () -> new Yuduchen(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> WANGSHI_DE_HUANMENG =
            ITEMS.register("wangshi_de_huanmeng",
                    () -> new WangshiDeHuanmeng(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> HEIYUAN_BAIHUA =
            ITEMS.register("heiyuan_baihua", () -> new HeiyuanBaihua(new Item.Properties().stacksTo(1)));

    // ---------------------------------------------------------------- 事件饰品（tcc_event）

    /**
     * 事件饰品 {@code xlvergilbaubles:event_charm}（第 27 个变体宿主）。
     *
     * <p>一件物品承载 8 个 {@code event_*} 变体，泰辛工作台商店出货。与 26 个神之键不同，
     * 它<b>不绑定玩家</b>（可交易/搬运），stack 上限 1（计数写在 NBT 上，堆叠会互相覆盖）。</p>
     *
     * <p>必须进 {@link #orderedHosts()}：客户端 {@code tcclib:variant} 模型谓词按那个列表遍历，
     * 漏掉就会出现「8 个变体全用同一张贴图」。</p>
     */
    public static final RegistryObject<Item> EVENT_CHARM =
            ITEMS.register("event_charm", () -> new EventCharm(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> EVENT_KILL_BLANK = registerEventBlank("event_kill");
    public static final RegistryObject<Item> EVENT_GUNKILL_BLANK = registerEventBlank("event_gunkill");
    public static final RegistryObject<Item> EVENT_HEADSHOT_BLANK = registerEventBlank("event_headshot");
    public static final RegistryObject<Item> EVENT_DIMENSION_VISIT_BLANK = registerEventBlank("event_dimension_visit");

    private static RegistryObject<Item> registerEventBlank(String variant) {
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
    public static final RegistryObject<Item> COLLAPSE_CRYSTAL =
            ITEMS.register("collapse_crystal", () -> new CollapseCrystal(new Item.Properties().stacksTo(1)));

    // ---------------------------------------------------------------- 工具类（非饰品）

    /**
     * 祭坛设计图：祭坛多方块结构的扳机道具。
     *
     * <p>右键祭坛或它的任意一个基座：结构完整就<b>成型</b>（信标 + 4 层金字塔 + 12 座基座 +
     * 核心，成型判定见 {@link com.xlxyvergil.xlvergilbaubles.altar.multiblock.AltarMultiBlock}），已成型则解散。
     * 潜行右键单独开关 12 格基座虚影，方便摆结构时反复看。不消耗、可堆叠 1 张。</p>
     *
     * <p><b>不写进 {@link #orderedHosts()}：</b>它不是变体宿主，混进去会让变体工具链
     * 去查不存在的 {@code curio_variants} 定义。</p>
     */
    public static final RegistryObject<Item> ALTAR_BLUEPRINT =
            ITEMS.register("altar_blueprint",
                    () -> new AltarBlueprintItem(new Item.Properties().stacksTo(1)));


    /**
     * 记录残片（{@code xlvergilbaubles:record_fragment}）：往事件饰品上盖事件条件的消耗品。
     *
     * <p>一件物品承载全部残片，具体是哪种由栈 NBT 的 {@code xlvb_fragment} 决定，
     * 表见 {@code RecordFragmentTable}；在祭坛上以事件计数改装件为核心铭刻，配方见
     * {@code altar_inscribe_*.json}。</p>
     *
     * <p><b>不进 {@link #orderedHosts()}：</b>它不是变体宿主，没有 {@code curio_variants} 定义，
     * 混进去会让变体工具链去查一个不存在的变体。</p>
     */
    public static final RegistryObject<Item> RECORD_FRAGMENT =
            ITEMS.register("record_fragment",
                    () -> new RecordFragment(new Item.Properties().stacksTo(16)));

    private XlItems() {
    }

    /** 挂 mod 总线（DeferredRegister 必须挂在 mod 事件总线上，不能挂 forge 总线）。 */
    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    /**
     * 按「先 tcc_3rd 后 tcc_tdk、组内按 WBS §1.2 系列顺序」列出全部宿主物品
     * （26 个神之键 + 排在末尾的第 27 个事件饰品）。
     *
     * <p>创造页与客户端模型谓词都按这个顺序消费；改变顺序会直接改变创造页排版。</p>
     */
    public static List<RegistryObject<Item>> orderedHosts() {
        return List.of(
                XIORA, SUMMER_BEACH, GRISEO, KALPAS, SU, VILL_V, APONIA, EDEN, KOSMA, MEBIUS, HUA,
                PADO_PHILIPIS, ZHEN_WO,
                SEVEN_THUNDERS, HEAVEN_FIRE_JUDGMENT, QIANJIE_YICHENG, IMER, WANWU_XIUMIAN,
                XUKONG_WANCANG, WANGSHI_DE_KUQIU, EDEN_STAR, DIZANG_YUHUN, WANGSHI_DE_SHEYING,
                YUDUCHEN, WANGSHI_DE_HUANMENG, HEIYUAN_BAIHUA,
                // 事件饰品单独一组（既不属于 tcc_3rd 也不属于 tcc_tdk）
                EVENT_CHARM);
    }
}
