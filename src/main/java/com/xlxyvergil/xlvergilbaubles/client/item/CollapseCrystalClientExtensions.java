package com.xlxyvergil.xlvergilbaubles.client.item;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * 崩坏结晶的客户端扩展挂接（NeoForge 1.21.1 走 RegisterClientExtensionsEvent，
 * 对应 Forge 1.20.1 侧 CollapseCrystal#initializeClient 的覆写）。
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT)
public final class CollapseCrystalClientExtensions {

    private CollapseCrystalClientExtensions() {
    }

    @SubscribeEvent
    public static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return new CollapseCrystalItemRenderer();
            }
        }, XlItems.COLLAPSE_CRYSTAL.get());
    }
}
