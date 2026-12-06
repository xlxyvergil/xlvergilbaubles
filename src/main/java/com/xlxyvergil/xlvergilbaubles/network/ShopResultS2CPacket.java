package com.xlxyvergil.xlvergilbaubles.network;

import java.util.function.Supplier;

import com.xlxyvergil.xlvergilbaubles.client.XlShopClientHandler;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * 服务端 → 客户端：购买结果。
 *
 * <p>传三样东西：是否成功、失败原因码、结算后玩家背包里的下界合金碎片总数。
 * <b>不传文本</b>：只传 code，客户端按 code 查语言键 —— 服务端不锁定语言版本。</p>
 *
 * <p>与骨架原计划（{@code boolean + String messageKey}）的差异：按宿主指令改成
 * {@code boolean + int code + int newBalance}。好处是界面能立刻显示扣款后的余额，
 * 不必等容器同步；代价是多一个 varint。</p>
 */
public record ShopResultS2CPacket(boolean success, int code, int newBalance) {

    /** 成功。 */
    public static final int CODE_OK = 0;
    /** 下界合金碎片不够。 */
    public static final int CODE_NOT_ENOUGH = 1;
    /** 背包塞不下（当前实现走「掉在脚下」，保留该码给未来使用）。 */
    public static final int CODE_FULL = 2;
    /** 请求非法（下标越界 / 数量非法 / 菜单已失效）。 */
    public static final int CODE_INVALID = 3;
    /** 服务端内部失败（变体定义缺失、Registry 查不到宿主等）。 */
    public static final int CODE_FAILED = 4;

    public static void encode(ShopResultS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.success());
        buf.writeVarInt(packet.code());
        buf.writeVarInt(packet.newBalance());
    }

    public static ShopResultS2CPacket decode(FriendlyByteBuf buf) {
        return new ShopResultS2CPacket(buf.readBoolean(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(ShopResultS2CPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> XlShopClientHandler.handleResult(packet.success(), packet.code(), packet.newBalance())));
        ctx.setPacketHandled(true);
    }
}
