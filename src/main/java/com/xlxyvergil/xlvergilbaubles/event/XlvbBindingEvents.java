package com.xlxyvergil.xlvergilbaubles.event;

import com.xlxyvergil.xlvergilbaubles.items.XlBoundCurioItem;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * 配方产出的绑定触发：工作台/合成表产物由 {@link PlayerEvent.ItemCraftedEvent} 绑定到实际合成玩家。
 * 祭坛自定义配方不经过该事件，由祭坛在启动仪式算出成品时调用同一绑定入口。
 */
public final class XlvbBindingEvents {

    private XlvbBindingEvents() {
    }

    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack crafted = event.getCrafting();
        XlBoundCurioItem.bindIfNeeded(crafted, player);
    }
}
