package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 技能键的客户端输入分发（游戏总线，仅客户端）。
 *
 * <p>两套键各自抽干、各自判「现在戴没戴」，没戴就完全静默：不发包、不让服务端白扫一遍
 * 饰品栏，也不影响另一套技能。客户端这一层只是<b>减噪</b>，不是判定 —— 真正的复核
 * （佩戴、冷却、枪械、结界是否已开）全部在服务端的包里重做一次。</p>
 *
 * <p>顺带承接结界计时的本地递减与断线清理：退出世界后残留的计时会让渲染器对着
 * 一个已经不存在的实体继续画圈。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SkillInput {

    private SkillInput() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            ZhenWoBarrierClientData.clear();
        } else {
            ZhenWoBarrierClientData.tick();
        }

        // 先把两套键的排队点击都抽干，再判条件：否则没戴饰品时按的那一下会攒着，等戴上补触发
        boolean zhenWoPressed = ZhenWoBarrierKeys.drainClick();
        boolean edenPressed = EdenSeriesSkillKeys.drainClick();

        Player player = minecraft.player;
        if (minecraft.level == null || player == null) {
            return;
        }
        if (zhenWoPressed && ZhenWo.isEquipped(player)) {
            XlvbNet.requestZhenWoBarrier();
        }
        if (edenPressed && isWearingEden(player)) {
            XlvbNet.requestEdenSkill();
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
        XlvbClientConfig.clear();
        XlvbClientLinks.clear();
        XlvbClientAchievementView.clear();
        XlvbClientAchievementProgress.clear();
    }
}
