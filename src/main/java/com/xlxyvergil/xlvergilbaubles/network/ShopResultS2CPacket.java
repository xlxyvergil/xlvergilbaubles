package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端：购买结果。
 *
 * <p>只传两样：是否成功、失败原因码。<b>不传文本</b>（客户端按 code 查语言键，服务端不锁定语言），
 * <b>也不传余额</b> —— 余额由客户端按目录里的货币自己数背包，多货币下才有意义
 * （与 TaczCurios 同口径）。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)} 换成
 * {@code IPayloadContext#enqueueWork} + {@link FMLEnvironment#dist} + 私有 {@link ClientSink}
 * 内部类（类加载隔离：专用服务器永远不会链接 {@code client.XlShopClientHandler}）。</p>
 */
public record ShopResultS2CPacket(boolean success, int code) implements CustomPacketPayload {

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

    /** 载荷类型标识。 */
    public static final CustomPacketPayload.Type<ShopResultS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "shop_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopResultS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ShopResultS2CPacket decode(RegistryFriendlyByteBuf buf) {
                    return ShopResultS2CPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ShopResultS2CPacket packet) {
                    ShopResultS2CPacket.encode(packet, buf);
                }
            };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(ShopResultS2CPacket packet, RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(packet.success());
        buf.writeVarInt(packet.code());
    }

    public static ShopResultS2CPacket decode(RegistryFriendlyByteBuf buf) {
        return new ShopResultS2CPacket(buf.readBoolean(), buf.readVarInt());
    }

    public static void handle(ShopResultS2CPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                ClientSink.handleResult(packet.success(), packet.code());
            }
        });
    }

    /**
     * 客户端落地口，单独一个私有内部类做类加载隔离：只有真正在客户端执行到这里，
     * 才会去链接 {@code client.XlShopClientHandler}。
     */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void handleResult(boolean success, int code) {
            com.xlxyvergil.xlvergilbaubles.client.XlShopClientHandler.handleResult(success, code);
        }
    }
}
