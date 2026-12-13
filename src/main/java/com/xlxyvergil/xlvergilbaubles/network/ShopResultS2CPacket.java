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
 * <p>只传两样：是否成功、失败原因码。<b>不传文本</b>（客户端按 code 查语言键，服务端不锁定语言），
 * <b>也不传余额</b> —— 余额由客户端按目录里的货币自己数背包，多货币下才有意义
 * （与 TaczCurios 同口径）。</p>
 */
public record ShopResultS2CPacket(boolean success, int code) {

    /** 成功。 */
    public static final int CODE_OK = 0;
    /** 货币不够。 */
    public static final int CODE_NOT_ENOUGH = 1;
    /** 背包塞不下（当前实现走「掉在脚下」，保留该码给未来使用）。 */
    public static final int CODE_FULL = 2;
    /** 请求非法（商品 id 未知 / 数量非法 / 菜单已失效）。 */
    public static final int CODE_INVALID = 3;
    /** 服务端内部失败（变体定义缺失、Registry 查不到宿主等）。 */
    public static final int CODE_FAILED = 4;

    public static void encode(ShopResultS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.success());
        buf.writeVarInt(packet.code());
    }

    public static ShopResultS2CPacket decode(FriendlyByteBuf buf) {
        return new ShopResultS2CPacket(buf.readBoolean(), buf.readVarInt());
    }

    public static void handle(ShopResultS2CPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> XlShopClientHandler.handleResult(packet.success(), packet.code())));
        ctx.setPacketHandled(true);
    }
}
