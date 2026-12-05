package com.xlxyvergil.xlvergilbaubles.network;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.xlvergilbaubles.highlight.HighlightSkillHandler;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Supplier;

/**
 * 探索高亮激活（C2S，无载荷）。
 *
 * <p>和另外两个技能包同一契约：客户端只发<b>意图</b>，是否真扫、扫多大范围、玩家现在到底
 * 戴没戴，全部由服务端 {@link HighlightSkillHandler#activate} 重新判定 —— 客户端改包最多
 * 让服务端白扫一次，拿不到范围外的目标。</p>
 */
public record ActivateHighlightC2SPacket() implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<ActivateHighlightC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "activate_highlight"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ActivateHighlightC2SPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ActivateHighlightC2SPacket decode(RegistryFriendlyByteBuf buf) {
            return ActivateHighlightC2SPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ActivateHighlightC2SPacket packet) {
            ActivateHighlightC2SPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(ActivateHighlightC2SPacket packet, FriendlyByteBuf buf) {
        // 无载荷
    }

    public static ActivateHighlightC2SPacket decode(FriendlyByteBuf buf) {
        return new ActivateHighlightC2SPacket();
    }

    public static void handle(ActivateHighlightC2SPacket packet, IPayloadContext context) {
        ServerPlayer sender = context.player() instanceof ServerPlayer sp ? sp : null;
        context.enqueueWork(() -> HighlightSkillHandler.activate(sender));
    }
}
