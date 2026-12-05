package com.xlxyvergil.xlvergilbaubles.client;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * 探索高亮的落地视觉（仅客户端）：把服务端下发的三组目标画成描边盒。
 *
 * <p>旧工程是三个类（{@code LootrHighlightsRenderer} + {@code SpawnerHighlightsRenderer}
 * + 公共的 {@code HighlightOutlineRenderer}）；这里合成一个阶段订阅，因为三者共用
 * 同一个 {@link RenderLevelStageEvent.Stage#AFTER_ENTITIES} 判定与同一套渲染状态开关，
 * 拆成两个订阅只会让 {@code setShader}/状态恢复写两遍。</p>
 *
 * <p>颜色沿用旧工程：箱子绿 {@code (0.22, 0.95, 0.35)}、矿车蓝 {@code (0.30, 0.60, 1.00)}、
 * 刷怪笼红 {@code (0.95, 0.20, 0.20)}。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class HighlightSkillRenderer {

    /** 未开启的 Lootr 箱子：绿。 */
    private static final float CHEST_RED = 0.22F;
    private static final float CHEST_GREEN = 0.95F;
    private static final float CHEST_BLUE = 0.35F;

    /** 未开启的 Lootr 战利品矿车：蓝。 */
    private static final float CART_RED = 0.30F;
    private static final float CART_GREEN = 0.60F;
    private static final float CART_BLUE = 1.00F;

    /** 刷怪笼：红。 */
    private static final float SPAWNER_RED = 0.95F;
    private static final float SPAWNER_GREEN = 0.20F;
    private static final float SPAWNER_BLUE = 0.20F;

    private HighlightSkillRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        if (Minecraft.getInstance().level == null) {
            return;
        }

        if (HighlightSkillKeys.LOOTR.isActive()) {
            HighlightOutlineRenderer.render(event, HighlightSkillKeys.LOOTR.chestPositions(),
                    CHEST_RED, CHEST_GREEN, CHEST_BLUE);
            HighlightOutlineRenderer.render(event, HighlightSkillKeys.LOOTR.minecartPositions(),
                    CART_RED, CART_GREEN, CART_BLUE);
        }
        if (HighlightSkillKeys.SPAWNER.isActive()) {
            HighlightOutlineRenderer.render(event, HighlightSkillKeys.SPAWNER.positions(),
                    SPAWNER_RED, SPAWNER_GREEN, SPAWNER_BLUE);
        }
    }
}
