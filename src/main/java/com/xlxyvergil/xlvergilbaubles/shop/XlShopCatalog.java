package com.xlxyvergil.xlvergilbaubles.shop;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * 泰辛商店目录。
 *
 * <p>数据源就是变体数据包本身：扫 {@code VariantDatapackSource} 里命名空间为本模组、
 * 路径以 {@code event_} 开头、且 {@code shopPrice > 0} 的变体，按价格升序（同价按
 * variantId 字典序）排好。没有静态商品表，改价格只需改变体 JSON。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code ForgeRegistries.ITEMS#getKey/getValue} →
 * {@code BuiltInRegistries.ITEM#getKey/get}；{@code new ResourceLocation(ns, path)} →
 * {@link ResourceLocation#fromNamespaceAndPath}。</p>
 *
 * <p><b>阶段 4 已回接的两处</b>（阶段 3 留的临时口径）：</p>
 * <ul>
 *   <li>售价：改为委托 {@link XlEventVariantDefinition#shopPriceOf(ResourceLocation)}，
 *       与源工程同一实现（严格整数、非负，非法即 0 = 不上架）。</li>
 *   <li>兜底宿主：改为 {@code XlItems.EVENT_CHARM.get()}（源工程的写法）。
 *       事件饰品已在 {@code registry.XlItems} 注册，因此目录现在能真正非空。</li>
 * </ul>
 */
public final class XlShopCatalog {

    /** 目录条数上限：开屏包是单包载荷，超过这个数说明数据包有问题，直接截断。 */
    public static final int MAX_ENTRIES = 256;

    /** 变体 id 的最大长度（与 {@code FriendlyByteBuf#readUtf} 的校验一致）。 */
    private static final int MAX_VARIANT_ID_LENGTH = 128;

    /** 事件饰品的注册名（取自已注册的 {@code XlItems.EVENT_CHARM}，不再手抄字符串）。 */
    private static final ResourceLocation EVENT_CHARM_ID = XlItems.EVENT_CHARM.getId();

    /** 只读快照；{@code volatile} 保证 reload 线程与游戏线程的可见性。 */
    private static volatile List<XlShopEntry> snapshot = List.of();

    private XlShopCatalog() {
    }

    /** 当前在售清单（只读快照，调用方不得改）。空表时惰性重建一次。 */
    public static List<XlShopEntry> snapshot() {
        List<XlShopEntry> current = snapshot;
        if (current.isEmpty()) {
            rebuild();
            current = snapshot;
        }
        return current;
    }

    /**
     * 把目录写进开屏包。
     *
     * <p>签名刻意只带 {@code buf}：{@code Player#openMenu(provider, writer)} 的 writer
     * 只接受一个 {@code RegistryFriendlyByteBuf} 参数，而它是 {@link FriendlyByteBuf} 的子类。</p>
     */
    public static void writeTo(FriendlyByteBuf buf) {
        writeEntries(buf, snapshot());
    }

    /**
     * 把任意一份清单写进缓冲区（{@code SyncShopCatalogS2CPacket} 复用同一套字段格式）。
     *
     * <p>字段只有三样：宿主物品注册名、变体全 id、价格。客户端靠「宿主 + 变体 id」重建栈，
     * 不传整份 NBT —— 变体定义本来就随数据包同步，重复传 NBT 只会让包变大且可能过期。</p>
     */
    public static void writeEntries(FriendlyByteBuf buf, List<XlShopEntry> entries) {
        List<XlShopEntry> list = entries == null ? List.of() : entries;
        buf.writeVarInt(list.size());
        for (XlShopEntry entry : list) {
            if (entry == null) {
                // 理论上不会出现；占位成兜底宿主，保证读写条数对齐。
                buf.writeResourceLocation(EVENT_CHARM_ID);
                buf.writeUtf("", MAX_VARIANT_ID_LENGTH);
                buf.writeVarInt(0);
                continue;
            }
            ResourceLocation hostId = BuiltInRegistries.ITEM.getKey(entry.host());
            if (hostId == null) {
                // snapshot() 已保证 host 非空；注册表被整体替换时才可能走到这里。
                hostId = EVENT_CHARM_ID;
            }
            buf.writeResourceLocation(hostId);
            buf.writeUtf(entry.variantId(), MAX_VARIANT_ID_LENGTH);
            buf.writeVarInt(entry.cost());
        }
    }

    /** 从开屏包读目录；由 {@code SyncShopCatalogS2CPacket} 的客户端分支使用。 */
    public static List<XlShopEntry> readFrom(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size <= 0) {
            return List.of();
        }
        // 恶意/损坏的服务端可能声明一个荒唐的条数：此时整个目录作废，而不是继续读越界。
        if (size > MAX_ENTRIES) {
            Xlvergilbaubles.LOGGER.warn("Shop catalog packet declares {} entries (max {}), ignoring catalog",
                    size, MAX_ENTRIES);
            return List.of();
        }
        List<XlShopEntry> decoded = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            ResourceLocation hostId = buf.readResourceLocation();
            String variantId = buf.readUtf(MAX_VARIANT_ID_LENGTH);
            int cost = buf.readVarInt();
            Item host = BuiltInRegistries.ITEM.get(hostId);
            // 未知物品 / 非法价格：跳过该条，绝不能让一次开屏因为一条坏数据炸掉。
            if (host == null || host == Items.AIR || cost <= 0 || variantId.isBlank()) {
                continue;
            }
            decoded.add(new XlShopEntry(host, variantId, cost));
        }
        return List.copyOf(decoded);
    }

    /** 重算目录；由 reload / datapack sync 触发。 */
    public static void rebuild() {
        List<XlShopEntry> built = new ArrayList<>();
        for (VariantDefinition definition : VariantDatapackSource.bySeries("event")) {
            if (definition == null) {
                continue;
            }
            ResourceLocation id = definition.id();
            if (id == null
                    || !Xlvergilbaubles.MODID.equals(id.getNamespace())
                    || !id.getPath().startsWith("event_")) {
                continue;
            }
            int price = shopPriceOf(id);
            if (price <= 0) {
                // 缺 shopPrice / 价格为 0：不上架。这里不能造一条 cost=0 的项，
                // 否则客户端会画出一件「免费」的饰品。
                continue;
            }
            Item host = resolveHost(definition);
            if (host == null) {
                continue;
            }
            built.add(new XlShopEntry(host, id.toString(), price));
        }
        built.sort(Comparator.comparingInt(XlShopEntry::cost)
                .thenComparing(XlShopEntry::variantId));
        if (built.size() > MAX_ENTRIES) {
            built = new ArrayList<>(built.subList(0, MAX_ENTRIES));
        }
        snapshot = List.copyOf(built);
        Xlvergilbaubles.LOGGER.debug("Rebuilt Teshin shop catalog: {} entries", snapshot.size());
    }

    /**
     * 读某个变体的售价。
     *
     * <p>阶段 4 起委托给 {@link XlEventVariantDefinition#shopPriceOf(ResourceLocation)}：
     * 语义完全一致（缺字段 / 非严格整数 / 负数 → 0 = 不上架），但解析规则只写一份 ——
     * 商店目录与物品 tooltip / 交付校验共用同一个实现，避免两处漂移。</p>
     *
     * @return 价格（下界合金碎片）；缺字段 / 非严格整数 / 负数时返回 0（= 不上架）
     */
    private static int shopPriceOf(ResourceLocation variantId) {
        return XlEventVariantDefinition.shopPriceOf(variantId);
    }

    /** 变体 JSON 的 {@code icon} 是宿主物品；取不到就退回事件饰品本体。 */
    private static Item resolveHost(VariantDefinition definition) {
        ResourceLocation icon = definition.icon();
        if (icon != null) {
            Item item = BuiltInRegistries.ITEM.get(icon);
            if (item != null && item != Items.AIR) {
                return item;
            }
        }
        Item fallback = XlItems.EVENT_CHARM.get();
        return fallback == null || fallback == Items.AIR ? null : fallback;
    }
}
