package com.xlxyvergil.xlvergilbaubles.client;

import java.util.List;

import com.xlxyvergil.xlvergilbaubles.client.menu.XlCountingShopScreen;
import com.xlxyvergil.xlvergilbaubles.network.ShopResultS2CPacket;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopClientCatalog;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopEntry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * 商店界面的客户端门面。
 *
 * <p>本类被 {@code SyncShopCatalogS2CPacket} / {@code ShopResultS2CPacket} 的私有
 * {@code ClientSink} 内部类引用，所以<b>只会在客户端被链接</b>；专用服务器不会加载它
 * （服务端侧的分支在 {@code ClientSink} 里就 return 了，字节码层面不会解析到本类）。</p>
 *
 * <p>阶段 3 时这里只有缓存落地与余额记账；阶段 5 补上三件界面联动：
 * 目录刷新时让已打开的商店界面重排列表、成交时清空购物车、失败时按结果码发 actionbar 提示。
 * <b>公开签名与阶段 3 完全一致</b>，只增加了一个私有辅助方法与内部调用。</p>
 */
public final class XlShopClientHandler {

    /** 回执里的余额只在这个时长内算「新鲜」（毫秒）；界面按它决定是否覆盖本地读数。 */
    public static final long BALANCE_TRUST_MILLIS = 1500L;

    /** 最近一次服务端回执的余额；{@code -1} 表示还没有收到过。 */
    private static volatile int lastBalance = -1;

    /** 最近一次余额回执的时间戳（{@link System#currentTimeMillis()}）。 */
    private static volatile long lastBalanceAt = 0L;

    private XlShopClientHandler() {
    }

    /**
     * 收下一份完整目录（服务端权威快照）。
     *
     * <p>若商店界面正开着，让它按新目录重排：旧下标可能已经指向别的商品，
     * 界面里的购物车必须一起清掉（见 {@link XlCountingShopScreen#refreshFromCatalog()}）。</p>
     */
    public static void accept(List<XlShopEntry> entries) {
        XlShopClientCatalog.apply(entries);
        XlCountingShopScreen screen = currentScreen();
        if (screen != null) {
            screen.refreshFromCatalog();
        }
    }

    /**
     * 收下一次购买回执。
     *
     * <p>成功：清空界面购物车 + actionbar 提示；失败：按结果码给出对应提示。
     * 余额无论成败都记下来 —— 失败时服务端也会回传当前余额，那是权威值。</p>
     *
     * @param success   服务端是否成交
     * @param code      {@link ShopResultS2CPacket} 的结果码
     * @param newBalance 结算后的下界合金碎片数（服务端权威值）
     */
    public static void handleResult(boolean success, int code, int newBalance) {
        lastBalance = Math.max(newBalance, 0);
        lastBalanceAt = System.currentTimeMillis();

        if (success) {
            XlCountingShopScreen screen = currentScreen();
            if (screen != null) {
                screen.onPurchaseSuccess();
            }
        }

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        player.displayClientMessage(Component.translatable(translationKey(success, code)), true);
    }

    /** 结果码 → 语言键。成交与「钱不够」之外的失败都归到同一句通用提示。 */
    private static String translationKey(boolean success, int code) {
        if (success) {
            return "xlvb.shop.bought";
        }
        return switch (code) {
            case ShopResultS2CPacket.CODE_NOT_ENOUGH -> "xlvb.shop.not_enough";
            case ShopResultS2CPacket.CODE_FULL -> "xlvb.shop.full";
            default -> "xlvb.shop.failed";
        };
    }

    /** 当前开着的是不是商店界面；不是就返回 null。 */
    private static XlCountingShopScreen currentScreen() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.screen instanceof XlCountingShopScreen screen ? screen : null;
    }

    /**
     * 当前应显示的余额。
     *
     * @param live 客户端本地数出来的值（可能比服务端慢一 tick）
     * @return 回执够新时用服务端值，否则退回本地值
     */
    public static int resolveBalance(int live) {
        long at = lastBalanceAt;
        if (lastBalance >= 0 && at > 0L && System.currentTimeMillis() - at <= BALANCE_TRUST_MILLIS) {
            return lastBalance;
        }
        return live;
    }

    /** 断线 / 关屏时清掉残留的回执值，避免把上一个服务端的余额带进下一次开屏。 */
    public static void resetBalance() {
        lastBalance = -1;
        lastBalanceAt = 0L;
    }
}
