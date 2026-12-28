package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.highlight.HighlightSkillMod;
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
 * <p>各组按键分别抽干、各自判「现在是否手持对应武器」，未满足时就完全静默：不发包、不让服务端白扫一遍
 * 武器改装栏，也不影响其它技能。客户端这一层只是<b>减噪</b>，不是判定 —— 真正的复核
 * （装配、冷却、枪械、结界是否已开、扫描范围）全部在服务端的包里重做一次。</p>
 *
 * <p>顺带承接结界计时的本地递减与断线清理：退出世界后残留的计时会让渲染器对着
 * 一个已经不存在的实体继续画圈，残留的高亮坐标会让线框画在下一个世界里。</p>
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
            // 退出世界后残留的高亮坐标会让渲染器对着不存在的方块继续画 30 秒线框
            HighlightSkillKeys.clearAll();
        } else {
            ZhenWoBarrierClientData.ensureWorld();
            if (!minecraft.isPaused()) {
                ZhenWoBarrierClientData.tick();
            }
        }

        // 先把各组按键的排队点击都抽干，再判条件：否则未手持对应武器时按的那一下会攒着，等切回武器后补触发
        boolean highlightPressed = HighlightSkillKeys.drainClick();
        boolean zhenWoPressed = ZhenWoBarrierKeys.drainClick();
        boolean edenPressed = EdenSeriesSkillKeys.drainClick();
        boolean edenMineralPressed = EdenMineralKey.drainClick();

        Player player = minecraft.player;
        if (minecraft.level == null || player == null) {
            return;
        }
        // 客户端只负责把点击发出去；是否安装、主副手持有、枪型、冷却全部由对应 C2S 处理器权威复核。
        // 本地再判一次会在客户端缓存/同步稍有偏差时静默吞键，表现为「按键无反应」。
        if (highlightPressed) {
            XlvbNet.requestHighlight();
        }
        if (zhenWoPressed) {
            XlvbNet.requestZhenWoBarrier();
        }
        if (edenPressed) {
            XlvbNet.requestEdenSkill();
        }
        if (edenMineralPressed) {
            XlvbNet.requestEdenMineral();
        }
    }

    /** 退出世界 / 断线：清空本地结界计时、同步来的配置视图。 */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ZhenWoBarrierClientData.clear();
        HighlightSkillKeys.clearAll();
        XlvbClientConfig.clear();
    }
}
