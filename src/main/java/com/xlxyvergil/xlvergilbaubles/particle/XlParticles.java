package com.xlxyvergil.xlvergilbaubles.particle;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 本模组的自定义粒子类型。
 *
 * <p>{@link #ALTAR_SHARD}（祭坛吸收期间的物品碎屑）必须做成自定义类型：原版
 * {@code ParticleTypes.ITEM} 的运动完全由粒子自己决定，外部拿不到任何控制权。</p>
 *
 * <p><b>1.21.1 形态</b>：{@code ParticleType} 仍是抽象类，但只留一个 {@code MapCodec}
 * 抽象方法——匿名子类覆写 {@code codec()} 交出数据包/资源包形态即可注册，
 * 1.20.1 那种「另传一个 {@code ParticleOptions.Deserializer}」的写法已不存在。
 * 网络形态由粒子类型自己的 {@code StreamCodec} 承担（见
 * {@link AltarShardParticleOption#STREAM_CODEC}）。</p>
 */
public final class XlParticles {

    /** 粒子类型注册器。 */
    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, Xlvergilbaubles.MODID);

    /**
     * 祭坛碎屑：一枚带物品贴图的粒子，沿直线飞向金色核心。
     *
     * <p>{@code overrideLimiter = false}：它要走 12 tick、飞 5~8 格，若被粒子距离限制
     * （默认 32 格）裁掉，远处玩家会看到「材料凭空消失」，而不是「被吸进核心」。</p>
     */
    public static final DeferredHolder<ParticleType<?>, ParticleType<AltarShardParticleOption>> ALTAR_SHARD =
            PARTICLE_TYPES.register("altar_shard",
                    () -> new ParticleType<AltarShardParticleOption>(false) {
                        @Override
                        public MapCodec<AltarShardParticleOption> codec() {
                            return AltarShardParticleOption.CODEC;
                        }

                        @Override
                        public StreamCodec<RegistryFriendlyByteBuf, AltarShardParticleOption> streamCodec() {
                            return AltarShardParticleOption.STREAM_CODEC;
                        }
                    });

    private XlParticles() {
    }

    /** 挂 mod 总线；服务端与客户端都要认这个 id，所以不分侧。 */
    public static void register(IEventBus modBus) {
        PARTICLE_TYPES.register(modBus);
    }
}
