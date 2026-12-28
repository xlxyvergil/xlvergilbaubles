package com.xlxyvergil.xlvergilbaubles.event;

import com.xlxyvergil.xlvergilbaubles.defense.GriseoCooldowns;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import com.xlxyvergil.xlvergilbaubles.capability.XlAdaptationCapability;
import com.xlxyvergil.xlvergilbaubles.util.AimChargeTracker;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * S5 的节拍分派器。
 *
 * <p>按 tick 维护真我结界及以下状态：</p>
 * <ul>
 *   <li><b>七雷开镜计时</b>：{@link AimChargeTracker#tick} 每 tick 推进一次连续开镜 tick 数
 *       （旧工程住在 {@code RavenKeyAimHandler}，本工程不新建注册入口，挂在这里）。</li>
 *   <li><b>苦痛适应衰减</b>：{@link XlAdaptationCapability#tickDecay} 每 tick 检查持有者的适应实例，
 *       超过 {@code decayTicks} 没再挨同类伤害就清空记忆（旧饰品适应能力的 {@code checkDecay}
 *       的语义，但由节拍主动驱动而非惰性判断，所以 {@code /data get} 能立刻看到归零）。</li>
 *   <li><b>离线条目回收</b>：每 200 tick 顺带回收 {@link AimChargeTracker} 里已离线玩家的条目。</li>
 * </ul>
 *
 * <p><b>伊甸光环不在这里</b>：旧 {@code Eden}（141 行）没有 {@code tickWeaponMod}，光环只由按键
 * {@code EdenSeriesSkillHandler} 触发；本工程同样只保留按键路径
 * （{@code EdenSeriesSkillC2SPacket} → {@link com.xlxyvergil.xlvergilbaubles.items.Eden#applyAura}），
 * tick 侧不再自动施放，避免「自动放一次 + 按键再放一次」。</p>
 *
 * <p>结界在服务端推进并结算效果，优先级取 NORMAL（与 §2.0 的
 * 事件分档无关，tick 事件不与 LivingHurt / Gun 事件共用优先级队列）。</p>
 */
public final class XlvbTickEvents {

    /** 服务端 tick 计数，用于低频清理。 */
    private static long serverTickCounter;

    private XlvbTickEvents() {
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (player.level().isClientSide) {
            return;
        }
        // 伊甸光环已有意移除：旧 Eden 没有 tickWeaponMod，光环只由按键触发（见类 javadoc）
        ZhenWo.tickBarrier(player);
        AimChargeTracker.tick(player);
        XlAdaptationCapability.tickDecay(player);
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        serverTickCounter++;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        // 成就进度脏刷新随成就链删除（S5），这里不再有每 10 tick 的拉链
        // 每秒清理一次，不扫描世界实体，也不依赖下一次受击触发。
        if (serverTickCounter % 20L == 0L) {
            GriseoCooldowns.SERVER.prune(server.overworld().getGameTime());
        }
        if (serverTickCounter % 200L != 0L) {
            return;
        }
        // 七雷开镜计时：离线玩家的条目不会被再读，跟着同一节拍回收，避免长期在线/多次登录后堆积
        AimChargeTracker.pruneOffline(server.getPlayerList().getPlayers().stream()
                .map(player -> player.getUUID()).toList());
    }
}
