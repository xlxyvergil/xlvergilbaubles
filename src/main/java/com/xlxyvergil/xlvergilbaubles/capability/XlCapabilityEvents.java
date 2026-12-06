package com.xlxyvergil.xlvergilbaubles.capability;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.neoforged.bus.api.IEventBus;

/**
 * S13 数据附件（data attachment）的注册收口。
 *
 * <p><b>1.21.1 的改动</b>：NeoForge 删除了旧的 {@code Capability} 体系
 * （{@code Capability}/{@code ICapabilityProvider}/惰性能力包装/{@code RegisterCapabilitiesEvent}
 * 与 {@code AttachCapabilitiesEvent} 一整套），实体级持久数据改用 data attachment。
 * 附件不再需要「挂载」这一步 —— 类型注册进 {@code NeoForgeRegistries.ATTACHMENT_TYPES} 之后，
 * 任何 {@code IAttachmentHolder}（玩家即是）都能直接 {@code getData(...)}，
 * 首次访问时由 {@code AttachmentType} 的工厂给出默认实例。</p>
 *
 * <p><b>所以本类只剩一件事</b>：把两个 {@code DeferredRegister} 挂到 mod 总线上。
 * 原来的 {@code onAttachCapabilities} 监听已随 {@code AttachCapabilitiesEvent} 一起删除，
 * {@code XlvbEvents} 里对应的 {@code addGenericListener} 调用也已移除。</p>
 *
 * <p><b>只给 Player</b>：S13 的约束是「女仆/一般生物不需要」。旧工程对所有
 * {@code LivingEntity} 挂 {@code CurioAdaptationCapability}，本工程收敛到玩家 ——
 * 这一约束现在由 {@link XlAdaptationCapability#get} 的 {@code instanceof Player} 守卫承担。</p>
 */
public final class XlCapabilityEvents {

    private XlCapabilityEvents() {
    }

    /** mod 总线：附件类型注册。必须在任何 {@code getData} 调用之前完成，所以放在主类构造器里。 */
    public static void register(IEventBus modBus) {
        XlPlayerDataCapability.ATTACHMENT_TYPES.register(modBus);
        XlAdaptationCapability.ATTACHMENT_TYPES.register(modBus);
        Xlvergilbaubles.LOGGER.info("[XLVB][attachment] 玩家附件已注册：{} / {}",
                XlPlayerDataCapability.ID, XlAdaptationCapability.ID);
    }
}
