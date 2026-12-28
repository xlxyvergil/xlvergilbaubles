package com.xlxyvergil.xlvergilbaubles.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 真我结界的客户端状态表：实体 id → 剩余 tick + 服务端指定的半径。
 *
 * <p>计时器<b>由服务端包驱动</b>（每次状态变化收到权威值），本类只做两件事：</p>
 * <ul>
 *   <li>每客户端 tick 递减一次，让淡出平滑（不靠包频率撑动画）；</li>
 *   <li>归零即删除，渲染器随后自然停止绘制 —— 即使服务端中途删人/下线，最多残留 1 秒的淡出。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class ZhenWoBarrierClientData {

    /** 单条结界状态。 */
    public record State(int remainingTicks, double radius) {
    }

    /** 实体 id → 状态（并发安全：包处理线程只 set，客户端 tick 线程读写）。 */
    private static final Map<Integer, State> STATES = new ConcurrentHashMap<>();

    private static ClientLevel stateWorld;

    /** 包与 tick 均在客户端主线程处理；先切世界再写包，防止 tick 清掉新状态。 */
    public static void ensureWorld() {
        ClientLevel current = Minecraft.getInstance().level;
        if (stateWorld != current) {
            STATES.clear();
            stateWorld = current;
        }
    }

    private ZhenWoBarrierClientData() {
    }

    /** 收到服务端同步：{@code remainingTicks <= 0} 视为「结束」直接删除。 */
    public static void set(int entityId, int remainingTicks, double radius) {
        ensureWorld();
        if (stateWorld == null) return;
        if (remainingTicks <= 0) {
            STATES.remove(entityId);
            return;
        }
        STATES.put(entityId, new State(remainingTicks, radius));
    }

    /** 该实体当前的剩余 tick（未知返回 0）。 */
    public static int ticksLeft(int entityId) {
        ensureWorld();
        State state = STATES.get(entityId);
        return state == null ? 0 : state.remainingTicks;
    }

    /** 该实体当前生效的结界半径（未知返回 fallback）。 */
    public static double radius(int entityId, double fallback) {
        ensureWorld();
        State state = STATES.get(entityId);
        return state == null ? fallback : state.radius;
    }

    /** 每个客户端 tick 递减一次；归零的条目当场移除。 */
    public static void tick() {
        STATES.forEach((id, ignored) -> STATES.computeIfPresent(id, (key, state) -> {
            int left = state.remainingTicks() - 1;
            return left <= 0 ? null : new State(left, state.radius());
        }));
    }

    /** 退出世界 / 断线时清空。 */
    public static void clear() {
        STATES.clear();
        stateWorld = null;
    }
}
