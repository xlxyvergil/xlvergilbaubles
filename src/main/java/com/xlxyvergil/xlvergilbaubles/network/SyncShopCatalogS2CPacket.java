package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.shop.XlShopCatalog;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopEntry;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * 服务端 → 客户端：整份商店目录。
 *
 * <p>只发「宿主物品注册名 + 变体全 id + 价格」三样（格式见
 * {@link XlShopCatalog#writeEntries}）：变体定义本来就随数据包同步，重复传整份 NBT
 * 只会让包变大且可能过期。空表也照发 —— 商品全部下架时必须能把客户端的旧目录覆盖成空。</p>
 *
 * <p><b>1.21.1 迁移点</b>：Forge 的 {@code SimpleChannel#registerMessage} +
 * {@code Supplier<NetworkEvent.Context>} 换成 {@link CustomPacketPayload} +
 * {@link CustomPacketPayload.Type} + {@link StreamCodec}，由 {@code XlvbNet#register}
 * 统一 {@code playToClient} 登记；{@code DistExecutor.unsafeRunWhenOn} 换成
 * {@code IPayloadContext#enqueueWork} + {@link FMLEnvironment#dist} + 私有 {@link ClientSink}
 * 内部类（与 {@code SyncXlvbConfigS2CPacket} 同一套类加载隔离写法）。</p>
 */
public record SyncShopCatalogS2CPacket(List<XlShopEntry> entries) implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<SyncShopCatalogS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "sync_shop_catalog"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncShopCatalogS2CPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public SyncShopCatalogS2CPacket decode(RegistryFriendlyByteBuf buf) {
                    return SyncShopCatalogS2CPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, SyncShopCatalogS2CPacket packet) {
                    SyncShopCatalogS2CPacket.encode(packet, buf);
                }
            };

    /** 拷贝一份只读列表，防止调用方之后改动快照。 */
    public SyncShopCatalogS2CPacket {
        entries = entries == null ? List.of() : List.copyOf(entries);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(SyncShopCatalogS2CPacket packet, RegistryFriendlyByteBuf buf) {
        XlShopCatalog.writeEntries(buf, packet.entries);
    }

    public static SyncShopCatalogS2CPacket decode(RegistryFriendlyByteBuf buf) {
        return new SyncShopCatalogS2CPacket(XlShopCatalog.readFrom(buf));
    }

    public static void handle(SyncShopCatalogS2CPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                ClientSink.accept(packet.entries);
            }
        });
    }

    /**
     * 客户端落地口，单独一个私有内部类做类加载隔离：只有真正在客户端执行到这里，
     * 才会去链接 {@code com.xlxyvergil.xlvergilbaubles.client.XlShopClientHandler}。
     */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept(List<XlShopEntry> entries) {
            com.xlxyvergil.xlvergilbaubles.client.XlShopClientHandler.accept(entries);
        }
    }
}
