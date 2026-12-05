package com.xlxyvergil.xlvergilbaubles.network;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import java.util.function.Supplier;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 渡鸦神之键「开镜蓄力清零」通知（S2C，无载荷）。
 *
 * <p>旧工程 {@code tcc/network/ResetRavenChargeS2CPacket.java} 的迁移。服务端权威的蓄力计数在
 * {@code util/AimChargeTracker}（命中即清零），客户端 HUD 自己也在本地数 tick；
 * 不发这一包，客户端就会一直画到「满」，直到松镜才掉下来 —— 服务端已经把增幅算成 0，
 * 界面却还在满格，这是旧实现明确要修的体感问题。</p>
 *
 * <p>载荷为空：清零是幂等动作，不需要携带任何值。包 id 只能追加在
 * {@link XlvbNet#register()} 末尾（见该类「顺序即包 id」的约定）。</p>
 */
public record ResetRavenChargeS2CPacket() implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<ResetRavenChargeS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "reset_raven_charge"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ResetRavenChargeS2CPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ResetRavenChargeS2CPacket decode(RegistryFriendlyByteBuf buf) {
            return ResetRavenChargeS2CPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ResetRavenChargeS2CPacket packet) {
            ResetRavenChargeS2CPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(ResetRavenChargeS2CPacket packet, FriendlyByteBuf buf) {
        // 无载荷
    }

    public static ResetRavenChargeS2CPacket decode(FriendlyByteBuf buf) {
        return new ResetRavenChargeS2CPacket();
    }

    public static void handle(ResetRavenChargeS2CPacket packet, IPayloadContext context) {
        ServerPlayer sender = context.player() instanceof ServerPlayer sp ? sp : null;
        context.enqueueWork(() -> { if (FMLEnvironment.dist.isClient()) ClientSink.accept(); });
    }

    /** 客户端落地口：类加载隔离，专服永远不会链到 {@code RavenKeyChargeHud}（带 {@code @OnlyIn(Dist.CLIENT)}）。 */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept() {
            com.xlxyvergil.xlvergilbaubles.client.RavenKeyChargeHud.resetCharge();
        }
    }
}
