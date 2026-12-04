package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 真我结界状态同步（S2C）。
 *
 * <p>载荷 = 佩戴者实体 id + 剩余 tick + 半径。旧实现只发前两项、半径由客户端读
 * 自己的配置文件算 —— 那正是「两套真值」的来源：服务端把半径改成 96，客户端仍然
 * 按本地 64 画圈。这里把半径一起下发，客户端只负责画，不负责算。</p>
 *
 * @param entityId       佩戴者实体 id（客户端据此定位玩家，人死了/走了就找不到）
 * @param remainingTicks 剩余 tick；&lt;= 0 表示结界已结束（客户端据此删除并停止绘制）
 * @param radiusCenti    半径，单位「百分之一格」（{@link XlvbNet#encodeRadius(double)} 编码）
 */
public record SyncZhenWoBarrierS2CPacket(int entityId, int remainingTicks, int radiusCenti) {

    /** 半径硬上限（格）：与配置 defineInRange 的上界一致，超出视为畸形包。 */
    public static final double MAX_RADIUS = 512.0D;

    /** VarInt 编码后半径字段的最大值（百分之一格）。 */
    private static final int MAX_RADIUS_CENTI = (int) Math.round(MAX_RADIUS * 100.0D);

    public double radius() {
        return this.radiusCenti / 100.0D;
    }

    public static void encode(SyncZhenWoBarrierS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.entityId);
        buf.writeVarInt(Math.max(packet.remainingTicks, 0));
        buf.writeVarInt(Math.max(0, Math.min(packet.radiusCenti, MAX_RADIUS_CENTI)));
    }

    public static SyncZhenWoBarrierS2CPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        int remainingTicks = buf.readVarInt();
        int radiusCenti = buf.readVarInt();
        if (radiusCenti > MAX_RADIUS_CENTI) {
            Xlvergilbaubles.LOGGER.debug("Clamped barrier radius {} -> {} (centi)", radiusCenti, MAX_RADIUS_CENTI);
            radiusCenti = MAX_RADIUS_CENTI;
        }
        return new SyncZhenWoBarrierS2CPacket(entityId, remainingTicks, radiusCenti);
    }

    public static void handle(SyncZhenWoBarrierS2CPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientSink.accept(packet.entityId, packet.remainingTicks, packet.radiusCenti)));
        ctx.setPacketHandled(true);
    }

    /** 客户端落地口（类加载隔离，见 {@link SyncXlvbConfigS2CPacket} 同名说明）。 */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept(int entityId, int remainingTicks, int radiusCenti) {
            com.xlxyvergil.xlvergilbaubles.client.ZhenWoBarrierClientData.set(entityId, remainingTicks, radiusCenti / 100.0D);
        }
    }
}
