package com.xlxyvergil.xlvergilbaubles.event;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.xlvergilbaubles.evolution.XlEvolutionExecutor;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * 铁砧分派类：进化的<b>唯一</b>入口。
 *
 * <p><b>为什么进化挂在铁砧上</b>：旧工程 {@code evolution/AchievementRewards} 的 {@code evolve} 分支
 * 只有注释 + {@code return false}（成就达成不碰物品），真正换物品的是旧
 * {@code AnvilEvolutionHandler#onAnvilUpdate}：左槽放<b>已绑定</b>的源饰品、右槽放<b>进化材料</b>
 * （崩坏结晶一类），产出目标变体。本类只负责「守卫 → 转调」，判定与产出构造全部在
 * {@link XlEvolutionExecutor#onAnvilUpdate} 里。</p>
 *
 * <p><b>职责边界</b>（与 S5 既有约定一致）：本类不查 NBT、不构造物品、不判成就，
 * 只看「是不是服务端玩家」这一件事，然后转调执行器。</p>
 */
public final class XlvbAnvilEvents {

    private XlvbAnvilEvents() {
    }

    /**
     * 铁砧更新：命中进化配方则设置输出。
     *
     * <p>优先级用 {@code NORMAL}：本模组的进化配方要先于/等同于原版修理逻辑结算，
     * 但不需要抢在其它模组之前——旧工程同样用默认优先级（未显式标注）。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        XlEvolutionExecutor.onAnvilUpdate(event, player);
    }
}
