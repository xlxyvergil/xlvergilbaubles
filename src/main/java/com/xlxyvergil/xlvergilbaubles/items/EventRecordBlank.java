package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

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

    /** 只读物品自身 NBT，不推断变体或玩家状态。 */
    public static boolean isInscribed(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        return tag != null && tag.getCompound(com.xlxyvergil.xlvergilbaubles.event.XlEventWitness.TAG_EVENT_COND)
                .getBoolean(EventCharm.TAG_INSCRIBED);
    }

    /** 可安装、可计数：只读物品自身的可安装标记；标记由刻印产物或商店出货的 JSON 指定。 */
    public static boolean isReady(ResourceLocation variant, XlEventVariantDefinition definition, ItemStack stack) {
        if (variant == null || definition == null || stack == null || stack.isEmpty()) {
            return false;
        }
        return isInscribed(stack);
    }
}
