package com.xlxyvergil.xlvergilbaubles.event;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.weapon.api.WeaponModInstallSuccessHooks;
import com.xlxyvergil.xlvergilbaubles.items.XlvbBoundAttributeSnapshots;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 自有安装扩展：不再有任何「绑定玩家」。安装件只在**服务端真实点击事务边界**确认新栈已放入/替换改装槽后（TCCLib
 * {@link WeaponModInstallSuccessHooks} 在原版 clicked/doClick 完整返回之后、写回武器 NBT 之前同步触发，不在
 * Slot.mayPlace/准入试探、加载既有槽或外部刷新时触发），读取**本次安装者**当前属性并固化派生数值到安装件 NBT，
 * 随同一次会话写回持久化到武器；同 tick 关闭菜单、替换同槽新卡都不会丢快照，取消/试探不会生成快照。
 */
public final class XlvbBoundSnapshotInstaller {

    private static boolean registered;

    private XlvbBoundSnapshotInstaller() {
    }

    /** 公共构造期调用一次（幂等）：注册到 TCCLib 的安装成功钩子。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        WeaponModInstallSuccessHooks.register(XlvbBoundSnapshotInstaller::onInstalled);
    }

    private static boolean onInstalled(@Nullable Player installer, int ordinal, ItemStack installed) {
        if (installed == null || installed.isEmpty() || !XlvbBoundAttributeSnapshots.hasDynamicAttributes(installed)) {
            return true; // 非动态属性安装件无需快照，视为成功
        }
        if (!(installer instanceof ServerPlayer player)) {
            return false; // 需要快照却没有服务端安装者：拒绝本次安装（由会话在点击事务边界整体回滚到点击前快照）
        }
        try {
            XlvbBoundAttributeSnapshots.capture(installed, player);
            return true;
        } catch (RuntimeException failure) {
            return false; // 快照失败：不可无快照提交
        }
    }
}
