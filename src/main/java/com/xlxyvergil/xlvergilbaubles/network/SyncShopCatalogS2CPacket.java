package com.xlxyvergil.xlvergilbaubles.network;

import java.util.List;
import java.util.function.Supplier;

import com.xlxyvergil.xlvergilbaubles.shop.XlShopCatalog;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopClientCatalog;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopEntry;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * 服务端 → 客户端：整份泰辛商店目录。
 *
 * <p>目录来自数据包（{@code event_*.json} 的 {@code shopPrice}），只能在服务端算出来，
 * 载荷是「宿主物品注册名 + 变体全 id + 价格」，编码与 {@link XlShopCatalog#writeTo} 同源。
 *
 * <p><b>为什么单独发包</b>：菜单只带一个 {@code BlockPos}，目录不属于菜单状态；放在自己包里
 * 就能在多个界面/多次开屏之间复用，也方便以后做「/reload 后热更新已开界面」。</p>
 */
public record SyncShopCatalogS2CPacket(List<XlShopEntry> entries) {

    public SyncShopCatalogS2CPacket {
        entries = entries == null ? List.of() : List.copyOf(entries);
    }

    public static void encode(SyncShopCatalogS2CPacket packet, FriendlyByteBuf buf) {
        XlShopCatalog.writeEntries(buf, packet.entries());
    }

    public static SyncShopCatalogS2CPacket decode(FriendlyByteBuf buf) {
        return new SyncShopCatalogS2CPacket(XlShopCatalog.readFrom(buf));
    }

    public static void handle(SyncShopCatalogS2CPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> XlShopClientCatalog.apply(packet.entries())));
        ctx.setPacketHandled(true);
    }
}
