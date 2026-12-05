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
 * Lootr 目标列表同步（S2C）。
 *
 * <p>载荷 = 一组方块坐标（{@code BlockPos#asLong} 压缩成 8 字节，VarInt 前缀给个数）。
 * 只发坐标、不发「是箱子还是矿车」：分组在客户端按「该坐标上是否压着矿车」判定，
 * 因此本包不为 Lootr 的两种形态扩字段。</p>
 *
 * <p>空列表是<b>合法且有意义</b>的载荷：摘掉饰品、刚开完箱子、换维度都会发空表，
 * 客户端据此把绿/蓝框立刻清掉，而不是等 30 秒自然过期。</p>
 *
 * @param positions 世界坐标（服务端扫描结果）
 */
public record SyncLootrHighlightsS2CPacket(List<BlockPos> positions) implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<SyncLootrHighlightsS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "sync_lootr_highlights"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncLootrHighlightsS2CPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncLootrHighlightsS2CPacket decode(RegistryFriendlyByteBuf buf) {
            return SyncLootrHighlightsS2CPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SyncLootrHighlightsS2CPacket packet) {
            SyncLootrHighlightsS2CPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 单包坐标数量上限：一个 64 格半径最多约 2600 个区块的方块实体，2000 足够且防畸形包。 */
    private static final int MAX_POSITIONS = 2048;

    public SyncLootrHighlightsS2CPacket {
        positions = positions == null ? List.of() : List.copyOf(positions);
    }

    public static void encode(SyncLootrHighlightsS2CPacket packet, FriendlyByteBuf buf) {
        int size = Math.min(packet.positions.size(), MAX_POSITIONS);
        buf.writeVarInt(size);
        for (int i = 0; i < size; i++) {
            buf.writeLong(packet.positions.get(i).asLong());
        }
    }

    public static SyncLootrHighlightsS2CPacket decode(FriendlyByteBuf buf) {
        int size = Math.min(buf.readVarInt(), MAX_POSITIONS);
        List<BlockPos> positions = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            positions.add(BlockPos.of(buf.readLong()));
        }
        return new SyncLootrHighlightsS2CPacket(positions);
    }

    public static void handle(SyncLootrHighlightsS2CPacket packet, IPayloadContext context) {
        ServerPlayer sender = context.player() instanceof ServerPlayer sp ? sp : null;
        context.enqueueWork(() -> { if (FMLEnvironment.dist.isClient()) ClientSink.accept(packet.positions); });
    }

    /** 客户端落地口（类加载隔离，见 {@link SyncXlvbConfigS2CPacket} 同名说明）。 */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept(List<BlockPos> positions) {
            com.xlxyvergil.xlvergilbaubles.client.HighlightSkillKeys.LOOTR.setLootr(positions);
        }
    }
}
