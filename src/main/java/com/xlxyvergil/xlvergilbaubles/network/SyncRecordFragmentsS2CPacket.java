package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;

/**
 * 整份「记录残片表」同步（S2C）。
 *
 * <p>服务端把 {@link com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry#toDocument()}
 * 的结果下发，客户端 {@code applySynced} 填本地快照，供残片 getName / tooltip / 创造页使用。
 * 客户端<b>不读数据包</b>：{@code AddReloadListenerEvent} 只在服务端触发，客户端残片表本来为空，
 * 必须靠本包补齐（与 tcclib 变体同步、空白之键 links 同步同一思路）。</p>
 *
 * <p>超长保护与 {@link SyncCurioLinksS2CPacket} 相同：发送侧先丢、编码侧兜底、接收侧最后校验。</p>
 */
public final class SyncRecordFragmentsS2CPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SyncRecordFragmentsS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "sync_record_fragments"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncRecordFragmentsS2CPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncRecordFragmentsS2CPacket decode(RegistryFriendlyByteBuf buf) {
            return SyncRecordFragmentsS2CPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SyncRecordFragmentsS2CPacket packet) {
            SyncRecordFragmentsS2CPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 载荷格式版本。字段/语义变化时 +1。 */
    public static final int FORMAT_VERSION = 1;

    /** JSON 文本上限（字符数）。残片表通常几十条，256 KB 只是防畸形包兜底。 */
    public static final int MAX_JSON_LENGTH = 262144;

    private final String json;
    private final int formatVersion;

    public SyncRecordFragmentsS2CPacket(@Nullable String json, int formatVersion) {
        this.json = json == null ? "" : json;
        this.formatVersion = formatVersion;
    }

    public String json() {
        return this.json;
    }

    public int formatVersion() {
        return this.formatVersion;
    }

    public boolean isValid() {
        return !this.json.isBlank() && this.json.length() <= MAX_JSON_LENGTH;
    }

    public static void encode(SyncRecordFragmentsS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.formatVersion);
        String payload = packet.json;
        if (payload.length() > MAX_JSON_LENGTH) {
            Xlvergilbaubles.LOGGER.warn("Record fragment payload {} chars exceeds limit {} at encode time, sending empty",
                    payload.length(), MAX_JSON_LENGTH);
            payload = "";
        }
        buf.writeUtf(payload, MAX_JSON_LENGTH);
    }

    public static SyncRecordFragmentsS2CPacket decode(FriendlyByteBuf buf) {
        int formatVersion = buf.readVarInt();
        String json = buf.readUtf(MAX_JSON_LENGTH);
        return new SyncRecordFragmentsS2CPacket(json, formatVersion);
    }

    public static void handle(SyncRecordFragmentsS2CPacket packet, IPayloadContext context) {
        if (!packet.isValid()) {
            Xlvergilbaubles.LOGGER.warn("Discard record fragment sync: payload empty or exceeds {} chars", MAX_JSON_LENGTH);
            return;
        }
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                ClientSink.accept(packet.json, packet.formatVersion);
            }
        });
    }

    /** 客户端落地口：类加载隔离，专服不会链到客户端逻辑。 */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept(String json, int formatVersion) {
            if (formatVersion != FORMAT_VERSION) {
                Xlvergilbaubles.LOGGER.warn("Discard record fragment sync: format version {} != {}", formatVersion, FORMAT_VERSION);
                return;
            }
            com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry.applySynced(json);
        }
    }
}