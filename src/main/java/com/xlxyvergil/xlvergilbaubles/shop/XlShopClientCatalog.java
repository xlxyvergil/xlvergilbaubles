package com.xlxyvergil.xlvergilbaubles.shop;

import java.util.List;
import java.util.Optional;

/**
 * 客户端目录缓存。
 *
 * <p>目录来自数据包（{@code event_*.json} 里的 {@code shopPrice}），只能在服务端算出来，
 * 于是需要一个「服务端算 → 网络包下发 → 客户端存」的缓存；界面只读这份缓存，不自己算价。</p>
 *
 * <p>本类不引用任何客户端专属类型（没有 {@code Minecraft}/{@code Screen}），所以放在通用包里也
 * 不会被服务端意外加载；真正写它的只有 {@code SyncShopCatalogS2CPacket} 的客户端分支。</p>
 */
public final class XlShopClientCatalog {

    /** 只读快照；收包在 Netty 线程执行，界面在主线程读，故 volatile。 */
    private static volatile List<XlShopEntry> entries = List.of();

    private XlShopClientCatalog() {
    }

    /** 收下一份完整目录（覆盖旧表；{@code null} 视为空表）。 */
    public static void apply(List<XlShopEntry> synced) {
        entries = synced == null ? List.of() : List.copyOf(synced);
    }

    /** 断线 / 退服时清空，避免把上一个服务端的目录带进下一个服务器。 */
    public static void clear() {
        entries = List.of();
    }

    public static List<XlShopEntry> entries() {
        return entries;
    }

    public static int size() {
        return entries.size();
    }

    public static Optional<XlShopEntry> get(int index) {
        return index >= 0 && index < entries.size() ? Optional.of(entries.get(index)) : Optional.empty();
    }
}
