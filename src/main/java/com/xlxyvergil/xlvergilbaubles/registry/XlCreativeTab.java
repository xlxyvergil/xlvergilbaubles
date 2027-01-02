package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvlib.client.CreativeTabWeaponMods;
import com.xlxyvergil.xlvlib.client.LibCreativeTabs;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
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
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 本模组唯一的创造页（{@code xlvergilbaubles:main}）。
 *
 * <p><b>登记：</b>页本身、页内排序与页间相邻全部交给 xlvlib 的 {@link LibCreativeTabs}。
 * 本模组只在构造期登记「页 id + 标题/图标 + 条目收集器」，不写排序规则，
 * 也不写 {@code withTabsBefore/withTabsAfter}。</p>
 *
 * <p><b>为什么用 Supplier：</b>创造页的条目是「带变体 NBT 的 stack」，
 * 而变体定义来自数据包，可能晚于创造页构建；Lib 会在每次重建页时重新调用条目收集器，
 * 数据包重载后自动生效。</p>
 */
public final class XlCreativeTab {

    /** 创造页 id：{@code xlvergilbaubles:xlfam_main}（family path 前缀，见 LibCreativeTabs）。 */
    public static final ResourceLocation TAB_ID = LibCreativeTabs.pageId(Xlvergilbaubles.MODID, "main");

    /** 本模组三个变体宿主物品 id。 */
    private static final List<ResourceLocation> HOST_IDS = List.of(
            Xlvergilbaubles.id("flame_moth"),
            Xlvergilbaubles.id("divine_key"),
            Xlvergilbaubles.id("event_record"));

    private XlCreativeTab() {
    }

    /** 在 {@link Xlvergilbaubles} 构造期调用：把本页登记进 XLVLib 的统一创造页表。 */
    public static void register() {
        LibCreativeTabs.register(TAB_ID,
                builder -> builder
                        .title(Component.translatable("itemGroup.xlvergilbaubles.main"))
                        .icon(XlCreativeTab::tabIcon),
                XlCreativeTab::collectStacks);
    }

    /** 创造页的 key，供调试查询共用。 */
    public static ResourceKey<CreativeModeTab> key() {
        return ResourceKey.create(Registries.CREATIVE_MODE_TAB, TAB_ID);
    }

    private static ItemStack tabIcon() {
        ItemStack stack = WeaponModHosts.create(Xlvergilbaubles.id("xiora"));
        return stack.isEmpty() ? new ItemStack(XlItems.FLAME_MOTH.get()) : stack;
    }

    /**
     * 收集创造页的全部物品栈，顺序完全由 Lib 决定；
     * 本模组只负责收集要展示的物品栈（变体栈与普通道具），不写任何排序规则。
     *
     * <p>主条件记录（事件变体）为商店在售的出厂形态（带出厂条件、计数归零，不带安装标记与安装条件）。</p>
     */
    private static List<ItemStack> collectStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        for (CreativeTabWeaponMods.CardEntry entry : CreativeTabWeaponMods.sortedVariants(
                WeaponModDefinitions.source(), XlCreativeTab::isDisplayedVariant, XlCreativeTab::createVariantStack)) {
            stacks.add(entry.stack());
        }
        stacks.add(new ItemStack(XlItems.COLLAPSE_CRYSTAL.get()));
        stacks.add(new ItemStack(XlBlocks.ALTAR_ITEM.get()));
        stacks.add(new ItemStack(XlBlocks.PEDESTAL_ITEM.get()));
        stacks.add(new ItemStack(XlBlocks.COUNTING_BENCH_ITEM.get()));
        stacks.add(new ItemStack(XlItems.BLANK_INSCRIPTION.get()));
        for (RecordFragmentRegistry.Fragment fragment : RecordFragmentRegistry.all()) {
            ItemStack stack = RecordFragmentRegistry.stack(fragment.id());
            if (!stack.isEmpty()) {
                stacks.add(stack);
            }
        }
        stacks.add(new ItemStack(XlItems.ALTAR_BLUEPRINT.get()));
        if (net.minecraftforge.fml.ModList.get().isLoaded("patchouli")) {
            stacks.add(vazkii.patchouli.common.item.ItemModBook.forBook(Xlvergilbaubles.id("altar_guide")));
        }
        return stacks;
    }

    private static boolean isOwnedVariant(ItemVariantDefinition def) {
        if (!Xlvergilbaubles.MODID.equals(def.id().getNamespace())) {
            return false;
        }
        var header = WeaponModHosts.header(def.id());
        return header != null && HOST_IDS.contains(header.identity().hostItemId());
    }

    private static boolean isDisplayedVariant(ItemVariantDefinition def) {
        if (!isOwnedVariant(def)) {
            return false;
        }
        return !isEventVariant(def.id())
                || XlEventVariantDefinition.shopPriceOf(def.id()) > 0;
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
