package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvlib.client.CreativeTabWeaponMods;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.util.TabFillingRegistry;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModHosts;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.event.XlEventWitness;
import com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;

/**
 * 本模组唯一的创造页（{@code xlvergilbaubles:main}）。
 *
 * <p><b>为什么不在 {@code displayItems} 里直接 {@code accept}：</b>创造页的条目是「带变体 NBT 的
 * stack」，而变体定义来自数据包，可能晚于创造页构建；xlvlib 的 {@code TabFillingRegistry} 用的是
 * {@code Supplier}，每次页面重开都重新求值，数据包重载后自动生效。</p>
 *
 * <p><b>排序：</b>完全由 xlvlib 的 {@link CreativeTabWeaponMods} 接管。本模组只负责收集要展示的
 * 物品栈（变体栈与普通道具），不在这里写任何排序规则。</p>
 */
public final class XlCreativeTab {

    /** 创造页注册器。 */
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Xlvergilbaubles.MODID);

    /** 创造页 id：{@code xlvergilbaubles:main}。 */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN =
            TABS.register("main", XlCreativeTab::buildTab);

    /** 本模组三个变体宿主物品 id。 */
    private static final List<ResourceLocation> HOST_IDS = List.of(
            Xlvergilbaubles.id("flame_moth"),
            Xlvergilbaubles.id("divine_key"),
            Xlvergilbaubles.id("event_record"));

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
        ItemStack stack = WeaponModHosts.create(Xlvergilbaubles.id("xiora"));
        return stack.isEmpty() ? new ItemStack(XlItems.FLAME_MOTH.get()) : stack;
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        // 物品此时已注册（DeferredHolder#get 可用）；enqueueWork 避免在并行阶段改静态表
        event.enqueueWork(XlCreativeTab::fillMainTab);
    }

    private static void fillMainTab() {
        TabFillingRegistry.register(key(), XlCreativeTab::collectStacks);
    }

    /**
     * 收集创造页的全部物品栈：卡牌段交由 {@link CreativeTabWeaponMods#sortedVariants} 排序，
     * 普通道具段按固定顺序追加（原版创造页本身不按稀有度重排，两段不交叉混排）。
     *
     * <p>主条件记录（事件变体）为商店在售的出厂形态（带出厂条件、计数归零，不带安装标记与安装条件），
     * 注册位置放在记录残片之后。</p>
     */
    private static List<ItemStack> collectStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        Item[] hostOrder = XlItems.orderedHosts().stream().map(holder -> holder.get()).toArray(Item[]::new);
        for (CreativeTabWeaponMods.CardEntry entry : CreativeTabWeaponMods.sortedVariants(
                WeaponModDefinitions.source(), XlCreativeTab::isNormalVariant,
                XlCreativeTab::createVariantStack, hostOrder)) {
            stacks.add(entry.stack());
        }
        List<ItemStack> items = new ArrayList<>();
        items.add(new ItemStack(XlItems.COLLAPSE_CRYSTAL.get()));
        items.add(new ItemStack(XlBlocks.ALTAR_ITEM.get()));
        items.add(new ItemStack(XlBlocks.PEDESTAL_ITEM.get()));
        items.add(new ItemStack(XlBlocks.COUNTING_BENCH_ITEM.get()));
        items.add(new ItemStack(XlItems.BLANK_INSCRIPTION.get()));
        for (RecordFragmentRegistry.Fragment fragment : RecordFragmentRegistry.all()) {
            ItemStack stack = RecordFragmentRegistry.stack(fragment.id());
            if (!stack.isEmpty()) {
                items.add(stack);
            }
        }
        stacks.addAll(items);
        // 主条件记录排在记录残片之后。
        for (CreativeTabWeaponMods.CardEntry entry : CreativeTabWeaponMods.sortedVariants(
                WeaponModDefinitions.source(), XlCreativeTab::isPrimaryRecordVariant,
                XlCreativeTab::createVariantStack, hostOrder)) {
            stacks.add(entry.stack());
        }
        List<ItemStack> tail = new ArrayList<>();
        tail.add(new ItemStack(XlItems.ALTAR_BLUEPRINT.get()));
        if (net.neoforged.fml.ModList.get().isLoaded("patchouli")) {
            tail.add(vazkii.patchouli.common.item.ItemModBook.forBook(Xlvergilbaubles.id("altar_guide")));
        }
        stacks.addAll(tail);
        return stacks;
    }

    private static boolean isOwnedVariant(ItemVariantDefinition def) {
        if (!Xlvergilbaubles.MODID.equals(def.id().getNamespace())) {
            return false;
        }
        var header = WeaponModHosts.header(def.id());
        return header != null && HOST_IDS.contains(header.identity().hostItemId());
    }

    private static boolean isNormalVariant(ItemVariantDefinition def) {
        return isOwnedVariant(def) && !isEventVariant(def.id());
    }

    private static boolean isPrimaryRecordVariant(ItemVariantDefinition def) {
        return isOwnedVariant(def) && isEventVariant(def.id())
                && XlEventVariantDefinition.shopPriceOf(def.id()) > 0;
    }

    private static ItemStack createVariantStack(ResourceLocation id) {
        ItemStack stack = WeaponModHosts.create(id);
        if (stack.isEmpty() || !isEventVariant(id)) {
            return stack;
        }
        CompoundTag condition = XlEventVariantDefinition.factoryCondNbt(id);
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.putInt(EventCharm.TAG_EVENT_COUNT, 0);
            if (!condition.isEmpty()) {
                tag.put(XlEventWitness.TAG_EVENT_COND, condition.copy());
            }
        });
        return stack;
    }

    private static boolean isEventVariant(ResourceLocation id) {
        return Xlvergilbaubles.MODID.equals(id.getNamespace()) && id.getPath().startsWith("event_");
    }
}
