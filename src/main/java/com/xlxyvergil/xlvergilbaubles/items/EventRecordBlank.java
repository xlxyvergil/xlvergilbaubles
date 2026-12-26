package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 普通祭坛底材，不实现武器改装件接口，不携带计数。 */
public final class EventRecordBlank extends Item {
    private final ResourceLocation outputVariant;

    public EventRecordBlank(Properties properties, String variantPath) {
        super(properties);
        this.outputVariant = Xlvergilbaubles.id(variantPath);
    }

    public ResourceLocation outputVariant() {
        return outputVariant;
    }

    /** 旧存档里的同款无条件改装件也不能继续安装或计数。 */
    public static boolean isReady(ResourceLocation variant, XlEventVariantDefinition definition, ItemStack stack) {
        if (!Xlvergilbaubles.MODID.equals(variant.getNamespace())) {
            return true;
        }
        return switch (variant.getPath()) {
            case "event_dimension_visit" -> definition.effectiveCondition(ItemNbtHelper.getTag(stack)).dimension() != null;
            case "event_kill", "event_gunkill", "event_headshot" -> {
                CompoundTag tag = ItemNbtHelper.getTag(stack);
                yield !definition.effectiveCondition(tag).isEmpty() || definition.effectiveTarget(tag) != null;
            }
            default -> true;
        };
    }
}
