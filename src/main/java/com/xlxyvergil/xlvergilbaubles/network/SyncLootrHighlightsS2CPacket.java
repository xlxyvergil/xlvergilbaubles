package com.xlxyvergil.xlvergilbaubles.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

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
 * <p>空列表是<b>合法且有意义</b>的载荷：切走对应武器、刚开完箱子、换维度都会发空表，
 * 客户端据此把绿/蓝框立刻清掉，而不是等 30 秒自然过期。</p>
 *
 * @param positions 世界坐标（服务端扫描结果）
 */
public record SyncLootrHighlightsS2CPacket(List<BlockPos> positions) {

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

    public static void handle(SyncLootrHighlightsS2CPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientSink.accept(packet.positions)));
        ctx.setPacketHandled(true);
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
