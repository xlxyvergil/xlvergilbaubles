package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.entity.AltarTreeEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 实体类型注册。
 *
 * <p>目前只有 {@code altar_tree}：祭坛光树的纯表现实体。它的<b>尺寸</b>刻意给 1×1×1 ——
 * 视觉范围由 {@link AltarTreeEntity#getBoundingBoxForCulling()} 放大，因为尺寸参与碰撞与
 * 实体挤压计算，给成 64×40 会让整片区域变成「不可站立」。</p>
 *
 * <p>{@code updateInterval(Integer.MAX_VALUE)}：这个实体没有需要同步的状态，每 tick 发一次
 * 位置包纯属浪费带宽。</p>
 */
public final class XlEntities {

    private XlEntities() {
    }

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,
                    Xlvergilbaubles.MODID);

    public static final RegistryObject<EntityType<AltarTreeEntity>> ALTAR_TREE =
            ENTITY_TYPES.register("altar_tree", () -> EntityType.Builder
                    .<AltarTreeEntity>of(AltarTreeEntity::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .clientTrackingRange(16)
                    .updateInterval(Integer.MAX_VALUE)
                    .build(Xlvergilbaubles.MODID + ":altar_tree"));

    /** 挂 mod 总线（DeferredRegister 必须挂 mod 事件总线）。 */
    public static void register(IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
    }
}
