package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.highlight.HighlightSkillHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 探索高亮激活（C2S，无载荷）。
 *
 * <p>和另外两个技能包同一契约：客户端只发<b>意图</b>，是否真扫、扫多大范围、玩家现在到底
 * 是否手持对应武器，全部由服务端 {@link HighlightSkillHandler#activate} 重新判定 —— 客户端改包最多
 * 让服务端白扫一次，拿不到范围外的目标。</p>
 */
public record ActivateHighlightC2SPacket() {

    public static void encode(ActivateHighlightC2SPacket packet, FriendlyByteBuf buf) {
        // 无载荷
    }

    public static ActivateHighlightC2SPacket decode(FriendlyByteBuf buf) {
        return new ActivateHighlightC2SPacket();
    }

    public static void handle(ActivateHighlightC2SPacket packet, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> HighlightSkillHandler.activate(ctx.getSender()));
        ctx.setPacketHandled(true);
    }
}
