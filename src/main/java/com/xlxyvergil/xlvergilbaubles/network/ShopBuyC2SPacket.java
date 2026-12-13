package com.xlxyvergil.xlvergilbaubles.network;

import java.util.ArrayList;
import java.util.List;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopPurchaseHandler;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 → 服务端：下单。
 *
 * <p>只带「商品配方 id + 件数」：价格、货币、宿主物品、变体 id 全部由服务端用自己的目录重算，
 * 客户端说什么都不算数，否则改包就能白拿。</p>
 *
 * <p>发 id 而不是下标（与 TaczCurios 同口径）：两端目录排序即使有差异也不会买错货。
 * 商店条目本身就是原版配方，客户端直接读本端配方表，因此<b>没有目录同步包</b>。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code Supplier<NetworkEvent.Context>} + {@code ctx.getSender()}
 * 换成 {@link IPayloadContext#player()}（再 {@code instanceof ServerPlayer}）；
 * {@code ctx.enqueueWork(...)} + {@code setPacketHandled(true)} 只保留前者 ——
 * 1.21.1 的载荷处理器由 NeoForge 统一调度，没有「已处理」标志。</p>
 */
public record ShopBuyC2SPacket(List<Line> lines) implements CustomPacketPayload {

    /** 单条请求行的数量上限（防溢出货币计数）。 */
    public static final int MAX_COUNT_PER_LINE = 9999;

    /** 一次请求的最大行数：正常购物车不可能超过目录条数，这是解码阶段的结构上限。 */
    public static final int MAX_LINES = 256;

    /** 载荷类型标识。 */
    public static final CustomPacketPayload.Type<ShopBuyC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "shop_buy"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShopBuyC2SPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ShopBuyC2SPacket decode(RegistryFriendlyByteBuf buf) {
                    return ShopBuyC2SPacket.decode(buf);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, ShopBuyC2SPacket packet) {
                    ShopBuyC2SPacket.encode(packet, buf);
                }
            };

    /** 包编码前先规范化一次：空列表 / null 元素一律丢掉，避免服务端读到 null。 */
    public ShopBuyC2SPacket {
        List<Line> safe = new ArrayList<>();
        if (lines != null) {
            for (Line line : lines) {
                if (line != null) {
                    safe.add(line);
                }
            }
        }
        lines = List.copyOf(safe);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(ShopBuyC2SPacket packet, RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(packet.lines().size());
        for (Line line : packet.lines()) {
            line.encode(buf);
        }
    }

    public static ShopBuyC2SPacket decode(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_LINES) {
            throw new IllegalArgumentException("shop buy packet has " + size + " lines (max " + MAX_LINES + ")");
        }
        List<Line> decoded = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            ResourceLocation entryId = buf.readResourceLocation();
            // 数量先夹进合法区间：坏端发 0 或负数也不会让服务端进入奇怪分支。
            int count = Mth.clamp(buf.readVarInt(), 1, MAX_COUNT_PER_LINE);
            decoded.add(new Line(entryId, count));
        }
        return new ShopBuyC2SPacket(decoded);
    }

    public static void handle(ShopBuyC2SPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                XlShopPurchaseHandler.buy(player, packet.lines());
            }
        });
    }

    /**
     * 一行购买请求：商品配方 id + 件数。
     *
     * <p>价格、货币、出货物一律由服务端按 id 重新查，客户端说什么都不算数。</p>
     */
    public record Line(ResourceLocation entryId, int count) {

        public void encode(RegistryFriendlyByteBuf buf) {
            buf.writeResourceLocation(this.entryId);
            buf.writeVarInt(this.count);
        }

        public static Line decode(RegistryFriendlyByteBuf buf) {
            return new Line(buf.readResourceLocation(), buf.readVarInt());
        }
    }
}
