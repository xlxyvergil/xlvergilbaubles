package com.xlxyvergil.xlvergilbaubles.client;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.highlight.HighlightSkillCurios;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * 技能键的客户端输入分发（游戏总线，仅客户端）。
 *
 * <p>三套键各自抽干、各自判「现在戴没戴」，没戴就完全静默：不发包、不让服务端白扫一遍
 * 饰品栏，也不影响其它技能。客户端这一层只是<b>减噪</b>，不是判定 —— 真正的复核
 * （佩戴、冷却、枪械、结界是否已开、扫描范围）全部在服务端的包里重做一次。</p>
 *
 * <p>顺带承接结界计时的本地递减与断线清理：退出世界后残留的计时会让渲染器对着
 * 一个已经不存在的实体继续画圈，残留的高亮坐标会让线框画在下一个世界里。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class SkillInput {

    private SkillInput() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            ZhenWoBarrierClientData.clear();
            // 退出世界后残留的高亮坐标会让渲染器对着不存在的方块继续画 30 秒线框
            HighlightSkillKeys.clearAll();
        } else {
            ZhenWoBarrierClientData.tick();
        }

        // 先把两套键的排队点击都抽干，再判条件：否则没戴饰品时按的那一下会攒着，等戴上补触发
        boolean highlightPressed = HighlightSkillKeys.drainClick();
        boolean zhenWoPressed = ZhenWoBarrierKeys.drainClick();
        boolean edenPressed = EdenSeriesSkillKeys.drainClick();
        boolean edenMineralPressed = EdenMineralKey.drainClick();

        Player player = minecraft.player;
        if (minecraft.level == null || player == null) {
            return;
        }
        if (highlightPressed && HighlightSkillCurios.isWorn(player)) {
            XlvbNet.requestHighlight();
        }
        if (zhenWoPressed && ZhenWo.isEquipped(player)) {
            XlvbNet.requestZhenWoBarrier();
        }
        if (edenPressed && isWearingEden(player)) {
            XlvbNet.requestEdenSkill();
        }
        if (edenMineralPressed && isWearingEden(player)) {
            XlvbNet.requestEdenMineral();
        }
    }

    /** 是否佩戴着伊甸系列三件之一（客户端只看物品类型，不看变体）。 */
    private static boolean isWearingEden(Player player) {
        return !CurioSearchHelper.findFirstEquippedStack(player, stack -> stack.getItem() instanceof Eden).isEmpty();
    }

    /** 退出世界 / 断线：清空本地结界计时、同步来的配置视图、空白之键联动与成就定义快照。 */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ZhenWoBarrierClientData.clear();
        HighlightSkillKeys.clearAll();
        XlvbClientConfig.clear();
        XlvbClientLinks.clear();
    }
}
