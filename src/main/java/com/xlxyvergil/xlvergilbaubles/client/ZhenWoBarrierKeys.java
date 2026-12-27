package com.xlxyvergil.xlvergilbaubles.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 真我结界的键位（仅客户端，MOD 总线只用于注册）。
 *
 * <p>整个类只在 {@link Dist#CLIENT} 下被 FML 的事件扫描加载：专用服务器上
 * {@code @Mod.EventBusSubscriber(value = Dist.CLIENT)} 会被直接跳过，因此这里出现
 * {@code InputConstants} / {@link KeyMapping} 这类客户端类型是安全的。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ZhenWoBarrierKeys {

    /** 结界键：默认 V（沿用旧工程习惯）。 */
    public static final KeyMapping ACTIVATE = new KeyMapping(
            "key.xlvergilbaubles.activate_zhen_wo_barrier",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_V,
            "key.categories.xlvergilbaubles");

    private ZhenWoBarrierKeys() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ACTIVATE);
    }

    /**
     * 抽干本 tick 排队的所有点击。
     *
     * <p>必须把队列抽干而不是只取一次：未手持对应武器时按下的那一下若留在队列里，会等到下次
     * 切回武器（甚至下次进世界）才补触发，表现为「莫名其妙自己开了结界」。</p>
     */
    public static boolean drainClick() {
        boolean pressed = false;
        while (ACTIVATE.consumeClick()) {
            pressed = true;
        }
        return pressed;
    }
}
