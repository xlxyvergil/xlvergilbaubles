package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.client.menu.XlCountingShopScreen;
import com.xlxyvergil.xlvergilbaubles.network.ShopResultS2CPacket;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 商店的客户端状态。
 *
 * <p>只做一件事：把购买回执变成一条动作栏提示，并在成交时清空购物车。
 * <b>不缓存目录、也不缓存余额</b> —— 目录随原版配方同步（客户端直接读本端 {@code RecipeManager}，
 * 见 {@code XlShopClientCatalog}），余额按背包里的实际货币现数（与 TaczCurios 同口径）。</p>
 *
 * <p>本类被 {@code ShopResultS2CPacket} 的私有 {@code ClientSink} 内部类引用，
 * 所以<b>只会在客户端被链接</b>。</p>
 */
public final class XlShopClientHandler {

    private XlShopClientHandler() {
    }

    /**
     * 处理服务端回执。
     *
     * @param success 是否成功
     * @param code    失败原因码（{@link ShopResultS2CPacket#CODE_NOT_ENOUGH} 等）
     */
    public static void handleResult(boolean success, int code) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        if (success && minecraft.screen instanceof XlCountingShopScreen screen) {
            screen.onPurchaseSuccess();
        }
        Component message = Component.translatable(messageKey(success, code))
                .withStyle(success ? ChatFormatting.GREEN : ChatFormatting.RED);
        minecraft.player.displayClientMessage(message, true);
    }

    private static String messageKey(boolean success, int code) {
        if (success) {
            return "xlvb.shop.bought";
        }
        return switch (code) {
            case ShopResultS2CPacket.CODE_NOT_ENOUGH -> "xlvb.shop.not_enough";
            case ShopResultS2CPacket.CODE_FULL -> "xlvb.shop.full";
            default -> "xlvb.shop.failed";
        };
    }
}
