package com.xlxyvergil.xlvergilbaubles.network;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * 整份 TOML 文本同步（S2C）。
 *
 * <p>这是本模组配置同步的<b>唯一</b>方式：服务端把自己的配置文件全文发下来，客户端
 * 解析成只读视图（{@code XlvbClientConfig}）供 tooltip 与 HUD 使用 —— 不做逐键发包，
 * 也不允许客户端读本地文件算出第二套真值（双端同源）。</p>
 *
 * <p>超长保护三层：发送侧（{@link XlvbNet#sendConfig}）先丢、编码侧再兜一层、
 * 接收侧最后校验。任何一层都不抛异常：配置同步失败是「显示旧值」，不该让玩家掉线。</p>
 */
public final class SyncXlvbConfigS2CPacket implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<SyncXlvbConfigS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "sync_xlvb_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncXlvbConfigS2CPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncXlvbConfigS2CPacket decode(RegistryFriendlyByteBuf buf) {
            return SyncXlvbConfigS2CPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SyncXlvbConfigS2CPacket packet) {
            SyncXlvbConfigS2CPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /**
     * 载荷格式版本。字段/语义变化时 +1；客户端只接受与自己 {@code FORMAT_VERSION}
     * 相同的载荷，其余直接丢弃（保留旧视图）。
     */
    public static final int FORMAT_VERSION = 1;

    /**
     * TOML 文本上限（字符数）。1.20.1 默认配置全文约 2 万字符，256 KB 留了十倍余量，
     * 同时保证不会因为一个畸形包让客户端 OOM（FriendlyByteBuf 上限本身是 32767 KB）。
     */
    public static final int MAX_TOML_LENGTH = 262144;

    private final String toml;
    private final int formatVersion;

    public SyncXlvbConfigS2CPacket(@Nullable String toml, int formatVersion) {
        this.toml = toml == null ? "" : toml;
        this.formatVersion = formatVersion;
    }

    public String toml() {
        return this.toml;
    }

    public int formatVersion() {
        return this.formatVersion;
    }

    /** 载荷是否值得交给客户端解析（长度、空文本两侧都算无效）。 */
    public boolean isValid() {
        return !this.toml.isBlank() && this.toml.length() <= MAX_TOML_LENGTH;
    }

    public static void encode(SyncXlvbConfigS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.formatVersion);
        String payload = packet.toml;
        if (payload.length() > MAX_TOML_LENGTH) {
            // 编码侧兜底：真走到这里说明发送侧漏判了，写空串让对端安全丢弃，而不是让 writeUtf 抛异常。
            Xlvergilbaubles.LOGGER.warn("TOML payload {} chars exceeds limit {} at encode time, sending empty payload",
                    payload.length(), MAX_TOML_LENGTH);
            payload = "";
        }
        buf.writeUtf(payload, MAX_TOML_LENGTH);
    }

    public static SyncXlvbConfigS2CPacket decode(FriendlyByteBuf buf) {
        int formatVersion = buf.readVarInt();
        String toml = buf.readUtf(MAX_TOML_LENGTH);
        return new SyncXlvbConfigS2CPacket(toml, formatVersion);
    }

    public static void handle(SyncXlvbConfigS2CPacket packet, IPayloadContext context) {
        ServerPlayer sender = context.player() instanceof ServerPlayer sp ? sp : null;
        if (!packet.isValid()) {
            Xlvergilbaubles.LOGGER.warn("Discard config sync: TOML payload is empty or exceeds {} chars", MAX_TOML_LENGTH);
            return;
        }
        context.enqueueWork(() -> { if (FMLEnvironment.dist.isClient()) ClientSink.accept(packet.toml, packet.formatVersion); });
    }

    /**
     * 客户端落地口，单独一个私有内部类做类加载隔离：只有真正在客户端执行到这里，
     * 才会去链接 {@code com.xlxyvergil.xlvergilbaubles.client.XlvbClientConfig}
     * （该类带 {@code @OnlyIn(Dist.CLIENT)}），专用服务器永远不会加载它。
     */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept(String toml, int formatVersion) {
            com.xlxyvergil.xlvergilbaubles.client.XlvbClientConfig.applySynced(toml, formatVersion);
        }
    }
}
