package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.entity.AltarTreeEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 实体类型注册。
 *
 * <p>阶段 2 补 {@code altar_tree}（祭坛光树的纯表现实体）：尺寸刻意给 1×1×1，
 * 视觉范围由实体自己的 {@code getBoundingBoxForCulling()} 放大 —— 尺寸参与碰撞与实体挤压计算，
 * 给成 64×40 会让整片区域变成「不可站立」。</p>
 *
 * <p>{@code updateInterval = Integer.MAX_VALUE}：实体位置永不变化，没有任何可同步的状态；
 * {@code clientTrackingRange} 给 16 格，光树只在仪式现场可见。</p>
 *
 * <p>注册表 id 用 {@link Registries#ENTITY_TYPE}（{@code minecraft:entity_type}）；
 * 1.20.1 的 {@code ForgeRegistries.ENTITY_TYPES} 在 1.21.1 已无对应物。</p>
 */
public final class XlEntities {

    /** 实体类型注册器。 */
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Xlvergilbaubles.MODID);

    /** 祭坛光树。 */
    public static final DeferredHolder<EntityType<?>, EntityType<AltarTreeEntity>> ALTAR_TREE =
            ENTITY_TYPES.register("altar_tree", () -> EntityType.Builder
                    .<AltarTreeEntity>of(AltarTreeEntity::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .clientTrackingRange(16)
                    .updateInterval(Integer.MAX_VALUE)
                    .build("altar_tree"));

    private XlEntities() {
    }

    /** 挂 mod 总线（DeferredRegister 必须挂 mod 事件总线）。 */
    public static void register(IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
    }
}
