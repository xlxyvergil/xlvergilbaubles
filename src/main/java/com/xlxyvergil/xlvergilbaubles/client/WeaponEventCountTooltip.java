package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.event.XlvbEventCounter;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WeaponEventCountTooltip {
    private WeaponEventCountTooltip() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        // 从鼠标指向的武器读已同步的安装件，不从玩家双手找同款改装件。
        for (XlvbEventCounter.EventSite site : XlvbEventCounter.sitesOn(event.getItemStack())) {
            event.getToolTip().add(Component.empty()
                    .append(site.mod().getHoverName())
                    .append(" — ")
                    .append(EventCharm.recordedProgress(XlEventVariantDefinition.eventTypeOf(site.variantId()),
                            XlvbEventCounter.count(site.mod())))
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
