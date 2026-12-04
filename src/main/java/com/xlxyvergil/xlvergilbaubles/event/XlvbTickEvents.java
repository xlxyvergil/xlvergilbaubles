package com.xlxyvergil.xlvergilbaubles.event;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementHandler;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.util.AimChargeTracker;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * S5 的节拍分派器。
 *
 * <p>只做三件与事件无关、必须按 tick 驱动的事：</p>
 * <ul>
 *   <li><b>伊甸光环</b>：{@link Eden} 的 {@code applyAura} / {@code auraCooldownTicks}
 *       按 javadoc 由 S5 分派，且 Eden 本身<b>没有</b> {@code curioTick} 实现，
 *       所以节奏只能落在玩家 tick 上。冷却读的是变体配置（{@code cooldownSeconds}），
 *       未佩戴时清掉记录，换档后立刻按新档重算。</li>
 *   <li><b>七雷开镜计时</b>：{@link AimChargeTracker#tick} 每 tick 推进一次连续开镜 tick 数
 *       （旧工程住在 {@code RavenKeyAimHandler}，本工程不新建注册入口，挂在这里）。</li>
 *   <li><b>适应记忆清理</b>：{@link XlvbMeleeEvents} 的苦痛记忆按过期时间惰性失效，
 *       这里每 200 tick 扫一次，避免长期在线玩家的条目堆积；同一节拍顺带回收
 *       {@link AimChargeTracker} 里已离线玩家的条目。</li>
 * </ul>
 *
 * <p>三者都只读服务端状态，不参与任何数值改写，优先级取 NORMAL（与 §2.0 的
 * 事件分档无关，tick 事件不与 LivingHurt / Gun 事件共用优先级队列）。</p>
 */
public final class XlvbTickEvents {

    /** 伊甸光环的下一次触发游戏刻：{@code 玩家 UUID → gameTime}。 */
    private static final Map<UUID, Long> EDEN_NEXT_AURA_TICK = new HashMap<>();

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
        tickEdenAura(player);
        AimChargeTracker.tick(player);
        // S6：统计/群系轮询每 20 tick 一次（旧 StatPollingEventHandler 同频同口径）。
        // 放到 tick 末尾，条件里读到的佩戴状态是本 tick 结算后的最终值。
        if (player.tickCount % 20 == 0) {
            XlAchievementHandler.onPlayerTick(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        serverTickCounter++;
        if (serverTickCounter % 200L != 0L) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            return;
        }
        XlvbMeleeEvents.pruneAdaptation(overworld.getGameTime());
        // 七雷开镜计时：离线玩家的条目不会被再读，跟着同一节拍回收，避免长期在线/多次登录后堆积
        AimChargeTracker.pruneOffline(server.getPlayerList().getPlayers().stream()
                .map(player -> player.getUUID()).toList());
    }

    /**
     * 伊甸光环的节拍：佩戴者持有 Eden 时按其变体冷却周期调用
     * {@link Eden#applyAura}；未佩戴或该变体没有冷却配置时立即清记录。
     */
    private static void tickEdenAura(ServerPlayer player) {
        UUID playerId = player.getUUID();
        ItemStack worn = CurioSearchHelper.findFirstEquippedStack(player,
                stack -> stack.getItem() == XlItems.EDEN.get());
        if (worn == null || worn.isEmpty()) {
            EDEN_NEXT_AURA_TICK.remove(playerId);
            return;
        }
        int cooldownTicks = Eden.auraCooldownTicks(worn);
        if (cooldownTicks <= 0) {
            EDEN_NEXT_AURA_TICK.remove(playerId);
            return;
        }
        long gameTime = player.level().getGameTime();
        Long next = EDEN_NEXT_AURA_TICK.get(playerId);
        if (next != null && gameTime < next) {
            return;
        }
        EDEN_NEXT_AURA_TICK.put(playerId, gameTime + cooldownTicks);
        Eden.applyAura(player.serverLevel(), player);
    }
}
