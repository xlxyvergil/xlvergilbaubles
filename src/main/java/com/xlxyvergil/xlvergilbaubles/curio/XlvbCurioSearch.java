package com.xlxyvergil.xlvergilbaubles.curio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

/**
 * 残留 Curios 饰品（tcc_kb 空白之键 / tcc_event 事件饰品）专用的佩戴栈扫描器。
 * 由旧 tcclib {@code CurioSearchHelper} 迁入 xlvb 自持，仍然只读真正的 Curios 槽位。
 */
public final class XlvbCurioSearch {

    private static final Map<LivingEntity, Snapshot> SNAPSHOTS =
            Collections.synchronizedMap(new WeakHashMap<>());

    private XlvbCurioSearch() {
    }

    private static final class Snapshot {
        final int tick;
        final List<ItemStack> stacks;

        Snapshot(int tick, List<ItemStack> stacks) {
            this.tick = tick;
            this.stacks = stacks;
        }
    }

    public static ItemStack findFirstEquippedStack(LivingEntity livingEntity, Predicate<ItemStack> predicate) {
        if (livingEntity == null || predicate == null) {
            return ItemStack.EMPTY;
        }
        for (ItemStack stack : snapshot(livingEntity)) {
            if (predicate.test(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static List<ItemStack> equippedStacks(LivingEntity livingEntity) {
        return livingEntity == null ? List.of() : snapshot(livingEntity);
    }

    public static void forEachEquippedStack(LivingEntity livingEntity, Consumer<ItemStack> consumer) {
        if (livingEntity == null || consumer == null) {
            return;
        }
        for (ItemStack stack : snapshot(livingEntity)) {
            consumer.accept(stack);
        }
    }

    public static void invalidate(LivingEntity livingEntity) {
        if (livingEntity != null) {
            SNAPSHOTS.remove(livingEntity);
        }
    }

    public static void invalidateAll() {
        SNAPSHOTS.clear();
    }

    private static List<ItemStack> snapshot(LivingEntity livingEntity) {
        int tick = livingEntity.tickCount;
        Snapshot cached = SNAPSHOTS.get(livingEntity);
        if (cached != null && cached.tick == tick) {
            return cached.stacks;
        }
        List<ItemStack> stacks = new ArrayList<>();
        ICuriosItemHandler inv = CuriosApi.getCuriosInventory(livingEntity).orElse(null);
        if (inv != null) {
            for (var entry : inv.getCurios().entrySet()) {
                ICurioStacksHandler stacksHandler = entry.getValue();
                if (stacksHandler == null) {
                    continue;
                }
                var handler = stacksHandler.getStacks();
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack stack = handler.getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        stacks.add(stack);
                    }
                }
            }
        }
        SNAPSHOTS.put(livingEntity, new Snapshot(tick, stacks));
        return stacks;
    }
}
