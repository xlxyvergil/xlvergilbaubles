package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * 整份「空白之键联动规则」文本同步（S2C）。
 *
 * <p>服务端把 {@link com.xlxyvergil.xlvergilbaubles.link.CurioLinkRegistry#toDocument()} 的结果
 * 原样下发给客户端，客户端解析成只读快照
 * （{@code client.XlvbClientLinks}）供 tooltip 使用。客户端<b>不读数据包</b>：数据包在服务端
 * 可以被任意覆盖，双端各读一份必然分叉。</p>
 *
 * <p>超长保护与 {@link SyncXlvbConfigS2CPacket} 相同：发送侧先丢、编码侧兜底、接收侧最后校验；
 * 任何一层都不抛异常 —— 同步失败只是 tooltip 显示旧值。</p>
 */
public final class SyncCurioLinksS2CPacket {

    /** 载荷格式版本。字段/语义变化时 +1；客户端只接受相同的版本，其余丢弃并保留旧快照。 */
    public static final int FORMAT_VERSION = 1;

    /** JSON 文本上限（字符数）。规则表通常只有个位数条目，256 KB 只是防畸形包的兜底。 */
    public static final int MAX_JSON_LENGTH = 262144;

    private final String json;
    private final int formatVersion;

    public SyncCurioLinksS2CPacket(@Nullable String json, int formatVersion) {
        this.json = json == null ? "" : json;
        this.formatVersion = formatVersion;
    }

    public String json() {
        return this.json;
    }

    public int formatVersion() {
        return this.formatVersion;
    }

    /** 载荷是否值得交给客户端解析（空文本、超长都算无效）。 */
    public boolean isValid() {
        return !this.json.isBlank() && this.json.length() <= MAX_JSON_LENGTH;
    }

    public static void encode(SyncCurioLinksS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.formatVersion);
        String payload = packet.json;
        if (payload.length() > MAX_JSON_LENGTH) {
            // 编码侧兜底：写空串让对端安全丢弃，而不是让 writeUtf 抛异常把玩家踢下线。
            Xlvergilbaubles.LOGGER.warn("Blank-key link payload {} chars exceeds limit {} at encode time, sending empty payload",
                    payload.length(), MAX_JSON_LENGTH);
            payload = "";
        }
        buf.writeUtf(payload, MAX_JSON_LENGTH);
    }

    public static SyncCurioLinksS2CPacket decode(FriendlyByteBuf buf) {
        int formatVersion = buf.readVarInt();
        String json = buf.readUtf(MAX_JSON_LENGTH);
        return new SyncCurioLinksS2CPacket(json, formatVersion);
    }

    public static void handle(SyncCurioLinksS2CPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        if (!packet.isValid()) {
            Xlvergilbaubles.LOGGER.warn("Discard blank-key link sync: payload is empty or exceeds {} chars", MAX_JSON_LENGTH);
            ctx.setPacketHandled(true);
            return;
        }
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientSink.accept(packet.json, packet.formatVersion)));
        ctx.setPacketHandled(true);
    }

    /** 客户端落地口：类加载隔离，专用服务器永远不会去链接带 {@code @OnlyIn(CLIENT)} 的快照类。 */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept(String json, int formatVersion) {
            com.xlxyvergil.xlvergilbaubles.client.XlvbClientLinks.applySynced(json, formatVersion);
        }
    }
}
