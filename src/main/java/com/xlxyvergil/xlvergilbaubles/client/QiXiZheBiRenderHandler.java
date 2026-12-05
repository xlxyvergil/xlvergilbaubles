package com.xlxyvergil.xlvergilbaubles.client;

import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.effect.MobEffect;
import com.xlxyvergil.tcclib.registry.LibMobEffects;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * 气息遮蔽的客户端表现（旧工程 {@code tcc/client/QiXiZheBiRenderHandler.java} 的迁移）。
 *
 * <p>取消整个 {@code RenderLivingEvent}，模型 / 盔甲 / 手持物一起不画。
 * 原版隐身对玩家只让皮肤半透明，盔甲与手持物仍然「飘」在半空 —— 那正是旧实现要整个取消的原因，
 * 只把 {@code LivingEntity#isInvisible()} 置真解决不了。</p>
 *
 * <p>本类只读效果标记，不持有任何数值；效果本体在 tcclib（{@code LibMobEffects.QI_XI_ZHE_BI}）。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT,
        bus = EventBusSubscriber.Bus.GAME)
public final class QiXiZheBiRenderHandler {

    /** 第三人称是否看得见自己。默认 false，与旧实现一致（要看得见改成 true）。 */
    private static final boolean SHOW_SELF_IN_THIRD_PERSON = false;

    private QiXiZheBiRenderHandler() {
    }

    @SubscribeEvent
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (!entity.hasEffect(LibMobEffects.QI_XI_ZHE_BI)) {
            return;
        }
        if (SHOW_SELF_IN_THIRD_PERSON && entity == Minecraft.getInstance().player) {
            return;
        }
        event.setCanceled(true);
    }
}
