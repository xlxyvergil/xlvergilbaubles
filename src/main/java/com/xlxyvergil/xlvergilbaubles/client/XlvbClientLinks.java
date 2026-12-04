package com.xlxyvergil.xlvergilbaubles.client;

import java.util.List;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.link.CurioLinkData;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 空白之键联动规则的客户端只读快照。
 *
 * <p>服务端权威：客户端既不读数据包、也不解析本地文件，只接受
 * {@code SyncCurioLinksS2CPacket} 下发的文本。解析失败、版本不符一律<b>保留旧快照</b>并只
 * 警告一次 —— 与 {@code XlvbClientConfig} 的降级策略一致，任何情况下都不抛异常。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class XlvbClientLinks {

    /** 当前快照（不可变）。 */
    private static volatile List<CurioLinkData> links = List.of();

    /** 是否收到过任意一份合法快照（用来区分「服务端说没有规则」与「还没同步」）。 */
    private static volatile boolean synced;

    private static volatile boolean warned;

    private XlvbClientLinks() {
    }

    /** 网络线程调用：解析文本并替换快照。 */
    public static void applySynced(String json, int formatVersion) {
        if (formatVersion != com.xlxyvergil.xlvergilbaubles.network.SyncCurioLinksS2CPacket.FORMAT_VERSION) {
            warnOnce("blank-key link sync ignored: format version " + formatVersion + " (expected "
                    + com.xlxyvergil.xlvergilbaubles.network.SyncCurioLinksS2CPacket.FORMAT_VERSION + ")");
            return;
        }
        List<CurioLinkData> parsed = CurioLinkData.tryReadDocument(json, "sync");
        if (parsed == null) {
            // 文档本身坏了：保留旧快照，别让一条畸形包把 tooltip 清空。
            warnOnce("malformed link snapshot ignored");
            return;
        }
        links = List.copyOf(parsed);
        synced = true;
    }

    /** 当前全部规则（按槽位/id 排好序的服务端顺序）。 */
    public static List<CurioLinkData> links() {
        return links;
    }

    /** 是否已收到过快照。 */
    public static boolean isSynced() {
        return synced;
    }

    /** 退出世界 / 断线时清空，避免把上一个服务端的规则带进单人存档。 */
    public static void clear() {
        links = List.of();
        synced = false;
        warned = false;
    }

    private static void warnOnce(String message) {
        if (!warned) {
            warned = true;
            Xlvergilbaubles.LOGGER.warn("[blank key] {}", message);
        }
    }
}
