package com.xlxyvergil.xlvergilbaubles.shop;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * 商店开屏提供者：只带一个方块坐标，别的什么都不存。
 *
 * <p><b>不再单独下发目录</b>：商店条目本身就是原版配方（{@code recipe/shop/*.json}），
 * 登录 / 换维度时由 {@code RecipeManager} 自动同步，客户端 {@link XlShopClientCatalog}
 * 直接读本端配方表即可。与 TaczCurios 同口径，少一个包、少一处过期状态。</p>
 *
 * <p><b>1.21.1 迁移点</b>：开屏用 {@code ServerPlayer#openMenu(provider, pos)}（NeoForge 的
 * {@code IPlayerExtension} 便捷重载），菜单的第三参是 {@code RegistryFriendlyByteBuf}，
 * 由 {@link XlShopMenu} 自己读那个坐标 —— 本类只负责给菜单。</p>
 */
public record XlShopMenuProvider(BlockPos pos) implements MenuProvider {

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.xlvergilbaubles.counting_bench");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new XlShopMenu(containerId, playerInventory, this.pos);
    }
}
