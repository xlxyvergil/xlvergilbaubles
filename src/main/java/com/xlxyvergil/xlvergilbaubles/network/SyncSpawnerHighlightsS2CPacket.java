package com.xlxyvergil.xlvergilbaubles.network;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 刷怪笼目标列表同步（S2C）。
 *
 * <p>载荷 = 一组方块坐标。与 {@link SyncLootrHighlightsS2CPacket} 分开而不是合包：
 * 刷怪笼段不依赖 Lootr，未装 Lootr 时它照样要下发；两个包各自独立过期判断，
 * 合成一个包会让「只扫刷怪笼」的场景多带一份空表语义。</p>
 *
 * @param positions 世界坐标（服务端扫描结果）
 */
public record SyncSpawnerHighlightsS2CPacket(List<BlockPos> positions) implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<SyncSpawnerHighlightsS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "sync_spawner_highlights"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncSpawnerHighlightsS2CPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncSpawnerHighlightsS2CPacket decode(RegistryFriendlyByteBuf buf) {
            return SyncSpawnerHighlightsS2CPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SyncSpawnerHighlightsS2CPacket packet) {
            SyncSpawnerHighlightsS2CPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 单包坐标数量上限（与 Lootr 包同量级；刷怪笼实际远小于此）。 */
    private static final int MAX_POSITIONS = 2048;

    public SyncSpawnerHighlightsS2CPacket {
        positions = positions == null ? List.of() : List.copyOf(positions);
    }

    public static void encode(SyncSpawnerHighlightsS2CPacket packet, FriendlyByteBuf buf) {
        int size = Math.min(packet.positions.size(), MAX_POSITIONS);
        buf.writeVarInt(size);
        for (int i = 0; i < size; i++) {
            buf.writeLong(packet.positions.get(i).asLong());
        }
    }

    public static SyncSpawnerHighlightsS2CPacket decode(FriendlyByteBuf buf) {
        int size = Math.min(buf.readVarInt(), MAX_POSITIONS);
        List<BlockPos> positions = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            positions.add(BlockPos.of(buf.readLong()));
        }
        return new SyncSpawnerHighlightsS2CPacket(positions);
    }

    public static void handle(SyncSpawnerHighlightsS2CPacket packet, IPayloadContext context) {
        ServerPlayer sender = context.player() instanceof ServerPlayer sp ? sp : null;
        context.enqueueWork(() -> { if (FMLEnvironment.dist.isClient()) ClientSink.accept(packet.positions); });
    }

    /** 客户端落地口（类加载隔离，见 {@link SyncXlvbConfigS2CPacket} 同名说明）。 */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept(List<BlockPos> positions) {
            com.xlxyvergil.xlvergilbaubles.client.HighlightSkillKeys.SPAWNER.set(positions);
        }
    }
}
