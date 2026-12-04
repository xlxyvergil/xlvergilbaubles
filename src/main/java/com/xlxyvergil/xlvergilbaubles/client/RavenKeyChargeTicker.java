package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 蓄力条的服务端无关节拍器（旧工程由 {@code tcc/client/ClientEventHandler} 承担同样职责）。
 *
 * <p>{@link RavenKeyChargeHud} 本身挂的是 MOD 总线（要注册 GUI 覆盖层），拿不到
 * {@code TickEvent.ClientTickEvent}；而比例必须<b>按 tick</b>累加，不能按帧 —— 帧率越高的机器
 * 蓄力越快是最典型的错误实现。所以这里单独一个 FORGE 总线的极薄类，只做一次转调。</p>
 *
 * <p>取 {@code Phase.END}：与旧实现一致，保证同一 tick 里「开镜状态」已被 TACZ 更新过。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RavenKeyChargeTicker {

    private RavenKeyChargeTicker() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        RavenKeyChargeHud.tick();
    }
}
