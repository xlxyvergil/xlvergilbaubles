package com.xlxyvergil.xlvergilbaubles.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 伊甸系列（eden / cuiyao_zhi_ge / huangjin）光环技能的键位（仅客户端）。
 *
 * <p>默认 B，而不是与真我结界同一个 V：旧工程两套键默认都是 V，同时装配两件对应改装件时一次按键
 * 会同时发出两个包（各自的服务端冷却各自记账，表现为「一按两开花」）。这里分开绑定，
 * 玩家仍可自行改成同键。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EdenSeriesSkillKeys {

    /** 伊甸光环键：默认 B。 */
    public static final KeyMapping ACTIVATE = new KeyMapping(
            "key.xlvergilbaubles.activate_eden_skill",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_B,
            "key.categories.xlvergilbaubles");

    private EdenSeriesSkillKeys() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ACTIVATE);
    }

    /** 抽干本 tick 排队的所有点击（理由同 {@link ZhenWoBarrierKeys#drainClick()}）。 */
    public static boolean drainClick() {
        boolean pressed = false;
        while (ACTIVATE.consumeClick()) {
            pressed = true;
        }
        return pressed;
    }
}
