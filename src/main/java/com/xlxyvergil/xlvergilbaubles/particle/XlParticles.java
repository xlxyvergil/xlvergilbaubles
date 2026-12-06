package com.xlxyvergil.xlvergilbaubles.particle;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 本模组的自定义粒子类型。
 *
 * <p>目前只有一个 {@link #ALTAR_SHARD}：祭坛吸收期间的物品碎屑。它必须做成自定义类型，
 * 因为原版 {@code ParticleTypes.ITEM} 的运动完全由粒子自己决定，外部拿不到任何控制权；
 * 见 {@link AltarShardParticleOption} 的类注释。</p>
 *
 * <p>服务端靠 {@link AltarShardParticleOption#DESERIALIZER} 反序列化，客户端靠
 * {@code XlClientInit#onRegisterParticleProviders} 注册 {@code ParticleProvider}，
 * 两边都要认这个 id，所以本类在 {@code modBus} 上注册即可，不需要分侧。</p>
 */
public final class XlParticles {

    private XlParticles() {
    }

    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, Xlvergilbaubles.MODID);

    /**
     * 祭坛物品碎屑。
     *
     * <p>{@code overrideLimiter} 传 {@code false}：碎屑数量受客户端粒子设置约束，
     * 玩家把粒子调成「最少」时它们应当一起变少，而不是霸占画面。</p>
     */
    public static final RegistryObject<ParticleType<AltarShardParticleOption>> ALTAR_SHARD =
            PARTICLE_TYPES.register("altar_shard",
                    // ParticleType 在 1.20.1 是抽象类（1.20.5 之后才变成 record），
                    // 唯一的抽象方法是 codec()，数据包路径用不到，给个形式上的实现即可
                    () -> new ParticleType<AltarShardParticleOption>(false,
                            AltarShardParticleOption.DESERIALIZER) {
                        @Override
                        public com.mojang.serialization.Codec<AltarShardParticleOption> codec() {
                            return AltarShardParticleOption.CODEC;
                        }
                    });

    public static void register(IEventBus modBus) {
        PARTICLE_TYPES.register(modBus);
    }
}
