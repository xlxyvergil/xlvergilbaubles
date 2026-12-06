package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.client.menu.XlCountingShopScreen;
import com.xlxyvergil.xlvergilbaubles.network.ShopResultS2CPacket;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 商店的客户端状态。
 *
 * <p>只做两件事：把购买回执变成一条聊天栏提示，以及记住「上一次结算后的碎片数」
 * 给界面显示（回执比容器同步早到，直接用能少一跳闪烁）。不缓存任何目录数据 ——
 * 目录随开屏包到达，存在菜单里。</p>
 */
public final class XlShopClientHandler {

    /** 回执里的余额最多信 1.5 秒：之后以实时背包为准，避免拾取新碎片后界面不更新。 */
    private static final long BALANCE_TRUST_MILLIS = 1500L;

    private static volatile int lastBalance = -1;
    private static volatile long lastBalanceAt;

    private XlShopClientHandler() {
    }

    /**
     * 处理服务端回执。
     *
     * @param success    是否成功
     * @param code       失败原因码（{@link ShopResultS2CPacket#CODE_NOT_ENOUGH} 等）
     * @param newBalance 结算后玩家背包里的下界合金碎片总数
     */
    public static void handleResult(boolean success, int code, int newBalance) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        if (success && minecraft.screen instanceof XlCountingShopScreen screen) {
            // 照参考工程 ClientPacketHandler#handleShopResult：成交后清购物车。
            screen.onPurchaseSuccess();
        }
        lastBalance = Math.max(0, newBalance);
        lastBalanceAt = System.currentTimeMillis();
        Component message = Component.translatable(messageKey(success, code))
                .withStyle(success ? ChatFormatting.GREEN : ChatFormatting.RED);
        minecraft.player.displayClientMessage(message, true);
    }

    /** 当前应显示的碎片数：回执刚到就先用回执值，否则用实时背包值。 */
    public static int resolveBalance(int liveBalance) {
        long at = lastBalanceAt;
        if (at != 0L && lastBalance >= 0 && System.currentTimeMillis() - at <= BALANCE_TRUST_MILLIS) {
            return lastBalance;
        }
        return liveBalance;
    }

    /** 每次开新界面时清掉上一单的回执余额，避免刚进界面就显示旧数字。 */
    public static void resetBalance() {
        lastBalance = -1;
        lastBalanceAt = 0L;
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
