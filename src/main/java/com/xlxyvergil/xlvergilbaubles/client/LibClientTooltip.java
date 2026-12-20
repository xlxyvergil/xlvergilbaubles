package com.xlxyvergil.xlvergilbaubles.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 自持的客户端 tooltip 小工具（tcclib 0.3.0 已删除旧 Curio tooltip 链后的等价替代）。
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
}
