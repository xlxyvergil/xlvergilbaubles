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
 * <p>参考工程没有这个包（它的 {@code TccShopCatalog} 是硬编码静态表），我们的目录来自数据包，
 * 只能在服务端算出来，所以必须有这么一跳。载荷就是「宿主物品注册名 + 变体全 id + 价格」，
 * 编码格式与 {@link XlShopCatalog#writeTo} 完全一致，由
 * {@link XlShopCatalog#writeEntries} / {@link XlShopCatalog#readFrom} 共用。</p>
 *
 * <p><b>为什么单独发包，而不是塞进开屏包的 writer</b>：菜单已经改成参考工程那种极简结构
 * （只读一个 {@code BlockPos}），目录不再属于菜单状态；把它放在自己包里，「客户端目录」就能
 * 在多个界面/多次开屏之间复用，也方便以后做「/reload 后给已开界面热更新」。</p>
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
