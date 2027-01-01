package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvlib.modding.LibItem;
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
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.List;

/**
 * 26 个变体改装件的物品注册表。
 *
 * <p><b>为什么每个 id 只有一个物品：</b>旧工程的 74 个物品 id 收拢成 26 个「系列宿主物品」，
 * T1/T2/T3 三档共用同一个物品，差异全部由物品 NBT（{@code xlcc_variant} 等）加数据包定义
 * （{@code data/xlvergilbaubles/weapon_mods/}）承载。物品 id 取该链 T1 的旧 id，
 * 保证旧存档里的物品 id 仍可对应（变体 id 也沿用旧 id 全集）。</p>
 *
 * <p><b>Properties 里不写稀有度：</b>稀有度由变体定义的 {@code rarity} 字段决定
 * （{@code WeaponModItem#getRarity} 走 {@code LibRarities}），写死会盖掉 T2/T3。</p>
 */
public final class XlItems {

    /** 物品注册器；ModID 写死在 {@link Xlvergilbaubles#MODID}，禁止出现别的命名空间。 */
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, Xlvergilbaubles.MODID);

    // ---------------------------------------------------------------- 三个槽组宿主物品（与槽组完整 ID 相同）

    /** 逐火之蛾宿主（槽组 xlvergilbaubles:flame_moth）；具体变体由完整定义 ID 区分。 */
    public static final DeferredHolder<Item, Item> FLAME_MOTH =
            ITEMS.register("flame_moth", () -> new WeaponModItem(new Item.Properties().stacksTo(1)));

    /** 神之键宿主（槽组 xlvergilbaubles:divine_key）。 */
    public static final DeferredHolder<Item, Item> DIVINE_KEY =
            ITEMS.register("divine_key", () -> new WeaponModItem(new Item.Properties().stacksTo(1)));

    /**
     * 记录残片：一件物品承载全部残片，具体是哪一片写在自定义 NBT 的 {@code xlvb_fragment} 上。
     *
     * <p><b>stack 上限 16：</b>残片与变体宿主不同 —— 它们没有逐件进度，同一种残片本质上是
     * 可叠加的消耗品；上限取 16 而不是 64，是为了让商店按「单片 6 碎片」卖货时仍显得稀有，
     * 同时不会因为玩家一次买 8 片就散成 8 个格子。</p>
     *
     * <p><b>不写进 {@link #orderedHosts()}：</b>它不是变体宿主（没有 {@code weapon_mods}
     * 定义），混进去会让创造页填充与客户端变体谓词去查不存在的变体。创造页由
     * {@link XlCreativeTab} 按数据包里的残片表逐片追加。</p>
     */
    public static final DeferredHolder<Item, Item> RECORD_FRAGMENT =
            ITEMS.register("record_fragment",
                    () -> new RecordFragment(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)));

    /** 空白刻印：普通道具，无任务数据，不能安装或计数；与主条件记录一起参与祭坛合成。 */
    public static final DeferredHolder<Item, Item> BLANK_INSCRIPTION =
            ITEMS.register("blank_inscription", () -> new LibItem(new Item.Properties().rarity(Rarity.COMMON)));

    // ---------------------------------------------------------------- 消耗品（不是变体宿主）

    /**
     * 崩坏结晶（合成终章改装件的钥匙）。
     *
     * <p><b>刻意不写进 {@link #orderedHosts()}：</b>那个列表是「26 个变体宿主」，创造页填充、
     * 客户端变体谓词、JEI 子类型解释器都按它遍历；结晶没有变体定义，混进去会让变体工具链
     * 去查一个不存在的变体。</p>
     *
     * <p>stack 上限 1：结晶体本身带 NBT 进度，堆叠会互相覆盖。稀有度声明为稀有，仅用于
     * 统一 tooltip 与排序；「是否集满」等状态仍由 NBT 表达，不写入稀有度。</p>
     */
    public static final DeferredHolder<Item, Item> COLLAPSE_CRYSTAL =
            ITEMS.register("collapse_crystal", () -> new CollapseCrystal(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    // ---------------------------------------------------------------- 祭坛设计图（工具，不是变体宿主）

    /**
     * 祭坛设计图（旧工程 {@code tcc:altar_blueprint}）。
     *
     * <p>右键结构核心格：模板比对通过就把整座祭坛换成多方块结构，成型后再点一次解散。
     * 规则见 {@link AltarBlueprintItem}。</p>
     *
     * <p><b>不写进 {@link #orderedHosts()}：</b>它不是变体宿主（没有 {@code weapon_mods}
     * 定义），混进去会让创造页填充与客户端变体谓词去查不存在的变体。创造页由
     * {@link XlCreativeTab} 单独追加。</p>
     */
    public static final DeferredHolder<Item, Item> ALTAR_BLUEPRINT =
            ITEMS.register("altar_blueprint",
                    () -> new AltarBlueprintItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    // ---------------------------------------------------------------- 记录残片（消耗品，不是变体宿主）

    /**
     * 事件记录宿主（槽组 xlvergilbaubles:event_record）；事件卡可交易，保留火焰抗性。
     *
     * <p>注册位置刻意放在 {@link #RECORD_FRAGMENT} 之后：创造页统一按物品注册顺序排序，
     * 这样主条件记录自然排在记录残片之后。</p>
     */
    public static final DeferredHolder<Item, Item> EVENT_RECORD =
            ITEMS.register("event_record", () -> new WeaponModItem(new Item.Properties().stacksTo(1).fireResistant()));

    private XlItems() {
    }

    /** 挂 mod 总线（DeferredRegister 必须挂在 mod 事件总线上，不能挂 forge 总线）。 */
    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    /**
     * 按「先 tcc_3rd 后 tcc_tdk、组内按 WBS §1.2 系列顺序」列出全部 26 个宿主物品，
     * 末尾单独一组追加事件改装件。
     *
     * <p>创造页与客户端模型谓词都按这个顺序消费；改变顺序会直接改变创造页排版。</p>
     */
    public static List<DeferredHolder<Item, Item>> orderedHosts() {
        return List.of(FLAME_MOTH, DIVINE_KEY, EVENT_RECORD);
    }
}
