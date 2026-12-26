package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.tcclib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.tcclib.util.TabFillingRegistry;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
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
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.Comparator;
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
    public static final RegistryObject<CreativeModeTab> MAIN =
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
        ItemStack stack = ItemVariantStacks.of(XlItems.XIORA.get(), Xlvergilbaubles.id("xiora"));
        return stack.isEmpty() ? new ItemStack(XlItems.XIORA.get()) : stack;
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        // 物品此时已注册（RegistryObject#get 可用）；enqueueWork 避免在并行阶段改静态表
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
        // 祭坛与基座：方块类物品，不是变体宿主，直接给干净栈。
        TabFillingRegistry.register(key(),
                () -> List.of(new ItemStack(XlBlocks.ALTAR.get()),
                        new ItemStack(XlBlocks.PEDESTAL.get())));
        // 泰辛工作台：方块类物品，同样给干净栈（放在基座之后）。
        TabFillingRegistry.register(key(),
                () -> List.of(new ItemStack(XlBlocks.COUNTING_BENCH_ITEM.get())));
        TabFillingRegistry.register(key(), () -> List.of(new ItemStack(XlItems.EVENT_KILL_BLANK.get()),
                new ItemStack(XlItems.EVENT_GUNKILL_BLANK.get()), new ItemStack(XlItems.EVENT_HEADSHOT_BLANK.get()),
                new ItemStack(XlItems.EVENT_DIMENSION_VISIT_BLANK.get())));
        // 记录残片：一件物品 + NBT 区分种类，逐片列一格，排在祭坛设计图之前。
        // 清单来自数据包（record_fragments/），加一片就多一格。
        TabFillingRegistry.register(key(),
                () -> com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry.all().stream()
                        .map(fragment -> com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry
                                .stack(fragment.id()))
                        .toList());
        // 祭坛设计图：工具类物品，排在所有方块之后。
        TabFillingRegistry.register(key(),
                (() -> {
            java.util.List<net.minecraft.world.item.ItemStack> list = new java.util.ArrayList<>();
            list.add(new net.minecraft.world.item.ItemStack(XlItems.ALTAR_BLUEPRINT.get()));
            // 手册用 Patchouli 的通用物品，书 id 走 NBT（ItemModBook.forBook）。
            // 软检测：没装 Patchouli 时整条都不执行，也就不会触发那个类的加载。
            if (net.minecraftforge.fml.ModList.get().isLoaded("patchouli")) {
                list.add(vazkii.patchouli.common.item.ItemModBook.forBook(
                        new net.minecraft.resources.ResourceLocation(
                                com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles.MODID, "altar_guide")));
            }
            return list;
        }));
    }

    /**
     * 一个系列：宿主物品 + 系列名。
     *
     * <p>变体清单<b>不写死</b>，运行时从 tcclib 的 {@code ItemVariantDatapackSource} 按系列读 ——
     * 数据包里加一个新变体，创造页自动多一格，不用回来改这里。</p>
     */
    private record SeriesFill(RegistryObject<Item> item, String series) {
    }

    /**
     * 按系列取变体并造栈。
     *
     * <p><b>排序</b>：{@code ItemVariantDatapackSource} 给的是变体 id 字典序，那会把进化后的件排到
     * 前置件前面（例如 {@code raven} 排在 {@code xiora} 之前）。进化链顺序实际编码在
     * {@code modelPredicateValue} 上（1/2/3），所以按它升序排；同值时退回 id 字典序保证稳定。</p>
     *
     * <p><b>过滤</b>：同一个系列理论上只属于一个宿主物品，但数据包是用户可改的，加一道
     * {@code icon == 本物品} 的校验，防止某个变体写错 {@code icon} 后串到别的系列上。</p>
     */
    private static List<ItemStack> buildSeriesStacks(SeriesFill fill) {
        Item item = fill.item().get();
        ResourceLocation hostId = ForgeRegistries.ITEMS.getKey(item);
        if (hostId == null) {
            return List.of();
        }

        List<ItemVariantDefinition> defs = new ArrayList<>();
        for (ItemVariantDefinition def : ItemVariantDatapackSource.bySeries(fill.series())) {
            if (!hostId.equals(def.icon())) {
                continue;
            }
            // 事件饰品：创造页只列「商店在售」的底货（shopPrice > 0）。
            // 具体条件（目标 / 枪械 / 维度 / 距离 / 高度 / 生命 / 效果）改用记录残片在祭坛上铭刻，
            // 不再为每一种条件各占创造页一格；下架变体仍留在数据包里供旧存档与配方门槛引用。
            if (item instanceof com.xlxyvergil.xlvergilbaubles.items.EventCharm
                    && com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition
                            .shopPriceOf(def.id()) <= 0) {
                continue;
            }
            defs.add(def);
        }
        defs.sort(Comparator
                .comparingDouble(ItemVariantDefinition::modelPredicateValue)
                .thenComparing(def -> def.id().toString()));

        List<ItemStack> stacks = new ArrayList<>(defs.size());
        for (ItemVariantDefinition def : defs) {
            ItemStack stack = ItemVariantStacks.of(item, def.id());
            if (!stack.isEmpty()) {
                // 事件饰品：创造页拿到的也要带出厂限定，与商店货一致（否则创造拿的件
                // 没有 eventCond，祭坛门槛匹配会判不满足）。
                if (item instanceof com.xlxyvergil.xlvergilbaubles.items.EventCharm) {
                    net.minecraft.nbt.CompoundTag cond =
                            com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition.factoryCondNbt(def.id());
                    if (!cond.isEmpty()) {
                        com.xlxyvergil.tcclib.util.ItemNbtHelper.updateTag(stack, tag ->
                                tag.put(com.xlxyvergil.xlvergilbaubles.event.XlEventWitness.TAG_EVENT_COND, cond.copy()));
                    }
                    var event = com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition.of(def.id());
                    if (event == null || !com.xlxyvergil.xlvergilbaubles.items.EventRecordBlank.isReady(def.id(), event, stack)) {
                        continue;
                    }
                }
                stacks.add(stack);
            }
        }
        return stacks;
    }

    /** WBS §1.2 的 26 条系列链；顺序 = 创造页排版顺序。 */
    private static final List<SeriesFill> SERIES_FILLS = List.of(
            // ---------------------------------------------------------- tcc_3rd
            new SeriesFill(XlItems.XIORA, Xiora.SERIES),
            new SeriesFill(XlItems.SUMMER_BEACH, SummerBeach.SERIES),
            new SeriesFill(XlItems.GRISEO, Griseo.SERIES),
            new SeriesFill(XlItems.KALPAS, Kalpas.SERIES),
            new SeriesFill(XlItems.SU, Su.SERIES),
            new SeriesFill(XlItems.VILL_V, VillV.SERIES),
            new SeriesFill(XlItems.APONIA, Aponia.SERIES),
            new SeriesFill(XlItems.EDEN, Eden.SERIES),
            new SeriesFill(XlItems.KOSMA, Kosma.SERIES),
            new SeriesFill(XlItems.MEBIUS, Mebius.SERIES),
            new SeriesFill(XlItems.HUA, Hua.SERIES),
            new SeriesFill(XlItems.PADO_PHILIPIS, PadoPhilipis.SERIES),
            new SeriesFill(XlItems.ZHEN_WO, ZhenWo.SERIES),
            // ---------------------------------------------------------- tcc_tdk
            new SeriesFill(XlItems.SEVEN_THUNDERS, SevenThunders.SERIES),
            new SeriesFill(XlItems.HEAVEN_FIRE_JUDGMENT, HeavenFireJudgment.SERIES),
            new SeriesFill(XlItems.QIANJIE_YICHENG, QianjieYicheng.SERIES),
            new SeriesFill(XlItems.IMER, Imer.SERIES),
            new SeriesFill(XlItems.WANWU_XIUMIAN, WanwuXiumian.SERIES),
            new SeriesFill(XlItems.XUKONG_WANCANG, XukongWancang.SERIES),
            new SeriesFill(XlItems.WANGSHI_DE_KUQIU, WangshiDeKuqiu.SERIES),
            new SeriesFill(XlItems.EDEN_STAR, EdenStar.SERIES),
            new SeriesFill(XlItems.DIZANG_YUHUN, DizangYuhun.SERIES),
            new SeriesFill(XlItems.WANGSHI_DE_SHEYING, WangshiDeSheying.SERIES),
            new SeriesFill(XlItems.YUDUCHEN, Yuduchen.SERIES),
            new SeriesFill(XlItems.WANGSHI_DE_HUANMENG, WangshiDeHuanmeng.SERIES),
            new SeriesFill(XlItems.HEIYUAN_BAIHUA, HeiyuanBaihua.SERIES),
            // ---------------------------------------------------------- tcc_event（商店货）
            // 11 个事件饰品全部是同一个物品 xlvergilbaubles:event_charm，靠 tcc_variant
            // 区分；这里的顺序只影响创造页观感，与 modelPredicateValue 无关。
            new SeriesFill(XlItems.EVENT_CHARM, "event"));
}
