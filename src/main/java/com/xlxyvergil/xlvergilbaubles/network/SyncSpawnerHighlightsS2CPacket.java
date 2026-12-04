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
 * 刷怪笼目标列表同步（S2C）。
 *
 * <p>载荷 = 一组方块坐标。与 {@link SyncLootrHighlightsS2CPacket} 分开而不是合包：
 * 刷怪笼段不依赖 Lootr，未装 Lootr 时它照样要下发；两个包各自独立过期判断，
 * 合成一个包会让「只扫刷怪笼」的场景多带一份空表语义。</p>
 *
 * @param positions 世界坐标（服务端扫描结果）
 */
public record SyncSpawnerHighlightsS2CPacket(List<BlockPos> positions) {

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

    public static void handle(SyncSpawnerHighlightsS2CPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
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
            com.xlxyvergil.xlvergilbaubles.client.HighlightSkillKeys.SPAWNER.set(positions);
        }
    }
}
