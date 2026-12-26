package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.tcclib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.tcclib.util.TabFillingRegistry;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.Aponia;
import com.xlxyvergil.xlvergilbaubles.items.DizangYuhun;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import com.xlxyvergil.xlvergilbaubles.items.EdenStar;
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
import com.xlxyvergil.xlvergilbaubles.items.Yuduchen;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * 本模组唯一的创造页（{@code xlvergilbaubles:main}）。
 *
 * <p><b>为什么不在 {@code displayItems} 里直接 {@code accept}：</b>创造页的条目是「带变体 NBT 的
 * stack」，而变体定义来自数据包，可能晚于创造页构建；tcclib 的 {@code TabFillingRegistry} 用的是
 * {@code Supplier}，每次页面重开都重新求值，数据包重载后自动生效。</p>
 *
 * <p><b>排序为什么自己按变体 id 列表排：</b>{@code ItemVariantStacks.build} 的顺序跟随
 * {@code ItemVariantDatapackSource.bySeries}，那是「按变体 id 字典序」，会把进化后的变体排到前置件前面
 * （例如 {@code island_boom_raven} &lt; {@code raven} &lt; {@code xiora}）。契约要求
 * 「先 series、组内按进化链顺序」，所以这里按显式的变体 id 列表逐条 {@code ItemVariantStacks.of} 造栈。</p>
 */
public final class XlCreativeTab {

