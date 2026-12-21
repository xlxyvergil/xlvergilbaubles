package com.xlxyvergil.xlvergilbaubles.event;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.UUID;

import com.xlxyvergil.tcclib.workbench.menu.TeshinShopMenu;
import com.xlxyvergil.tcclib.weapon.api.WeaponModInstallContext;
import com.xlxyvergil.xlvergilbaubles.items.XlBoundCurioItem;
import com.xlxyvergil.xlvergilbaubles.items.XlvbBoundAttributeSnapshots;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 自有安装扩展：不改 TCCLib 安装事务，只在服务端安装准入通过后等待原版槽位真正落入改装容器，
 * 再找出该改装件根 NBT 的绑定玩家，读取其当前属性并固化派生数值，最后通过容器 {@code setItem}
 * 触发现有 TCCLib 落盘监听把更新后的改装件写回武器。
 *
 * <p>只在安装/重装那一 tick 做一次；不挂 tick 重算，不改 TCC 菜单，不消费 / 修改准入结果。
 * 如果准入通过但玩家实际没放下（或界面立即关闭），下一次 flush 找不到对应已安装件就丢弃请求。</p>
 */
public final class XlvbBoundSnapshotInstaller {

    private static final int MAX_WAIT_TICKS = 4;
    private static final LinkedHashSet<Pending> PENDING = new LinkedHashSet<>();

    private XlvbBoundSnapshotInstaller() {
    }

    private static final class Pending {
        private final UUID installer;
        private final int ordinal;
        private int remainingTicks = MAX_WAIT_TICKS;

        private Pending(UUID installer, int ordinal) {
            this.installer = installer;
            this.ordinal = ordinal;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Pending p && p.ordinal == this.ordinal && p.installer.equals(this.installer);
        }

        @Override
        public int hashCode() {
            return this.installer.hashCode() * 31 + this.ordinal;
        }
    }

    /** 由 xlvb 安装校验器在确认允许后调用；仅服务端、仅带动态属性快照的候选件入队。 */
    public static void queue(WeaponModInstallContext context) {
        if (context == null || !(context.viewer() instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!XlvbBoundAttributeSnapshots.hasDynamicAttributes(context.candidate())) {
            return;
        }
        synchronized (PENDING) {
            PENDING.add(new Pending(serverPlayer.getUUID(), context.ordinal()));
        }
    }

    /** 服务端 tick 末尾统一处理；必须传入当前服务器实例。可重复调用，无待处理项时为常数时间空转。 */
    public static void flush(MinecraftServer server) {
        if (server == null) {
            return;
        }
        synchronized (PENDING) {
            if (PENDING.isEmpty()) {
                return;
            }
            Iterator<Pending> iterator = PENDING.iterator();
            while (iterator.hasNext()) {
                Pending pending = iterator.next();
                ServerPlayer installer = server.getPlayerList().getPlayer(pending.installer);
                if (installer == null || !(installer.containerMenu instanceof TeshinShopMenu menu)) {
                    iterator.remove();
                    continue;
                }
                SimpleContainer container = menu.installedModsContainer();
                if (pending.ordinal < 0 || pending.ordinal >= container.getContainerSize()) {
                    iterator.remove();
                    continue;
                }
                ItemStack installed = container.getItem(pending.ordinal);
                if (!XlvbBoundAttributeSnapshots.hasDynamicAttributes(installed)) {
                    if (--pending.remainingTicks <= 0) {
                        iterator.remove();
                    }
                    continue;
                }
                LivingEntity boundOwner = resolveBoundOwner(server, installed, installer);
                if (boundOwner == null) {
                    if (--pending.remainingTicks <= 0) {
                        iterator.remove();
                    }
                    continue;
                }
                XlvbBoundAttributeSnapshots.capture(installed, boundOwner);
                // setItem 会触发 TCCLib 的容器监听，把含新快照的整套已安装件重新写回绑定武器。
                container.setItem(pending.ordinal, installed.copy());
                iterator.remove();
            }
        }
    }

    /** 绑定玩家以改装件根 NBT 为准；只有旧数据未写 UUID 时才退回实际安装者。 */
    private static LivingEntity resolveBoundOwner(MinecraftServer server, ItemStack installed, ServerPlayer installer) {
        String boundId = XlBoundCurioItem.boundPlayerId(installed);
        if (boundId == null || boundId.isEmpty()) {
            return installer;
        }
        try {
            return server.getPlayerList().getPlayer(UUID.fromString(boundId));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
