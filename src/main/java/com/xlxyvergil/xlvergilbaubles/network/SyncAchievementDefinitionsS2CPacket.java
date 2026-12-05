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
 * 整份「成就 / 进化定义」文本同步（S2C）。
 *
 * <p>服务端把 {@code config/xlvergilbaubles/achievement_definitions.json} 的<b>原文</b>下发，
 * 客户端解析成只读快照（{@code client.XlvbClientAchievementView}）供 JEI 进化路径展示使用。
 * 客户端<b>不读 config</b>：那是服务端的文件，联机时客户端根本没有；只认服务端下发的这一份，
 * 双端才不会分叉。</p>
 *
 * <p>与 {@link SyncCurioLinksS2CPacket} 同一套三层保护：发送侧先丢、编码侧兜底、接收侧最后校验；
 * 任何一层都不抛异常 —— 同步失败只是客户端停留在上一份快照（或 jar 内种子）。</p>
 */
public final class SyncAchievementDefinitionsS2CPacket implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<SyncAchievementDefinitionsS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "sync_achievement_definitions"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncAchievementDefinitionsS2CPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncAchievementDefinitionsS2CPacket decode(RegistryFriendlyByteBuf buf) {
            return SyncAchievementDefinitionsS2CPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SyncAchievementDefinitionsS2CPacket packet) {
            SyncAchievementDefinitionsS2CPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 载荷格式版本。字段/语义变化时 +1；客户端只接受相同的版本，其余丢弃并保留旧快照。 */
    public static final int FORMAT_VERSION = 1;

    /** JSON 文本上限（字符数）。当前文件约 76 KB，1 MB 是防畸形包的兜底。 */
    public static final int MAX_JSON_LENGTH = 1 << 20;

    private final String json;
    private final int formatVersion;

    public SyncAchievementDefinitionsS2CPacket(@Nullable String json, int formatVersion) {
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

    public static void encode(SyncAchievementDefinitionsS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.formatVersion);
        String payload = packet.json;
        if (payload.length() > MAX_JSON_LENGTH) {
            // 编码侧兜底：写空串让对端安全丢弃，而不是让 writeUtf 抛异常把玩家踢下线。
            Xlvergilbaubles.LOGGER.warn(
                    "Achievement definition payload {} chars exceeds limit {} at encode time, sending empty payload",
                    payload.length(), MAX_JSON_LENGTH);
            payload = "";
        }
        buf.writeUtf(payload, MAX_JSON_LENGTH);
    }

    public static SyncAchievementDefinitionsS2CPacket decode(FriendlyByteBuf buf) {
        int formatVersion = buf.readVarInt();
        String json = buf.readUtf(MAX_JSON_LENGTH);
        return new SyncAchievementDefinitionsS2CPacket(json, formatVersion);
    }

    public static void handle(SyncAchievementDefinitionsS2CPacket packet, IPayloadContext context) {
        ServerPlayer sender = context.player() instanceof ServerPlayer sp ? sp : null;
        if (!packet.isValid()) {
            Xlvergilbaubles.LOGGER.warn("Discard achievement definition sync: payload is empty or exceeds {} chars",
                    MAX_JSON_LENGTH);
            return;
        }
        context.enqueueWork(() -> { if (FMLEnvironment.dist.isClient()) ClientSink.accept(packet.json, packet.formatVersion); });
    }

    /** 客户端落地口：类加载隔离，专用服务器永远不会去链接带 {@code @OnlyIn(CLIENT)} 的快照类。 */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept(String json, int formatVersion) {
            com.xlxyvergil.xlvergilbaubles.client.XlvbClientAchievementView.applySynced(json, formatVersion);
        }
    }
}
