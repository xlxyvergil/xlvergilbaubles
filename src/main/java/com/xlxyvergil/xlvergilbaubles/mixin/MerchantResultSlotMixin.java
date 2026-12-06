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
 * 村民交易成功时给 {@code trade} 计数 +1。
 *
 * <p><b>为什么必须 mixin：</b>1.20.1 Forge 没有「交易完成」事件 —— {@code VillagerTradesEvent}
 * 是注册期事件，只在数据包加载时触发一次。{@code MerchantResultSlot#onTake} 是交易产物被玩家
 * 取走的唯一出口，交易成功才会走到这里（普通开界面、只看不买都不会）。</p>
 *
 * <p>注入 {@code HEAD} 而不是 {@code TAIL}：TAIL 时产物已经从槽里清空，拿不到交易的物品本身；
 * HEAD 时 {@code stack} 参数就是产物，将来要按产物过滤（{@code item:} / {@code item_tag:}）也够用。</p>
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
