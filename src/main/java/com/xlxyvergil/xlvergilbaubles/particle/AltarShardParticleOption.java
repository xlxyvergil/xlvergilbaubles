package com.xlxyvergil.xlvergilbaubles.particle;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 祭坛吸收期间从基座（或祭坛主槽）飞向金色核心的一枚物品碎屑。
 *
 * <p><b>为什么不用原版 {@code ParticleTypes.ITEM}：</b>原版物品粒子的水平速度只受
 * {@code 0.98} 的摩擦衰减，在它 20~29 tick 的寿命里根本降不下来 —— 初速算得再准，
 * 到核心时还剩七成以上，于是继续往前飞。要让它「到点就停」只能自己接管运动。</p>
 *
 * <p><b>本类只带数据、不带逻辑：</b>起点由 {@code sendParticles} 的坐标给出，终点
 * {@code target} 与物品 {@code stack} 随包一起发到客户端，运动全在客户端粒子类里算。
 * 服务端与客户端必须各注册一次 {@link XlParticles#ALTAR_SHARD} 才能互通。</p>
 *
 * <p><b>1.21.1 改写点</b>：1.20.1 的 {@code ParticleOptions.Deserializer}（重写
 * {@code fromCommand/fromNetwork}）已不存在，序列化完全由 {@link ParticleType} 上的
 * {@link #CODEC} 与 {@link #STREAM_CODEC} 承担；命令解析也走 codec，不再需要
 * 抛 {@code dispatcherUnknownArgument} 的占位实现。</p>
 *
 * @param stack  碎屑取样自哪种物品（决定贴图）
 * @param target 金色核心的世界坐标
 */
public record AltarShardParticleOption(ItemStack stack, Vec3 target) implements ParticleOptions {

    /**
     * 一枚碎屑从起点飞到终点所需的 tick 数。
     *
     * <p>服务端和客户端必须用同一个值：客户端靠它算插值进度，服务端靠它推算
     * 「最后一枚碎屑还要多久才散尽」，据此决定收尾淡出什么时候开始。放在这个
     * {@code common} 包里的类上，因为 {@code AltarBlockEntity} 在服务端也要读它。</p>
     */
    public static final int TRAVEL_TICKS = 12;

    /** 数据包/资源包里的序列化形式。 */
    public static final MapCodec<AltarShardParticleOption> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    ItemStack.CODEC.fieldOf("item").forGetter(AltarShardParticleOption::stack),
                    Vec3.CODEC.fieldOf("target").forGetter(AltarShardParticleOption::target)
            ).apply(instance, AltarShardParticleOption::new));

    /**
     * 网络形态：物品走 {@link ItemStack#OPTIONAL_STREAM_CODEC}（允许空槽，避免
     * 「碎屑物品刚好被取走」时崩在编码里），终点三个 double。
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, AltarShardParticleOption> STREAM_CODEC =
            StreamCodec.of(
                    (buf, option) -> {
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, option.stack());
                        buf.writeDouble(option.target().x);
                        buf.writeDouble(option.target().y);
                        buf.writeDouble(option.target().z);
                    },
                    buf -> new AltarShardParticleOption(
                            ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                            new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())));

    @Override
    public ParticleType<?> getType() {
        return XlParticles.ALTAR_SHARD.get();
    }

    /** 调试日志用的可读形式（不参与任何解析）。 */
    public String writeToString() {
        return "altar_shard";
    }

    /** 供外部判空，避免每处都写 {@code stack().isEmpty()}。 */
    public boolean isEmpty() {
        return stack.isEmpty();
    }

    /** 目标点为空坐标时（理论上不会发生）当作无效，客户端直接丢弃。 */
    public static boolean isValid(@Nullable AltarShardParticleOption option) {
        return option != null && !option.stack.isEmpty();
    }
}
