package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.advancements.Advancement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.LivingEntity;

/**
 * 成就授予机：进度记账、原版 advancement 授予、统计值读取、群系/维度到访记录。
 *
 * <p><b>为什么进度要自己记账</b>：本工程的 advancement 只有一条 {@code minecraft:impossible} 条件，
 * 「杀 30 只」「钓 200 条」这类多步进度无处可放，必须自己在玩家侧累计，够数了才手动 award。
 * 旧工程把这套放进 {@code TccPlayerDataCapability}；本工程没有该 capability（S13 未落地），
 * 用 {@code player.getPersistentData()} 存放——Forge 会随玩家存档一并读写，且实现上只在服务端主线程写。</p>
 *
 * <p><b>失败策略</b>：advancement 取不到时（数据包没装、id 拼错）<b>绝不把进度标满</b>，
 * 只把进度压回 {@code 目标-1}，等数据修好后下一次触发即可达成——旧工程同款取舍，
 * 避免出现「进度算完但成就永远拿不到」的幽灵状态。</p>
 */
public final class XlAchievementMachine {

    /** 每份 advancement 里唯一那条条件键（与生成脚本写死的键名一致）。 */
    private static final String STEP_CRITERION = "step_1";
    /** 玩家持久数据：成就进度。 */
    private static final String KEY_PROGRESS = "XlvbAchProgress";
    /** 玩家持久数据：自定义计数器（本模组命名空间的统计）。 */
    private static final String KEY_COUNTERS = "XlvbAchCounters";
    /** 玩家持久数据：到访过的群系。 */
    private static final String KEY_BIOMES = "XlvbVisitedBiomes";
    /** 玩家持久数据：到访过的维度。 */
    private static final String KEY_DIMENSIONS = "XlvbVisitedDimensions";

    private XlAchievementMachine() {
    }

    // ------------------------------------------------------------------ 查询

