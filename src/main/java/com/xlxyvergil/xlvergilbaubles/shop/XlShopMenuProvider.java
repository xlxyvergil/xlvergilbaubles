package com.xlxyvergil.xlvergilbaubles.shop;

import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * 商店开屏提供者：只带一个方块坐标，别的什么都不存。
 *
 * <p>结构照抄参考工程 {@code com.xlxyvergil.tcc.shop.TccShopMenuProvider}：{@code createMenu}
 * 里先把「界面要用到的共享状态」发给玩家，再返回菜单。参考工程发的是货币物品
 * （{@code sendShopCurrency}），我们发的是整份在售目录（{@code SyncShopCatalogS2CPacket}）。</p>
 *
 * <p>{@code createMenu} 由 {@code NetworkHooks.openScreen} 在开屏包里同步调用，所以目录包一定
 * 排在开屏包之前到达客户端 —— 界面 {@code init()} 第一次读 {@link XlShopClientCatalog} 时
 * 目录已经在手上，不会出现「界面已开、列表还是空」的一帧。</p>
 */
public record XlShopMenuProvider(BlockPos pos) implements MenuProvider {

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.xlvergilbaubles.counting_bench");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        // 目录先同步：必须发生在 openScreen 的菜单构造之前（本方法正是它的一部分）。
        if (player instanceof ServerPlayer serverPlayer) {
            XlvbNet.sendShopCatalog(serverPlayer, XlShopCatalog.snapshot());
        }
        return new XlShopMenu(containerId, playerInventory, this.pos);
    }
}
