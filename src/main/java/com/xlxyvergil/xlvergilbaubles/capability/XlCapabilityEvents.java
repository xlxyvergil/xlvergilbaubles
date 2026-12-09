package com.xlxyvergil.xlvergilbaubles.capability;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * S13 能力层的接线：类型注册（mod 总线）与实例挂载（游戏总线）。
 *
 * <p><b>为什么单独一个类</b>：能力注册必须发生在 {@code RegisterCapabilitiesEvent}，
 * 而挂载在 {@code AttachCapabilitiesEvent<Entity>}，两者分属不同总线、不同时机，
 * 塞进任何一个既有的分派类都会让「谁在什么时候注册了能力」这件事变得不可检索。
 * 注册入口仍然只有 {@code XlvbEvents.register} 一处（游戏总线）与主类构造器一处
 * （mod 总线由 {@link #register(IEventBus)} 收口）。</p>
 *
 * <p><b>只挂 Player</b>：S13 的约束是「女仆/一般生物不需要」。旧工程对所有
 * {@code LivingEntity} 挂 {@code CurioAdaptationCapability}，本工程收敛到玩家。</p>
 */
public final class XlCapabilityEvents {

    private XlCapabilityEvents() {
    }

    /** mod 总线：能力类型注册。必须在任何 {@code getCapability} 调用之前完成，所以放在主类构造器里。 */
    public static void register(IEventBus modBus) {
        modBus.addListener(XlCapabilityEvents::onRegisterCapabilities);
    }

    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(XlPlayerDataCapability.Handler.class);
        event.register(XlAdaptationCapability.Handler.class);
        Xlvergilbaubles.LOGGER.info("[XLVB][capability] 玩家能力已注册：{} / {}",
                XlPlayerDataCapability.ID, XlAdaptationCapability.ID);
    }

    /** 游戏总线：给每个 LivingEntity 挂两份能力（旧工程同样挂在所有 LivingEntity 上，女仆也吃适应）。 */
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (!(event.getObject() instanceof LivingEntity)) {
            return;
        }
        event.addCapability(XlPlayerDataCapability.ID, new XlPlayerDataCapability.Provider());
        event.addCapability(XlAdaptationCapability.ID, new XlAdaptationCapability.Provider());
    }
}
