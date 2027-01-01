package com.xlxyvergil.xlvergilbaubles.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvlib.compat.maid.MaidCompat;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinShopMenu;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvergilbaubles.weapon.XlvbModInstallRules;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 自持的客户端 tooltip 小工具（xlvlib 0.3.0 移除旧版 tooltip 链后的等价替代）。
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
     * tooltip 用权威来源解析：若工作台改装页正打开且悬停的改装件正安装在该页的武器上，优先从该菜单的已安装槽
     * 找同组对应逐火之蛾件；否则检查当前客户端持有者（玩家，或女仆界面绑定的女仆）主手武器。返回实际安装的
     * 逐火件副本（保留其自身 NBT，可支持未来单件成长）。独立物品栏、未持有对应武器或没有实际配对件时返回空栈。
     *
     * <p>{@code flameMothType} 为逐火之蛾<b>行为类型</b>（{@code XlBoundModItem} 的子类，如 {@code Kalpas.class}），
     * 不是物品类：已安装件的主机身份由变体 id 对应的行为对象承载，配对判定走
     * {@link XlvbModLookup#hasBehavior}；返回的仍是实际安装件栈。</p>
     */
    public static ItemStack resolveInstalledPair(ItemStack stack, Class<?> flameMothType) {
        if (stack == null || stack.isEmpty() || flameMothType == null) {
            return ItemStack.EMPTY;
        }
        int group = XlvbModInstallRules.groupOf(stack);
        if (group == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack fromWorkbench = resolvePairFromOpenWorkbench(stack, flameMothType, group);
        if (!fromWorkbench.isEmpty()) {
            return fromWorkbench;
        }
        LivingEntity wearer = resolveWearer(stack);
        if (wearer == null) {
            return ItemStack.EMPTY;
        }
        return findPairedFlameMoth(InstalledWeaponMods.installedOn(wearer.getMainHandItem()), flameMothType, group);
    }

    /**
     * 工作台改装页悬停的是左侧武器槽绑定武器上的已安装件：从客户端菜单镜像的已安装槽里找同组逐火之蛾件。
     * 工具提示的物品不在该菜单已安装槽里（同物品同变体）时返回空栈，继续走主手持有者解析。
     * {@code flameMothType} 为逐火之蛾行为类型（不是物品类）。
     */
    private static ItemStack resolvePairFromOpenWorkbench(ItemStack stack, Class<?> flameMothType, int group) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || !(mc.player.containerMenu instanceof TeshinShopMenu menu)) {
            return ItemStack.EMPTY;
        }
        boolean tooltipIsInstalled = false;
        ItemStack paired = ItemStack.EMPTY;
        var installed = menu.installedModsContainer();
        for (int i = 0; i < installed.getContainerSize(); i++) {
            ItemStack mod = installed.getItem(i);
            if (mod.isEmpty()) {
                continue;
            }
            if (isSameModVariant(mod, stack)) {
                tooltipIsInstalled = true;
            }
            if (paired.isEmpty() && XlvbModLookup.hasBehavior(mod, flameMothType)
                    && XlvbModInstallRules.groupOf(mod) == group) {
                paired = mod;
            }
        }
        return tooltipIsInstalled ? paired : ItemStack.EMPTY;
    }

    /** 在已安装件中找同组、且行为类型为 {@code flameMothType}（行为类型，不是物品类）的逐火之蛾件。 */
    private static ItemStack findPairedFlameMoth(List<InstalledWeaponMod> installed, Class<?> flameMothType, int group) {
        for (InstalledWeaponMod entry : installed) {
            ItemStack candidate = entry.stack();
            if (XlvbModLookup.hasBehavior(candidate, flameMothType)
                    && XlvbModInstallRules.groupOf(candidate) == group) {
                return candidate;
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean isSameModVariant(ItemStack a, ItemStack b) {
        if (a.getItem() != b.getItem() || !(a.getItem() instanceof WeaponModItem item)) {
            return false;
        }
        WeaponModProfile pa = item.profileOf(a);
        WeaponModProfile pb = item.profileOf(b);
        return pa != null && pb != null && pa.variantId().equals(pb.variantId());
    }
}
