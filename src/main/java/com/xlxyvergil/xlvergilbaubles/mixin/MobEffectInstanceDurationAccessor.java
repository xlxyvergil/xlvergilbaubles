package com.xlxyvergil.xlvergilbaubles.mixin;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 给 {@link MobEffectInstance} 开一个「改剩余时长」的窄口子。
 *
 * <p><b>为什么需要</b>：气息遮蔽（{@code qi_xi_zhe_bi}）的脱战规则要求「佩戴者一出手，
 * 剩余时长立刻压到 100 tick」。旧工程直接写 {@code instance.duration = 100}，但那依赖
 * 字段可见性；1.20.1 官方映射下 {@code duration} 是 {@code private}，普通 Java 代码改不了。</p>
 *
 * <p><b>为什么不用 addEffect 重施</b>：{@code MobEffectInstance#update} 只在
 * 「新时长 &gt; 旧时长」时才覆盖，1024 tick 的实例丢一个 100 tick 上去会被静默忽略，
 * 效果等于没写。</p>
 *
 * <p><b>为什么不用反射</b>：开发环境字段名是 {@code duration}，正式环境是 SRG 名
 * {@code f_19580_}；字符串反射在 reobf 之后会静默失配。{@code @Accessor} 走 Mixin 的
 * refmap，两边都能解析 —— 构建产物里的 refmap 条目就是它真的挂上的证据。</p>
 *
 * <p><b>范围</b>：只暴露 setter，不暴露 getter、不暴露其它字段。业务侧仍通过
 * {@link MobEffectInstance#getDuration()} 读。</p>
 */
@Mixin(MobEffectInstance.class)
public interface MobEffectInstanceDurationAccessor {

    /** 直接改写剩余时长（tick）。调用方负责夹在合理范围内。 */
    @Accessor("duration")
    void xlvb$setDuration(int duration);
}
