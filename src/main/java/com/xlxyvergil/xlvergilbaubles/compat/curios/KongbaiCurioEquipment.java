package com.xlxyvergil.xlvergilbaubles.compat.curios;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

/**
 * 空白之键的 Curios 只读查询桥。只在 {@code ModList.isLoaded("curios")} 为真时由调用方进入，
 * 没有 Curios 时本类不会被加载；空白之键自身不实现任何 Curios 接口，也不占 tcc_kb 槽。
 */
public final class KongbaiCurioEquipment {

    private KongbaiCurioEquipment() {
    }

    public static boolean slotMatches(LivingEntity entity, String slotId, ResourceLocation wanted) {
        ICuriosItemHandler inventory = CuriosApi.getCuriosInventory(entity).orElse(null);
        if (inventory == null) {
            return false;
        }
        ICurioStacksHandler handler = inventory.getCurios().get(slotId);
        if (handler == null) {
            return false;
        }
        for (int i = 0; i < handler.getSlots(); i++) {
            if (matches(handler.getStacks().getStackInSlot(i), wanted)) {
                return true;
            }
        }
        return false;
    }

    public static boolean anyMatches(LivingEntity entity, ResourceLocation wanted) {
        ICuriosItemHandler inventory = CuriosApi.getCuriosInventory(entity).orElse(null);
        if (inventory == null) {
            return false;
        }
        for (ICurioStacksHandler handler : inventory.getCurios().values()) {
            for (int i = 0; i < handler.getSlots(); i++) {
                if (matches(handler.getStacks().getStackInSlot(i), wanted)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matches(ItemStack stack, ResourceLocation wanted) {
        return stack != null && !stack.isEmpty()
                && wanted.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
}
