package com.xlxyvergil.xlvergilbaubles.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMods;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 武器改装件的「当前生效件」查询入口：只读实体主手武器上的 {@code xlvlib_mods} 安装列表。
 *
 * <p>事件分派层统一通过本类查询主手武器上已安装的 xlvb 改装件。返回的栈是反序列化副本，只读；
 * 要改安装件 NBT 必须走 {@link InstalledWeaponMods#update}。</p>
 */
public final class XlvbModLookup {

    private XlvbModLookup() {
    }

    public static ItemStack findFirstEquippedStack(LivingEntity entity, Predicate<ItemStack> predicate) {
        if (entity == null || predicate == null) {
            return ItemStack.EMPTY;
        }
        return findInstalledStack(entity.getMainHandItem(), predicate);
    }

    /**
     * 按键技能专用的双持查询：先查主手武器，再查副手武器，返回第一个命中的已安装改装件副本。
     * 主手优先保证同款改装件同时装在两手时仍按主手档位结算；不改变其他只读主手的被动查询口径。
     */
    public static ItemStack findFirstHeldStack(LivingEntity entity, Predicate<ItemStack> predicate) {
        if (entity == null || predicate == null) {
            return ItemStack.EMPTY;
        }
        ItemStack main = findInstalledStack(entity.getMainHandItem(), predicate);
        if (!main.isEmpty()) {
            return main;
        }
        ItemStack off = entity.getOffhandItem();
        if (off.isEmpty() || off == entity.getMainHandItem()) {
            return ItemStack.EMPTY;
        }
        return findInstalledStack(off, predicate);
    }

    private static ItemStack findInstalledStack(ItemStack weapon, Predicate<ItemStack> predicate) {
        if (weapon == null || weapon.isEmpty()) {
            return ItemStack.EMPTY;
        }
        for (InstalledWeaponMod installed : InstalledWeaponMods.installedOn(weapon)) {
            ItemStack stack = installed.stack();
            if (predicate.test(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** 行为分发：按完整定义 ID 取得 XLVB 家族行为（仅有效可安装卡）。 */
    public static com.xlxyvergil.xlvergilbaubles.items.XlBoundModItem behaviorOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof com.xlxyvergil.xlvlib.weapon.api.WeaponModItem item)) {
            return null;
        }
        if (item.profileOf(stack) == null) {
            return null;
        }
        net.minecraft.resources.ResourceLocation id = com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(stack);
        return id != null && com.xlxyvergil.xlvlib.weapon.api.VariantBehaviors.get(id)
                instanceof com.xlxyvergil.xlvergilbaubles.items.XlBoundModItem behavior ? behavior : null;
    }

    /**
     * 行为类型判断：已安装改装件栈当前生效的行为是否为 {@code behaviorType} 的实例。
     *
     * <p>安装件的主机身份由变体 id 对应的行为对象承载，不是由 {@code getItem()} 的物品类承载；
     * 因此这里按行为对象判类型，而不是按物品类判。{@code behaviorType} 传的是行为类
     * （{@code XlBoundModItem} 的子类，如 {@code Kalpas.class}），不是物品类。</p>
     *
     * @param stack        待检查的已安装改装件栈（可为 {@code null}）
     * @param behaviorType 目标行为类型（不是物品类）
     * @return 行为对象存在且属于该类型时为 {@code true}；空栈、无有效变体或类型为空时为 {@code false}
     */
    public static boolean hasBehavior(ItemStack stack, Class<?> behaviorType) {
        return behaviorType != null && behaviorType.isInstance(behaviorOf(stack));
    }

    public static List<ItemStack> equippedStacks(LivingEntity entity) {
        if (entity == null) {
            return List.of();
        }
        List<InstalledWeaponMod> installed = InstalledWeaponMods.installedOn(entity.getMainHandItem());
        if (installed.isEmpty()) {
            return List.of();
        }
        List<ItemStack> stacks = new ArrayList<>(installed.size());
        for (InstalledWeaponMod mod : installed) {
            stacks.add(mod.stack());
        }
        return stacks;
    }

    public static void forEachEquippedStack(LivingEntity entity, Consumer<ItemStack> consumer) {
        if (entity == null || consumer == null) {
            return;
        }
        for (InstalledWeaponMod installed : InstalledWeaponMods.installedOn(entity.getMainHandItem())) {
            consumer.accept(installed.stack());
        }
    }

    /** 兼容旧调用点：改装件列表每次现读主手武器，不需要独立快照缓存。 */
    public static void invalidate(LivingEntity entity) {
    }

    public static void invalidateAll() {
    }
}
