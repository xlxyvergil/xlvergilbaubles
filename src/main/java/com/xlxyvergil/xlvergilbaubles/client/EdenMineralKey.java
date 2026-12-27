package com.xlxyvergil.xlvergilbaubles.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 伊甸系列「矿物牵引」技能键（仅客户端，Forge 1.20.1）。
 *
 * <p>默认 <b>V</b>：与真我结界的默认键相同，同时满足两项技能条件时一次按键会同时发出两个包
 * （各自冷却独立记账）。这是需求指定的默认键，玩家可在按键设置里改。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EdenMineralKey {

    /** 矿物牵引键：默认 V。 */
    public static final KeyMapping ACTIVATE = new KeyMapping(
            "key.xlvergilbaubles.eden_mineral",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_V,
            "key.categories.xlvergilbaubles");

    private EdenMineralKey() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ACTIVATE);
    }

    /** 抽干本 tick 排队的所有点击。 */
    public static boolean drainClick() {
        boolean pressed = false;
        while (ACTIVATE.consumeClick()) {
            pressed = true;
        }
        return pressed;
    }
}
