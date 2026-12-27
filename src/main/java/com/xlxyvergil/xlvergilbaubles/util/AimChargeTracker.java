package com.xlxyvergil.xlvergilbaubles.util;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.tacz.guns.api.entity.IGunOperator;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.xlvergilbaubles.items.SevenThunders;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 神之键「七雷」系列（{@code seven_thunders_tdk}）的连续开镜计时器 —— <b>服务端权威</b>。
 *
 * <p>口径逐条搬运旧工程 {@code RavenKeyAimHandler}（第 57–76 行 {@code onPlayerTick} 与
 * 第 151–161 行 {@code clearCharge}）：</p>
 * <ul>
 *   <li>每个服务端玩家 tick（{@code TickEvent.Phase.END}）判一次「此刻是否在开镜」；</li>
 *   <li>在开镜 → 计数 +1；不在开镜（松镜、切枪、收起狙击枪、卸下改装件、死亡）→ <b>整条记录移除</b>，
 *       而不是保留旧值，因为蓄力必须是「连续」的；</li>
 *   <li>枪械命中（非致死的 {@code Post} 与致死的 {@code Kill}）后由分派器调 {@link #clear}
 *       立即归零 —— 本发已经吃掉增幅，下一发要重新蓄力。这一步放在分派器里，本类不订阅任何事件。</li>
 * </ul>
 *
 * <p><b>为什么不需要网络同步</b>：开镜状态取自 TACZ 的服务端同步数据
 * （{@code IGunOperator#getSynIsAiming()} → {@code ModSyncedEntityData.IS_AIMING_KEY}，
 * 该 key 的 {@code SyncMode} 是 {@code ALL}，服务端每 tick 在
 * {@code LivingEntityMixin#onTickServerSide} 里写入 {@code data.isAiming}），
 * 因此服务端读到的就是权威值；本类也只被服务端调用（{@link #tick} 收 {@link ServerPlayer}）。</p>
 *
 * <p>旧工程的 HUD 蓄力条与「清零包」不在本工程范围内，故本类不持有任何客户端状态、
 * 不发任何网络包。</p>
 */
public final class AimChargeTracker {

    /** 玩家 UUID → 连续开镜 tick 数。条目只在「正在开镜」期间存在。 */
    private static final Map<UUID, Integer> AIM_TICKS = new ConcurrentHashMap<>();

    private AimChargeTracker() {
    }

    /**
     * 当前连续开镜 tick 数；从未开镜 / 已松镜 / 已清零时为 0。
     *
     * @return 非负的 tick 数，直接喂给 {@link SevenThunders#computeAimAmp}
     */
    public static int chargeTicks(@Nullable Player player) {
        if (player == null) {
            return 0;
        }
        Integer ticks = AIM_TICKS.get(player.getUUID());
        return ticks == null ? 0 : ticks;
    }

    /** 清零该玩家的蓄力计数（命中结算后调用；重复调用无副作用）。 */
    public static void clear(@Nullable Player player) {
        if (player == null) {
            return;
        }
        AIM_TICKS.remove(player.getUUID());
    }

    /**
     * 推进一步计数，由 {@code XlvbTickEvents#onPlayerTick} 在服务端每个
     * {@code TickEvent.Phase.END} 调用一次。
     *
     * <p>不满足「手持装有七雷系列改装件的狙击枪 + 存活」时直接清记录 —— 这样未手持对应武器的玩家
     * 连 TACZ 的同步值都不会去读，tick 开销只有一次主手改装件查询。</p>
     */
    public static void tick(ServerPlayer player) {
        if (!countsFor(player)) {
            clear(player);
            return;
        }
        if (IGunOperator.fromLivingEntity(player).getSynIsAiming()) {
            AIM_TICKS.merge(player.getUUID(), 1, Integer::sum);
        } else {
            clear(player);
        }
    }

    /**
     * 清理已离线玩家的残留条目（旧工程在 {@code PlayerLoggedOutEvent} 里做，本工程没有为它新开订阅，
     * 改为挂在已有的低频清理节拍上 —— 离线玩家的条目不会被再读，但也不该无限堆积）。
     */
    public static void pruneOffline(Collection<UUID> onlinePlayerIds) {
        AIM_TICKS.keySet().retainAll(onlinePlayerIds);
    }

    /** 是否值得为这个玩家开计时：存活 + 装配七雷系列任一档 + 手持狙击枪（物品限制就是 sniper）。 */
    private static boolean countsFor(ServerPlayer player) {
        return player.isAlive()
                && SevenThunders.isSeriesWorn(player)
                && GunTypeChecker.isHoldingSniper(player);
    }
}
