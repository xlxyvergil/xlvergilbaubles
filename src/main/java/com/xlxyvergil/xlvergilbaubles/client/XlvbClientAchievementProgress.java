package com.xlxyvergil.xlvergilbaubles.client;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 客户端的成就进度只读快照（tooltip 用）。
 *
 * <p><b>数据来源只有一条</b>：{@code SyncAchievementProgressS2CPacket}，而包里的值是服务端
 * {@link com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementMachine} 现取的
 * （{@code progress()} / {@code counter()} / {@code statValue()} 与到访集合），
 * 因此 tooltip 显示的计数与「能不能真的发成就」用的是同一份账本 —— 不另写一套计数，
 * 也不会出现「tooltip 说足够了但成就没发」。</p>
 *
 * <p>未同步时（单人进世界的第一帧、专用服务器握手期）所有查询返回 0 / 空集合，
 * tooltip 侧据此显示「尚未同步」，而不是伪造一个 0/200。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class XlvbClientAchievementProgress {

    /** 与服务端 {@code SyncAchievementProgressS2CPacket#FORMAT_VERSION} 对齐。 */
    private static final int EXPECTED_FORMAT_VERSION = 1;

    private static Map<String, Integer> progress = Map.of();
    private static Map<String, Integer> counters = Map.of();
    private static Map<String, Integer> stats = Map.of();
    private static Set<String> biomes = Set.of();
    private static Set<String> dimensions = Set.of();
    private static Set<String> completed = Set.of();
    private static boolean synced;

    private XlvbClientAchievementProgress() {
    }

    /** 服务端下发的整份快照（落地口；版本不符时丢弃并保留旧快照）。 */
    public static synchronized void applySynced(int formatVersion,
            @Nullable Map<String, Integer> newProgress,
            @Nullable Map<String, Integer> newCounters,
            @Nullable Map<String, Integer> newStats,
            @Nullable List<String> newBiomes,
            @Nullable List<String> newDimensions,
            @Nullable List<String> newCompleted) {
        if (formatVersion != EXPECTED_FORMAT_VERSION) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 进度同步包格式版本 {} 与客户端期望 {} 不一致，丢弃",
                    formatVersion, EXPECTED_FORMAT_VERSION);
            return;
        }
        progress = newProgress == null ? Map.of() : new LinkedHashMap<>(newProgress);
        counters = newCounters == null ? Map.of() : new LinkedHashMap<>(newCounters);
        stats = newStats == null ? Map.of() : new LinkedHashMap<>(newStats);
        biomes = newBiomes == null ? Set.of() : new LinkedHashSet<>(newBiomes);
        dimensions = newDimensions == null ? Set.of() : new LinkedHashSet<>(newDimensions);
        completed = newCompleted == null ? Set.of() : new LinkedHashSet<>(newCompleted);
        synced = true;
    }

    /** 断连/切世界时清空，避免把上一个服务端的进度显示到新世界。 */
    public static synchronized void clear() {
        progress = Map.of();
        counters = Map.of();
        stats = Map.of();
        biomes = Set.of();
        dimensions = Set.of();
        completed = Set.of();
        synced = false;
    }

    public static boolean isSynced() {
        return synced;
    }

    /** 成就累计进度（{@code advancement id}）。 */
    public static int progress(@Nullable String achievementId) {
        if (achievementId == null) {
            return 0;
        }
        Integer value = progress.get(achievementId);
        return value == null ? 0 : value;
    }

    /** 自定义计数器值（子击杀进度用 {@code 成就id|实体} 作键）。 */
    public static int counter(@Nullable String key) {
        if (key == null) {
            return 0;
        }
        Integer value = counters.get(key);
        return value == null ? 0 : value;
    }

    /** 统计键的当前值（服务端 {@code statValue} 的结果）。 */
    public static int stat(@Nullable String statId) {
        if (statId == null) {
            return 0;
        }
        Integer value = stats.get(statId);
        return value == null ? 0 : value;
    }

    public static boolean hasVisitedBiome(@Nullable String biomeId) {
        return biomeId != null && biomes.contains(biomeId);
    }

    public static boolean hasVisitedDimension(@Nullable String dimensionId) {
        return dimensionId != null && dimensions.contains(dimensionId);
    }

    /**
     * 该成就是否已达成。
     *
     * <p>用服务端下发的 {@code completed} 而不是客户端 {@code ClientAdvancements}：
     * 后者的 {@code progress} 表是 private，客户端拿不到（1.20.1 无公开读取口），
     * 而服务端 {@code XlAchievementMachine.isDone} 读的就是同一份原版进度。</p>
     */
    public static boolean isCompleted(@Nullable String achievementId) {
        return achievementId != null && completed.contains(achievementId);
    }
}
