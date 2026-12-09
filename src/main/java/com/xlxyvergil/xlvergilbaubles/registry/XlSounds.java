package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 本模组的自定义音效。
 *
 * <p>目前只有帕朵门形彩蛋的呼声 {@link #PADO_DOOR_EASTER_EGG_CRY}：从 TCC 1.5.7 迁入，
 * 资源在 {@code assets/xlvergilbaubles/sounds/pado_door_easter_egg/cry.ogg}，
 * 条目在 {@code assets/xlvergilbaubles/sounds.json}（键 {@code pado_door_easter_egg.cry}）。
 * 旧工程用 {@code TccSounds} 注册同一路径，这里只是换命名空间。</p>
 */
public final class XlSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, Xlvergilbaubles.MODID);

    /** 帕朵门形彩蛋：门/活板门/栅栏门开关时被吓死的呼声。 */
    public static final DeferredHolder<SoundEvent, SoundEvent> PADO_DOOR_EASTER_EGG_CRY = SOUND_EVENTS.register(
            "pado_door_easter_egg.cry",
            () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "pado_door_easter_egg.cry")));

    private XlSounds() {
    }

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }
}
