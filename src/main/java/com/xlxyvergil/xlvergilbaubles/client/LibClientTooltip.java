package com.xlxyvergil.xlvergilbaubles.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvergilbaubles.weapon.XlvbModInstallRules;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 自持的客户端 tooltip 小工具（tcclib 0.3.0 已删除旧饰品 tooltip 链后的等价替代）。
 */
public final class LibClientTooltip {

    public static final String DEFAULT_LANG_PREFIX = "tooltip.xlvergilbaubles";

    @FunctionalInterface
    public interface TooltipExtension {
        void append(ItemStack stack, TooltipBuilder builder);
    }

    private static final List<TooltipExtension> EXTENSIONS = new CopyOnWriteArrayList<>();

    private LibClientTooltip() {
    }

    public static void registerExtension(TooltipExtension extension) {
        if (extension != null && !EXTENSIONS.contains(extension)) {
            EXTENSIONS.add(extension);
        }
    }

    public static void unregisterExtension(TooltipExtension extension) {
        EXTENSIONS.remove(extension);
    }

    public static void clearExtensions() {
        EXTENSIONS.clear();
    }

    public static void extraLines(ItemStack stack, TooltipBuilder builder) {
        for (TooltipExtension extension : EXTENSIONS) {
            try {
                extension.append(stack, builder);
            } catch (RuntimeException ignored) {
                // 单个扩展异常不影响其余 tooltip 行
            }
        }
    }

    /**
     * 渲染动态数值时解析当前持有者：客户端玩家（或女仆界面绑定的女仆）主手武器的已安装件里
     * 有同一物品、同一变体的模块，才认为「正被持有」；否则返回 null，动态行按 0 预览。
     */
    @Nullable
    public static LivingEntity resolveWearer(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || stack == null || stack.isEmpty()) {
            return null;
        }
        if (!(stack.getItem() instanceof WeaponModItem item)) {
            return null;
        }
        WeaponModProfile wanted = item.profileOf(stack);
        if (wanted == null) {
            return null;
        }
        LivingEntity maid = MaidCompat.resolveScreenMaid(mc.screen);
        if (maid != null && isEquippedWith(maid, item, wanted.variantId())) {
            return maid;
        }
        Player player = mc.player;
        if (player != null && isEquippedWith(player, item, wanted.variantId())) {
            return player;
        }
        return null;
    }

    private static boolean isEquippedWith(LivingEntity entity, WeaponModItem item, String variantId) {
        for (InstalledWeaponMod installed : InstalledWeaponMods.installedOn(entity.getMainHandItem())) {
            ItemStack mod = installed.stack();
            if (mod.getItem() != item) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(mod);
            if (profile != null && variantId.equals(profile.variantId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * tooltip 用权威来源解析：仅当当前客户端持有者（玩家，或女仆界面绑定的女仆）主手武器确实安装了与本栈
     * 同物品、同变体的神之键，且同一把武器上还实际安装了同组的对应逐火之蛾改装件时，返回那把武器 NBT 里
     * 实际安装的逐火件副本（保留其自身 NBT，可支持未来单件成长）。独立物品栏、未持有对应武器或没有实际
     * 配对件时返回空栈；调用方不得退回配置默认值猜具体数值。
     */
    public static ItemStack resolveInstalledPair(ItemStack stack, Class<?> flameMothType) {
        if (stack == null || stack.isEmpty() || flameMothType == null) {
            return ItemStack.EMPTY;
        }
        LivingEntity wearer = resolveWearer(stack);
        if (wearer == null) {
            return ItemStack.EMPTY;
        }
        int group = XlvbModInstallRules.groupOf(stack);
        if (group == 0) {
            return ItemStack.EMPTY;
        }
        for (InstalledWeaponMod installed : InstalledWeaponMods.installedOn(wearer.getMainHandItem())) {
            ItemStack candidate = installed.stack();
            if (flameMothType.isInstance(candidate.getItem())
                    && XlvbModInstallRules.groupOf(candidate) == group) {
                return candidate;
            }
        }
        return ItemStack.EMPTY;
    }
}
