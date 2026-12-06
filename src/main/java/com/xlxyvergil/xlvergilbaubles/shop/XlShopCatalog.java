package com.xlxyvergil.xlvergilbaubles.shop;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 泰辛商店目录。
 *
 * <p>数据源就是变体数据包本身：扫 {@code VariantDatapackSource} 里命名空间为本模组、
 * 路径以 {@code event_} 开头、且 {@code shopPrice > 0} 的变体，按价格升序（同价按
 * variantId 字典序）排好。没有静态商品表，改价格只需改变体 JSON。</p>
 *
 * <p>刷新时机：{@code OnDatapackSyncEvent}（数据包装载完 / 登录 / {@code /reload}）与
 * 首次访问时的惰性重建。不在 {@code AddReloadListenerEvent} 里建：那个事件发出时监听器
 * 还没跑（Apply 阶段才跑），读到的仍是上一版定义。</p>
 */
public final class XlShopCatalog {

    /** 目录条数上限：开屏包是单包载荷，超过这个数说明数据包有问题，直接截断。 */
    public static final int MAX_ENTRIES = 256;

    /** 变体 id 的最大长度（与 {@code FriendlyByteBuf#readUtf} 的校验一致）。 */
    private static final int MAX_VARIANT_ID_LENGTH = 128;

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
     * <p>签名刻意只带 {@code buf}：{@code NetworkHooks.openScreen(player, provider,
     * XlShopCatalog::writeTo)} 的 writer 只有一个参数。</p>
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
                buf.writeResourceLocation(new ResourceLocation(Xlvergilbaubles.MODID, "event_charm"));
                buf.writeUtf("", MAX_VARIANT_ID_LENGTH);
                buf.writeVarInt(0);
                continue;
            }
            ResourceLocation hostId = ForgeRegistries.ITEMS.getKey(entry.host());
            if (hostId == null) {
                // snapshot() 已保证 host 非空；注册表被整体替换时才可能走到这里。
                hostId = new ResourceLocation(Xlvergilbaubles.MODID, "event_charm");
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
            Item host = ForgeRegistries.ITEMS.getValue(hostId);
            // 未知物品 / 非法价格：跳过该条，绝不能让一次开屏因为一条坏数据炸掉。
            if (host == null || cost <= 0 || variantId.isBlank()) {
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
            int price = XlEventVariantDefinition.shopPriceOf(id);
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

    /** 变体 JSON 的 {@code icon} 是宿主物品；取不到就退回事件饰品本体。 */
    private static Item resolveHost(VariantDefinition definition) {
        ResourceLocation icon = definition.icon();
        if (icon != null) {
            Item item = ForgeRegistries.ITEMS.getValue(icon);
            if (item != null) {
                return item;
            }
        }
        Item fallback = XlItems.EVENT_CHARM.get();
        return fallback == null || fallback == net.minecraft.world.item.Items.AIR ? null : fallback;
    }
}
