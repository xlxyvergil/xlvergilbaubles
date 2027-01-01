package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvlib.modding.LibItem;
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
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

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
    public static final RegistryObject<Item> FLAME_MOTH =
            ITEMS.register("flame_moth", () -> new WeaponModItem(new Item.Properties().stacksTo(1)));

    /** 神之键宿主（槽组 xlvergilbaubles:divine_key）。 */
    public static final RegistryObject<Item> DIVINE_KEY =
            ITEMS.register("divine_key", () -> new WeaponModItem(new Item.Properties().stacksTo(1)));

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
    public static final RegistryObject<Item> COLLAPSE_CRYSTAL =
            ITEMS.register("collapse_crystal", () -> new CollapseCrystal(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    /** 空白刻印：普通道具，无任务数据，不能安装或计数；与主条件记录一起参与祭坛合成。 */
    public static final RegistryObject<Item> BLANK_INSCRIPTION =
            ITEMS.register("blank_inscription", () -> new LibItem(new Item.Properties().rarity(Rarity.COMMON)));

    /**
     * 记录残片（{@code xlvergilbaubles:record_fragment}）：往事件改装件上盖事件条件的消耗品。
     *
     * <p>一件物品承载全部残片，具体是哪种由栈 NBT 的 {@code xlvb_fragment} 决定，
     * 表见 {@code RecordFragmentTable}；在祭坛上以事件计数改装件为核心铭刻，配方见
     * {@code altar_inscribe_*.json}。</p>
     *
     * <p><b>不进 {@link #orderedHosts()}：</b>它不是变体宿主，没有 {@code weapon_mods} 定义，
     * 混进去会让变体工具链去查一个不存在的变体。</p>
     */
    public static final RegistryObject<Item> RECORD_FRAGMENT =
            ITEMS.register("record_fragment",
                    () -> new RecordFragment(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)));

    /**
     * 事件记录宿主（槽组 xlvergilbaubles:event_record）；事件卡可交易，保留火焰抗性。
     *
     * <p>注册位置刻意放在 {@link #RECORD_FRAGMENT} 之后：创造页统一按物品注册顺序排序，
     * 这样主条件记录自然排在记录残片之后、祭坛设计图之前。</p>
     */
    public static final RegistryObject<Item> EVENT_RECORD =
            ITEMS.register("event_record", () -> new WeaponModItem(new Item.Properties().stacksTo(1).fireResistant()));

    // ---------------------------------------------------------------- 工具类（非改装件）

    /**
     * 祭坛设计图：祭坛多方块结构的扳机道具。
     *
     * <p>右键祭坛或它的任意一个基座：结构完整就<b>成型</b>（信标 + 4 层金字塔 + 12 座基座 +
     * 核心，成型判定见 {@link com.xlxyvergil.xlvergilbaubles.altar.multiblock.AltarMultiBlock}），已成型则解散。
     * 潜行右键单独开关 12 格基座虚影，方便摆结构时反复看。不消耗、可堆叠 1 张。</p>
     *
     * <p><b>不写进 {@link #orderedHosts()}：</b>它不是变体宿主，混进去会让变体工具链
     * 去查不存在的 {@code weapon_mods} 定义。</p>
     */
    public static final RegistryObject<Item> ALTAR_BLUEPRINT =
            ITEMS.register("altar_blueprint",
                    () -> new AltarBlueprintItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    private XlItems() {
    }

    /** 挂 mod 总线（DeferredRegister 必须挂在 mod 事件总线上，不能挂 forge 总线）。 */
    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    /**
     * 按「先 tcc_3rd 后 tcc_tdk、组内按 WBS §1.2 系列顺序」列出全部宿主物品
     * （26 个神之键 + 排在末尾的第 27 个事件改装件）。
     *
     * <p>创造页与客户端模型谓词都按这个顺序消费；改变顺序会直接改变创造页排版。</p>
     */
    public static List<RegistryObject<Item>> orderedHosts() {
        return List.of(FLAME_MOTH, DIVINE_KEY, EVENT_RECORD);
    }
}
