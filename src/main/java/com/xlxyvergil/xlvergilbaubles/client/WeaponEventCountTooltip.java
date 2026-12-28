package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.event.XlvbEventCounter;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.items.EventRecordBlank;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotTooltip;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WeaponEventCountTooltip {
    private WeaponEventCountTooltip() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack hovered = event.getItemStack();
        // 槽位行由 XLVLib 统一追加；只有带可安装标记的刻印才保留。
        if (hovered.getItem() instanceof EventCharm && !EventRecordBlank.isInscribed(hovered)) {
            java.util.Set<String> slotLines = new java.util.HashSet<>();
            for (Component line : WeaponModSlotTooltip.lines(hovered)) {
                slotLines.add(line.getString());
            }
            if (!slotLines.isEmpty()) {
                event.getToolTip().removeIf(line -> slotLines.contains(line.getString()));
            }
        }
        // 从鼠标指向的武器读已同步的安装件，不从玩家双手找同款改装件。
        for (XlvbEventCounter.EventSite site : XlvbEventCounter.sitesOn(hovered)) {
            event.getToolTip().add(Component.empty()
                    .append(site.mod().getHoverName())
                    .append(" — ")
                    .append(EventCharm.recordedProgress(XlEventVariantDefinition.eventTypeOf(site.variantId()),
                            XlvbEventCounter.count(site.mod())))
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