    /** advancement 是否已达成（取不到 advancement 时返回 false）。 */
    public static boolean isDone(@Nullable ServerPlayer player, ResourceLocation id) {
        if (player == null) {
            return false;
        }
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        if (advancement == null) {
            return false;
        }
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    /** 前置成就是否全部达成。 */
    public static boolean arePrerequisitesMet(@Nullable ServerPlayer player, XlAchievementDefinition def) {
        if (player == null || def == null) {
            return false;
        }
        for (ResourceLocation prerequisite : def.prerequisites()) {
            if (!isDone(player, prerequisite)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ 授予

    /**
     * 按步进累计后授予。
     *
     * @return 本次是否真的授予了成就
     */
    public static boolean awardSteps(ServerPlayer player, ResourceLocation id, int target, int steps) {
        if (player == null || id == null) {
            return false;
        }
        if (isDone(player, id)) {
            return false;
        }
        int safeTarget = Math.max(1, target);
        int current = progress(player, id);
        int next = Math.min(current + Math.max(1, steps), safeTarget);
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        if (advancement == null) {
            setProgress(player, id, Math.min(next, safeTarget - 1));
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 找不到 advancement {}，进度停在 {}", id, safeTarget - 1);
            return false;
        }
        player.getAdvancements().award(advancement, STEP_CRITERION);
        setProgress(player, id, next);
        return true;
    }

    /** 一次性授予（统计/群系类：达标即满）。 */
    public static boolean awardAll(ServerPlayer player, ResourceLocation id, int target) {
        if (player == null || id == null) {
            return false;
        }
        if (isDone(player, id)) {
            return false;
        }
        Advancement advancement = player.server.getAdvancements().getAdvancement(id);
        if (advancement == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 找不到 advancement {}，本次不授予", id);
            return false;
        }
        player.getAdvancements().award(advancement, STEP_CRITERION);
        setProgress(player, id, Math.max(1, target));
        return true;
    }

    /**
     * 多类型击杀：每种被击杀实体各记一份，按 {@code mode} 收束。
     *
     * <p>{@code and} 要求所有子目标都达标；{@code or} 任一达标即可（旧工程同款）。</p>
     *
     * @return 本次是否真的授予了成就
     */
    public static boolean awardMultiTypeKill(ServerPlayer player, XlAchievementDefinition def, LivingEntity killed) {
        if (player == null || def == null) {
            return false;
        }
        if (isDone(player, def.id())) {
            return false;
        }
        XlAchievementDefinition.Conditions conditions = def.conditions();
        if (conditions == null || conditions.kills().isEmpty()) {
            return awardSteps(player, def.id(), def.targetCount(), 1);
        }
        var matched = XlAchievementMatcher.findKillCondition(killed, conditions);
        if (matched.isEmpty()) {
            return false;
        }
        String killedKey = matched.get().entity();
        String counterKey = def.id() + "|" + killedKey;
        int value = counter(player, counterKey) + 1;
        setCounter(player, counterKey, value);

        boolean and = "and".equals(conditions.mode());
        boolean complete = and;
        int total = 0;
        for (XlAchievementDefinition.KillCondition killCondition : conditions.kills()) {
            int reached = matched.get() == killCondition
                    ? value
                    : counter(player, def.id() + "|" + killCondition.entity());
            total += Math.min(reached, killCondition.criteriaCount());
            boolean ok = reached >= killCondition.criteriaCount();
            if (and) {
                complete &= ok;
            } else {
                complete |= ok;
            }
        }
        if (!complete) {
            return false;
        }
        if (!awardAll(player, def.id(), Math.max(1, total))) {
            return false;
        }
        // 达成后清掉子计数，避免数据修正后重复累计
        for (XlAchievementDefinition.KillCondition killCondition : conditions.kills()) {
            setCounter(player, def.id() + "|" + killCondition.entity(), 0);
        }
        return true;
    }

    // ------------------------------------------------------------------ 统计值

    /**
     * 读一个统计键的值。
     *
     * <ul>
     *   <li>本模组命名空间（{@code xlvergilbaubles:xxx}）= 自己记账的计数器；</li>
     *   <li>{@code play_time_*} 系列映射到原版 {@code play_time}（单位 tick）；</li>
     *   <li>其它走原版 {@code CUSTOM_STAT} 表。</li>
     * </ul>
     */
    public static int statValue(ServerPlayer player, String statId) {
        if (player == null || statId == null) {
            return 0;
        }
        ResourceLocation rl = ResourceLocation.tryParse(statId);
        if (rl == null) {
            return 0;
        }
        if (rl.getNamespace().equals(Xlvergilbaubles.MODID)) {
            if (rl.getPath().startsWith("play_time")) {
                return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
            }
            return counter(player, statId);
        }
        ResourceLocation canonical = BuiltInRegistries.CUSTOM_STAT.get(rl);
        if (canonical == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 未知统计键 {}（按 0 处理）", statId);
            return 0;
        }
        return player.getStats().getValue(Stats.CUSTOM.get(canonical));
    }

    // ------------------------------------------------------------------ 群系 / 维度

    /** 记录玩家当前所在群系与维度（每 20 tick 调一次）。 */
    public static void recordCurrentBiome(ServerPlayer player) {
        if (player == null) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        String dimension = player.level().dimension().location().toString();
        CompoundTag dimensions = data.contains(KEY_DIMENSIONS, CompoundTag.TAG_COMPOUND)
                ? data.getCompound(KEY_DIMENSIONS)
                : new CompoundTag();
        dimensions.putBoolean(dimension, true);
        data.put(KEY_DIMENSIONS, dimensions);

        player.level().getBiome(player.blockPosition()).unwrapKey().ifPresent(biomeKey -> {
            String biomeId = biomeKey.location().toString();
            CompoundTag biomes = data.contains(KEY_BIOMES, CompoundTag.TAG_COMPOUND)
                    ? data.getCompound(KEY_BIOMES)
                    : new CompoundTag();
            biomes.putBoolean(biomeId, true);
            data.put(KEY_BIOMES, biomes);
        });
    }

    /** 是否到访过该群系。 */
    public static boolean hasVisitedBiome(ServerPlayer player, String biomeId) {
        if (player == null || biomeId == null) {
            return false;
        }
        CompoundTag data = player.getPersistentData();
        return data.contains(KEY_BIOMES, CompoundTag.TAG_COMPOUND)
                && data.getCompound(KEY_BIOMES).getBoolean(biomeId);
    }

    /** 是否到访过该维度。 */
    public static boolean hasVisitedDimension(ServerPlayer player, String dimensionId) {
        if (player == null || dimensionId == null) {
            return false;
        }
        CompoundTag data = player.getPersistentData();
        return data.contains(KEY_DIMENSIONS, CompoundTag.TAG_COMPOUND)
                && data.getCompound(KEY_DIMENSIONS).getBoolean(dimensionId);
    }

    // ------------------------------------------------------------------ 进度存取

    /** 某成就的累计进度。 */
    public static int progress(ServerPlayer player, ResourceLocation id) {
        if (player == null || id == null) {
            return 0;
        }
        CompoundTag root = player.getPersistentData();
        if (!root.contains(KEY_PROGRESS, CompoundTag.TAG_COMPOUND)) {
            return 0;
        }
        return root.getCompound(KEY_PROGRESS).getInt(id.toString());
    }

    private static void setProgress(ServerPlayer player, ResourceLocation id, int value) {
        CompoundTag root = player.getPersistentData();
        CompoundTag progress = root.contains(KEY_PROGRESS, CompoundTag.TAG_COMPOUND)
                ? root.getCompound(KEY_PROGRESS)
                : new CompoundTag();
        progress.putInt(id.toString(), value);
        root.put(KEY_PROGRESS, progress);
    }

    /** 自定义计数器值。 */
    public static int counter(ServerPlayer player, String key) {
        if (player == null || key == null) {
            return 0;
        }
        CompoundTag root = player.getPersistentData();
        if (!root.contains(KEY_COUNTERS, CompoundTag.TAG_COMPOUND)) {
            return 0;
        }
        return root.getCompound(KEY_COUNTERS).getInt(key);
    }

    /** 自定义计数器 +delta，返回新值。 */
    public static int addCounter(ServerPlayer player, String key, int delta) {
        int value = counter(player, key) + delta;
        setCounter(player, key, value);
        return value;
    }

    private static void setCounter(ServerPlayer player, String key, int value) {
        CompoundTag root = player.getPersistentData();
        CompoundTag counters = root.contains(KEY_COUNTERS, CompoundTag.TAG_COMPOUND)
                ? root.getCompound(KEY_COUNTERS)
                : new CompoundTag();
        counters.putInt(key, value);
        root.put(KEY_COUNTERS, counters);
    }

    /** 调试用：清空全部成就进度（命令/测试用，不做游戏内入口）。 */
    public static void resetAll(ServerPlayer player) {
        if (player == null) {
            return;
        }
        CompoundTag root = player.getPersistentData();
        root.remove(KEY_PROGRESS);
        root.remove(KEY_COUNTERS);
    }

    /** 全部已载入定义的 id 列表（日志/调试用）。 */
    public static List<ResourceLocation> ids() {
        return XlAchievementDefinitions.all().stream().map(XlAchievementDefinition::id).toList();
    }
}
