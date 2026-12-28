package com.xlxyvergil.xlvergilbaubles.weapon;

import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import com.xlxyvergil.tcclib.weapon.api.WeaponModSlotChangeContext;
import com.xlxyvergil.tcclib.weapon.api.WeaponModSlotChangeHooks;

import net.minecraft.world.item.ItemStack;

/**
 * xlvb 的改装件联动卸载监听：逐火之蛾槽里的物品被取下或替换时，同一笔点击事务内联动卸载神之键槽。
 *
 * <p>安装规则已保证逐火之蛾与神之键只能同组搭配、且必须先装逐火之蛾再装神之键，所以这里不再查系列配对：
 * 只要逐火之蛾槽的旧件被取下/替换，就卸下神之键槽里的物品，原物由 TCCLib 退回玩家背包。</p>
 *
 * <p><b>卸下前检查：</b>点击前玩家主背包 + 快捷栏（0..35）必须至少有
 * {@link #REQUIRED_EMPTY_STORAGE_SLOTS} 格空位，否则返回 false 取消整笔点击（TCCLib 恢复到点击前状态，
 * 逐火之蛾留在槽里，什么都不发生）。</p>
 */
public final class XlvbModUninstallRules implements WeaponModSlotChangeHooks.Listener {

    /** 卸下逐火之蛾前，玩家主背包 + 快捷栏至少需要的空格数。 */
    public static final int REQUIRED_EMPTY_STORAGE_SLOTS = 2;

    private static final XlvbModUninstallRules LISTENER = new XlvbModUninstallRules();

    private XlvbModUninstallRules() {
    }

    /** 注册联动卸载监听；幂等。由 {@link XlvbModInstallRules#register()} 在模组公共构造期调用。 */
    public static void register() {
        WeaponModSlotChangeHooks.register(LISTENER);
    }

    /** 注销联动卸载监听（测试隔离用）；返回是否确实移除了注册。 */
    public static boolean unregister() {
        return WeaponModSlotChangeHooks.unregister(LISTENER);
    }

    @Override
    public boolean onSlotChanged(WeaponModSlotChangeContext context) {
        if (context == null) {
            return true;
        }
        int ordinal = context.ordinal();
        if (ordinal < 0 || ordinal >= WeaponModSlots.totalSlots()) {
            return true;
        }
        WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(ordinal);
        if (group == null || !XlvbWeaponSlots.FLAME_MOTH.equals(group.id())) {
            return true;
        }
        ItemStack removed = context.removed();
        if (removed == null || removed.isEmpty()) {
            return true;
        }
        // 卸下逐火之蛾前先检查：背包 + 快捷栏不足两格空位则不能卸下，取消整笔点击并回滚。
        if (!mayUninstallFlame(context.emptyStorageSlotsBeforeClick())) {
            return false;
        }
        // 逐火之蛾已离位：联动卸载神之键槽；失败（无空格/写回失败）同样取消整笔点击。
        int divineOrdinal = divineKeyOrdinal();
        if (divineOrdinal < 0) {
            return true;
        }
        return context.uninstallInstalled(divineOrdinal);
    }

    /** 卸下逐火之蛾前的空格检查：背包 + 快捷栏至少 {@link #REQUIRED_EMPTY_STORAGE_SLOTS} 格空位。 */
    static boolean mayUninstallFlame(int emptyStorageSlotsBeforeClick) {
        return emptyStorageSlotsBeforeClick >= REQUIRED_EMPTY_STORAGE_SLOTS;
    }

    /** 神之键槽的全局 ordinal；槽组未注册时返回 -1。 */
    static int divineKeyOrdinal() {
        int total = WeaponModSlots.totalSlots();
        for (int i = 0; i < total; i++) {
            WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(i);
            if (group != null && XlvbWeaponSlots.DIVINE_KEY.equals(group.id())) {
                return i;
            }
        }
        return -1;
    }
}
