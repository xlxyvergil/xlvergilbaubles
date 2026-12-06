package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端：一次购买的回执。
 *
 * <p>带 {@code newBalance}：界面不必等容器同步（下一 tick）就能立刻把余额刷新成权威值；
 * 代价是多一个 varint。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)} 换成
 * {@code IPayloadContext#enqueueWork} + {@link FMLEnvironment#dist} + 私有 {@link ClientSink}。</p>
 */
public record ShopResultS2CPacket(boolean success, int code, int newBalance) implements CustomPacketPayload {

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
        buf.writeVarInt(packet.newBalance());
    }

    public static ShopResultS2CPacket decode(RegistryFriendlyByteBuf buf) {
        return new ShopResultS2CPacket(buf.readBoolean(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(ShopResultS2CPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                ClientSink.handleResult(packet.success(), packet.code(), packet.newBalance());
            }
        });
    }

    /**
     * 客户端落地口，单独一个私有内部类做类加载隔离：专用服务器永远不会链接
     * {@code client.XlShopClientHandler}。
     */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void handleResult(boolean success, int code, int newBalance) {
            com.xlxyvergil.xlvergilbaubles.client.XlShopClientHandler.handleResult(success, code, newBalance);
        }
    }
}
