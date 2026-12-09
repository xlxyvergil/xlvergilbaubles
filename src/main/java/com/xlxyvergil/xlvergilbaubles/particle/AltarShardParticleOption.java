package com.xlxyvergil.xlvergilbaubles.particle;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;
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
 * {@code target} 与物品 {@code stack} 随包一起发到客户端，运动全在
 * {@code AltarShardParticle} 里算。服务端与客户端必须各注册一次 {@link XlParticles#ALTAR_SHARD}
 * 才能互通。</p>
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
     * {@code common} 包里的类上，是因为 {@code AltarStructureBlockEntity} 在服务端也要读它，
     * 不能引用客户端类。</p>
     */
    public static final int TRAVEL_TICKS = 12;

    /**
     * 数据包/资源包里的序列化形式。
     *
     * <p>1.20.1 的 {@code ParticleType} 是抽象类且声明了 {@code codec()}，所以这里必须
     * 提供一份；运行时的粒子包走 {@link #writeToNetwork}，不经过它。</p>
     */
    public static final Codec<AltarShardParticleOption> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    ItemStack.CODEC.fieldOf("item").forGetter(AltarShardParticleOption::stack),
                    Vec3.CODEC.fieldOf("target").forGetter(AltarShardParticleOption::target)
            ).apply(instance, AltarShardParticleOption::new));

    /** 网络与命令解析共用的反序列化器，注册时交给 {@code ParticleType} 的构造器。 */
    public static final ParticleOptions.Deserializer<AltarShardParticleOption> DESERIALIZER =
            new ParticleOptions.Deserializer<>() {
                @Override
                public AltarShardParticleOption fromCommand(ParticleType<AltarShardParticleOption> type,
                                                           StringReader reader) throws CommandSyntaxException {
                    // 本粒子只由服务端代码构造，命令里不提供简写形式
                    throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
                            .dispatcherUnknownArgument().createWithContext(reader);
                }

                @Override
                public AltarShardParticleOption fromNetwork(ParticleType<AltarShardParticleOption> type,
                                                            FriendlyByteBuf buf) {
                    return new AltarShardParticleOption(buf.readItem(),
                            new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
                }
            };

    @Override
    public ParticleType<?> getType() {
        return XlParticles.ALTAR_SHARD.get();
    }

    @Override
    public void writeToNetwork(FriendlyByteBuf buf) {
        buf.writeItem(stack);
        buf.writeDouble(target.x);
        buf.writeDouble(target.y);
        buf.writeDouble(target.z);
    }

    /**
     * 调试日志用的可读形式。
     *
     * <p>返回 {@code null} 会让原版在 {@code /particle} 之外的部分日志路径里跳过打印，
     * 这里给一个短串即可，不参与任何解析。</p>
     */
    @Override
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