    /** 创造页注册器。 */
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Xlvergilbaubles.MODID);

    /** 创造页 id：{@code xlvergilbaubles:main}。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN =
            TABS.register("main", XlCreativeTab::buildTab);

    private XlCreativeTab() {
    }

    /** 挂 mod 总线；填充注册要等物品注册完成（common setup）后再做。 */
    public static void register(IEventBus modBus) {
        TABS.register(modBus);
        modBus.addListener(XlCreativeTab::onCommonSetup);
    }

    /** 创造页的 key，供 {@link TabFillingRegistry} 与调试查询共用。 */
    public static ResourceKey<CreativeModeTab> key() {
        return ResourceKey.create(Registries.CREATIVE_MODE_TAB, Xlvergilbaubles.id("main"));
    }

    private static CreativeModeTab buildTab() {
        return CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.xlvergilbaubles.main"))
                .icon(XlCreativeTab::tabIcon)
                // 条目统一由 TabFillingRegistry 在 BuildCreativeModeTabContentsEvent 里追加
                .displayItems((parameters, output) -> {
                })
                .build();
    }

    private static ItemStack tabIcon() {
        ItemStack stack = ItemVariantStacks.of(XlItems.XIORA.get(), fullVariantId("xiora"));
        return stack.isEmpty() ? new ItemStack(XlItems.XIORA.get()) : stack;
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        // 物品此时已注册（DeferredHolder#get 可用）；enqueueWork 避免在并行阶段改静态表
        event.enqueueWork(XlCreativeTab::fillMainTab);
    }

    /**
     * 按「先 series（tcc_3rd 13 个 → tcc_tdk 13 个），组内按进化链顺序」注册填充供应商。
     *
     * <p>{@code TabFillingRegistry} 按注册顺序追加供应商，所以这个方法的调用顺序就是页面顺序。</p>
     */
    private static void fillMainTab() {
        for (SeriesFill fill : SERIES_FILLS) {
            TabFillingRegistry.register(key(), () -> buildSeriesStacks(fill));
        }
        // 崩坏结晶排在 26 个系列之后：它是消耗品，不属于任何一个系列链。同样走供应商，
        // 这样 /reload 后条目不会消失（TabFillingRegistry 每次页面重开重新求值）。
        // 干净栈（无 NBT）：创造页给的是没记录过任何素材的初始形态。
        TabFillingRegistry.register(key(),
                () -> List.of(new ItemStack(XlItems.COLLAPSE_CRYSTAL.get())));
        // 祭坛与基座（阶段 2 的合成核心）：两个方块物品，不是变体宿主，单独一格干净栈。
        // 放在工作台前面，与「祭坛 → 商店」的使用顺序一致。
        TabFillingRegistry.register(key(),
                () -> List.of(new ItemStack(XlBlocks.ALTAR_ITEM.get()),
                        new ItemStack(XlBlocks.PEDESTAL_ITEM.get())));
        // 泰辛工作台（counting_bench）：阶段 3 的商店入口。方块物品不是变体宿主，
        // 单独一格干净栈。
        TabFillingRegistry.register(key(),
                () -> List.of(new ItemStack(XlBlocks.COUNTING_BENCH_ITEM.get())));
        TabFillingRegistry.register(key(), () -> List.of(new ItemStack(XlItems.EVENT_KILL_BLANK.get()),
                new ItemStack(XlItems.EVENT_GUNKILL_BLANK.get()), new ItemStack(XlItems.EVENT_HEADSHOT_BLANK.get()),
                new ItemStack(XlItems.EVENT_DIMENSION_VISIT_BLANK.get())));
        // 记录残片：一件物品 + NBT 区分种类，逐片列一格，排在祭坛设计图之前。
        // 清单来自数据包（record_fragments/），加一片就多一格 —— 因此走供应商而不是静态列表，
        // /reload 后新增的残片立刻出现在创造页。
        TabFillingRegistry.register(key(),
                () -> com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry.all().stream()
                        .map(fragment -> com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry
                                .stack(fragment.id()))
                        .filter(stack -> !stack.isEmpty())
                        .toList());
        // 祭坛设计图与手册：工具类物品，排在所有方块之后（与 1.20.1 的排版一致）。
        // 手册用 Patchouli 的通用物品，书 id 走数据组件；软检测：没装 Patchouli 时整条都不执行，
        // 也就不会触发那个类的加载。干净栈（无状态）：开关记在祭坛上，设计图本身不带状态。
        TabFillingRegistry.register(key(), () -> {
            List<ItemStack> items = new ArrayList<>();
            items.add(new ItemStack(XlItems.ALTAR_BLUEPRINT.get()));
            if (net.neoforged.fml.ModList.get().isLoaded("patchouli")) {
                items.add(vazkii.patchouli.common.item.ItemModBook.forBook(Xlvergilbaubles.id("altar_guide")));
            }
            return items;
        });
    }

    private static List<ItemStack> buildSeriesStacks(SeriesFill fill) {
        Item item = fill.item().get();
        List<ItemStack> stacks = new ArrayList<>(fill.variantIds().size());
        for (String variantId : fill.variantIds()) {
            ResourceLocation fullId = fullVariantId(variantId);
            // 事件饰品：创造页只列「商店在售」的底货（shopPrice > 0）。
            // 具体条件（目标 / 枪械 / 维度 / 距离 / 高度 / 生命 / 效果）改用记录残片在祭坛上铭刻，
            // 不再为每一种条件各占创造页一格；下架变体仍留在数据包里供旧存档与配方门槛引用。
            if (item instanceof com.xlxyvergil.xlvergilbaubles.items.EventCharm
                    && com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition.shopPriceOf(fullId) <= 0) {
                continue;
            }
            ItemStack stack = ItemVariantStacks.of(item, fullId);
            if (!stack.isEmpty()) {
                // 事件饰品：创造页拿到的也要带出厂限定，与商店货一致（否则创造拿的件
                // 没有 eventCond，祭坛门槛匹配会判不满足）。
                if (item instanceof com.xlxyvergil.xlvergilbaubles.items.EventCharm) {
                    net.minecraft.nbt.CompoundTag cond =
                            com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition.factoryCondNbt(fullId);
                    if (!cond.isEmpty()) {
                        com.xlxyvergil.tcclib.util.ItemNbtHelper.updateTag(stack, tag ->
                                tag.put(com.xlxyvergil.xlvergilbaubles.event.XlEventWitness.TAG_EVENT_COND, cond.copy()));
                    }
                    var event = com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition.of(fullId);
                    if (event == null || !com.xlxyvergil.xlvergilbaubles.items.EventRecordBlank.isReady(fullId, event, stack)) {
                        continue;
                    }
                }
                stacks.add(stack);
            }
        }
        return stacks;
    }

    private static ResourceLocation fullVariantId(String path) {
        return Xlvergilbaubles.id(path);
    }

    /** 一个系列：宿主物品 + 变体 id（严格按进化链顺序排列）。 */
    private record SeriesFill(DeferredHolder<Item, Item> item, String series, List<String> variantIds) {
    }

    /** WBS §1.2 的 26 条系列链；顺序 = 创造页排版顺序。 */
    private static final List<SeriesFill> SERIES_FILLS = List.of(
            // ---------------------------------------------------------- tcc_3rd
            new SeriesFill(XlItems.XIORA, Xiora.SERIES,
                    List.of("xiora", "raven", "island_boom_raven")),
            new SeriesFill(XlItems.SUMMER_BEACH, SummerBeach.SERIES,
                    List.of("summer_beach", "brahma_beasts", "salvation")),
            new SeriesFill(XlItems.GRISEO, Griseo.SERIES,
                    List.of("griseo", "huishi_zhijuan", "fanxing")),
            new SeriesFill(XlItems.KALPAS, Kalpas.SERIES,
                    List.of("kalpas", "huajie_zhiyan", "aomie")),
            new SeriesFill(XlItems.SU, Su.SERIES,
                    List.of("su", "juezhe", "tianhui")),
            new SeriesFill(XlItems.VILL_V, VillV.SERIES,
                    List.of("vill_v", "yuxi_zhixia", "luoxuan")),
            new SeriesFill(XlItems.APONIA, Aponia.SERIES,
                    List.of("aponia", "shenzui_zhijian", "jielv")),
            new SeriesFill(XlItems.EDEN, Eden.SERIES,
                    List.of("eden", "cuiyao_zhi_ge", "huangjin")),
            new SeriesFill(XlItems.KOSMA, Kosma.SERIES,
                    List.of("kosma", "liming_zhi_shao", "xuguang")),
            new SeriesFill(XlItems.MEBIUS, Mebius.SERIES,
                    List.of("mebius", "shijie_zhi_she", "wuxian")),
            new SeriesFill(XlItems.HUA, Hua.SERIES,
                    List.of("hua", "duchen_zhi_yu", "fusheng")),
            new SeriesFill(XlItems.PADO_PHILIPIS, PadoPhilipis.SERIES,
                    List.of("pado_philipis", "lueji_zhi_shou", "kongmeng")),
            new SeriesFill(XlItems.ZHEN_WO, ZhenWo.SERIES,
                    List.of("zhen_wo")),
            // ---------------------------------------------------------- tcc_tdk
            new SeriesFill(XlItems.SEVEN_THUNDERS, SevenThunders.SERIES,
                    List.of("seven_thunders", "seven_thunders_thunder_seen", "judgement_key")),
            new SeriesFill(XlItems.HEAVEN_FIRE_JUDGMENT, HeavenFireJudgment.SERIES,
                    List.of("heaven_fire_judgment", "heaven_fire_apocalypse",
                            "heaven_fire_apocalypse_endless")),
            new SeriesFill(XlItems.QIANJIE_YICHENG, QianjieYicheng.SERIES,
                    List.of("qianjie_yicheng", "yongjie_zhijian", "shijie_fanyan")),
            new SeriesFill(XlItems.IMER, Imer.SERIES,
                    List.of("imer", "dominance_key", "meta_morph")),
            new SeriesFill(XlItems.WANWU_XIUMIAN, WanwuXiumian.SERIES,
                    List.of("wanwu_xiumian", "tingzhi_zhijian", "yinguo_zhuanlun")),
            new SeriesFill(XlItems.XUKONG_WANCANG, XukongWancang.SERIES,
                    List.of("xukong_wancang", "qishi_zhijian", "xukong_wancang_yzth")),
            new SeriesFill(XlItems.WANGSHI_DE_KUQIU, WangshiDeKuqiu.SERIES,
                    List.of("wangshi_de_kuqiu", "wangshi_de_kuqiu_mingzhiqi", "shenen_jiejie")),
            new SeriesFill(XlItems.EDEN_STAR, EdenStar.SERIES,
                    List.of("eden_star", "tuntian_zhijian", "qidian_chonggou")),
            new SeriesFill(XlItems.DIZANG_YUHUN, DizangYuhun.SERIES,
                    List.of("dizang_yuhun", "qinshi_zhijian", "yuhun_shixian")),
            new SeriesFill(XlItems.WANGSHI_DE_SHEYING, WangshiDeSheying.SERIES,
                    List.of("wangshi_de_sheying", "si_zhi_yi", "shesha")),
            new SeriesFill(XlItems.YUDUCHEN, Yuduchen.SERIES,
                    List.of("yuduchen", "fanchen_nandu", "bushi_shiwu")),
            new SeriesFill(XlItems.WANGSHI_DE_HUANMENG, WangshiDeHuanmeng.SERIES,
                    List.of("wangshi_de_huanmeng", "ye_zhi_tong", "la_zhi_yan")),
            new SeriesFill(XlItems.HEIYUAN_BAIHUA, HeiyuanBaihua.SERIES,
                    List.of("heiyuan_baihua")),
            // ---------------------------------------------------------- event（62 个变体共用一件物品）
            // 19 个通用 + 43 个出厂限定（8 枪型 gunkill/headshot、维度×枪型、目标/数值特化）。
            // 这里只是「候选清单」：真正进创造页的只有 shopPrice > 0 的底货（见 buildSeriesStacks），
            // 下架变体仍留在清单里，数据包把价格改回正数时无需改代码就能重新上架。
            new SeriesFill(XlItems.EVENT_CHARM, "event",
                    List.of("event_gunkill", "event_kill", "event_kill_undead",
                            "event_kill_arthropod", "event_kill_illager", "event_headshot",
                            "event_raid", "event_fishing", "event_kill_wither",
                            "event_kill_ender_dragon", "event_survival_time",
                            "event_fish_eaten", "event_mine", "event_craft", "event_trade",
                            "event_breed", "event_kill_taller", "event_kill_shorter",
                            "event_dimension_visit",
                            // 枪型限定：gunkill / headshot 各 8 种
                            "event_gunkill_pistol", "event_gunkill_rifle", "event_gunkill_dmr",
                            "event_gunkill_smg", "event_gunkill_rpg", "event_gunkill_mg",
                            "event_gunkill_sniper", "event_gunkill_shotgun",
                            "event_headshot_pistol", "event_headshot_rifle", "event_headshot_dmr",
                            "event_headshot_smg", "event_headshot_rpg", "event_headshot_mg",
                            "event_headshot_sniper", "event_headshot_shotgun",
                            // 维度×枪型
                            "event_gunkill_overworld_pistol", "event_gunkill_overworld_shotgun",
                            "event_gunkill_overworld_sniper", "event_gunkill_the_nether_pistol",
                            "event_gunkill_the_nether_sniper",
                            // 目标/数值特化
                            "event_gunkill_wither", "event_gunkill_pistol_dragon",
                            "event_gunkill_pistol_dragon_high", "event_gunkill_pistol_wither_skeleton",
                            "event_gunkill_rifle_wither", "event_gunkill_rifle_undead",
                            "event_gunkill_heavy_dragon", "event_gunkill_heavy_wither",
                            "event_gunkill_shotgun_dragon", "event_gunkill_sniper_dragon",
                            "event_gunkill_sniper_dragon_far", "event_gunkill_sniper_dragon_hidden",
                            "event_headshot_sniper_hidden",
                            // kill 维度/目标
                            "event_kill_overworld", "event_kill_the_nether", "event_kill_the_end",
                            "event_kill_zombie", "event_kill_zombie_villager",
                            // 维度到访限定
                            "event_dimension_visit_the_nether", "event_dimension_visit_the_end",
                            // 数值条件特化
                            "event_kill_wither_healthy", "event_kill_ender_dragon_weak")));
}
