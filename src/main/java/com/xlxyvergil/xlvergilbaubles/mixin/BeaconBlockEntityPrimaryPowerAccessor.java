package com.xlxyvergil.xlvergilbaubles.mixin;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 给 {@link BeaconBlockEntity} 开一个「读已选主效果」的窄口子。
 *
 * <p><b>为什么需要</b>：祭坛仪式的三个前提之一是「信标被玩家激活过（在信标 GUI 里选过效果）」。
 * 1.20.1 的 {@code BeaconBlockEntity} 没有任何公开 getter 能读出这件事：
 * {@code getBeamSections()} 是渲染器用的光柱分段、服务端侧恒为空，拿它判断会让仪式在专用
 * 服务器上永远起不来；{@code levels} 只表示金字塔等级，与是否选过效果无关。</p>
 *
 * <p><b>为什么不用反射</b>：旧实现在 {@code AltarStructure} 里用
 * {@code BeaconBlockEntity.class.getDeclaredField("primaryPower")} 读字段。开发环境是 mojmap，
 * 名字对得上；正式环境字段名是 SRG 名 {@code f_58670_}，{@code getDeclaredField} 直接抛
 * {@code NoSuchFieldException}，句柄被置 null，下一次 {@code Field#get} 就是
 * {@code NullPointerException: "primaryPower" is null} —— 表现为「整合包服务器里右键祭坛
 * 静默失败、日志刷 Failed to handle packet ServerboundUseItemOnPacket」。
 * {@code @Accessor} 走 Mixin 的 refmap，dev 与 reobf 之后都能解析，构建产物里的
 * {@code xlvergilbaubles.refmap.json} 就是它真的挂上的证据。</p>
 *
 * <p><b>范围</b>：只暴露 getter。写回（{@code resetBeacon}）仍走「原地重建信标方块」，
 * 不碰这两个字段。</p>
 */
@Mixin(BeaconBlockEntity.class)
public interface BeaconBlockEntityPrimaryPowerAccessor {

    /** 玩家在信标 GUI 里选的主效果；{@code null} 表示这座信标还没被激活。 */
    @Accessor("primaryPower")
    MobEffect xlvb$getPrimaryPower();
}
