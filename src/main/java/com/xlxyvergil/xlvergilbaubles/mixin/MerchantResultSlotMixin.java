package com.xlxyvergil.xlvergilbaubles.mixin;

import com.xlxyvergil.xlvergilbaubles.event.XlvbEventCurioEvents;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 村民交易的「成交」信号。
 *
 * <p><b>为什么不用 NeoForge 的事件：</b>1.21.1 的 {@code PlayerEvent} 里没有任何「交易完成」事件
 * （{@code TradeWithVillagerEvent} 不存在于这条线），而交易界面关闭、物品被拿走都是不同步的
 * 信号，只有 {@code MerchantResultSlot#onTake} 恰好等于「玩家真的付钱取货」。
 * 原版「星级商人」成就也挂在同一个方法上，口径一致。</p>
 *
 * <p>服务端才计数：{@code onTake} 在客户端也会跑（本地预测），但 {@link ServerPlayer} 判定
 * 天然把它挡在外面。</p>
 */
@Mixin(MerchantResultSlot.class)
public abstract class MerchantResultSlotMixin {

    @Inject(method = "onTake", at = @At("HEAD"))
    private void xlvb$onTrade(Player player, ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer) {
            XlvbEventCurioEvents.onTrade(serverPlayer);
        }
    }
}
