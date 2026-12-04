package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.capability.XlPlayerDataCapability;

import net.minecraft.advancements.Advancement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.LivingEntity;

/**
 * 成就授予机：进度记账、原版 advancement 授予、统计值读取、群系/维度到访记录。
 *
 * <p><b>为什么进度要自己记账</b>：本工程的 advancement 只有一条 {@code minecraft:impossible} 条件，
 * 「杀 30 只」「钓 200 条」这类多步进度无处可放，必须自己在玩家侧累计，够数了才手动 award。</p>
 *
 * <p><b>存哪儿</b>：S13 之前暂存在 {@code player.getPersistentData()}（Forge 随玩家存档读写），
 * S13 落地玩家能力后改由 {@link XlPlayerDataCapability} 承载 —— 类注释不变的部分是
 * 「服务端主线程读写」这条约束；旧数据的迁移由能力自己在首次取用时完成
 * （{@code Handler#migrateFromPersistentData}，导入后删旧键，幂等）。</p>
 *
 * <p><b>失败策略</b>：advancement 取不到时（数据包没装、id 拼错）<b>绝不把进度标满</b>，
 * 只把进度压回 {@code 目标-1}，等数据修好后下一次触发即可达成——旧工程同款取舍，
 * 避免出现「进度算完但成就永远拿不到」的幽灵状态。</p>
 */
public final class XlAchievementMachine {

    /** 每份 advancement 里唯一那条条件键（与生成脚本写死的键名一致）。 */
    private static final String STEP_CRITERION = "step_1";

    /**
     * 「佩戴时长」统计键的前缀：{@code xlvergilbaubles:play_time_<变体 id>}。
     *
     * <p>无后缀的 {@code xlvergilbaubles:play_time} 表示<b>总游戏时长</b>，这里带后缀的表示
     * <b>佩戴该饰品的时长</b>。旧工程只认 {@code tcc:} 前缀，而数据写的是 {@code xlvergilbaubles:}
     * 前缀 → 旧版这条成就的进度恒 0（缺陷，不是语义要求，见 evolution-chain-audit §9-G）。</p>
     */
    public static final String WORN_TIME_KEY_PREFIX = "play_time_";

    /**
     * 佩戴时长的累计周期（tick），必须与调用方
     * {@code XlvbTickEvents} 的 20 tick 轮询周期一致；每次累计 {@link #WORN_TIME_DELTA}，
     * 使计数单位与原版 {@code play_time} 一致（1 = 1 tick），否则 {@code criteria_count=432000}
     * 会被解读成 120 小时而不是 6 小时。
     */
    public static final int WORN_TIME_POLL_TICKS = 20;

    /** 每次轮询给佩戴时长累加的 tick 数（= 轮询周期，保证单位是 tick 不漂移）。 */
    public static final int WORN_TIME_DELTA = WORN_TIME_POLL_TICKS;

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
        // 阈值判定（旧工程 RuleAdvancementMapping 的取舍）：累计到目标才发成就，否则只记账。
        // 少了这一步，「杀 1 只」会直接点亮「杀 200 只」——一次射击连发三条成就的根因之一。
        if (next < safeTarget) {
            setProgress(player, id, next);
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
     *   <li>{@code xlvergilbaubles:play_time}（无后缀）= 原版总游戏时长 {@code Stats.PLAY_TIME}（tick）；</li>
     *   <li>{@code xlvergilbaubles:play_time_<variant>}（带后缀）= <b>佩戴该饰品的时长</b>，
     *       走本模组自己的计数器（{@link #accumulateWornTime} 累加），单位同样是 tick；</li>
     *   <li>本模组命名空间的其它键 = 自己记账的计数器；</li>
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
            if (rl.getPath().equals("play_time")) {
                return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
            }
            // 带物品后缀的 play_time_* 与其它自定义计数器走同一份账本：
            // 「佩戴时长」不是原版统计能表达的语义，硬映射到总时长等于把两条成就挤到同一个数上。
            return counter(player, statId);
        }
        ResourceLocation canonical = BuiltInRegistries.CUSTOM_STAT.get(rl);
        if (canonical == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 未知统计键 {}（按 0 处理）", statId);
            return 0;
        }
        return player.getStats().getValue(Stats.CUSTOM.get(canonical));
    }

    /** 统计键是否是「佩戴某饰品时长」形态（{@code xlvergilbaubles:play_time_<变体>}）。 */
    public static boolean isWornTimeStat(@Nullable String statId) {
        ResourceLocation rl = statId == null ? null : ResourceLocation.tryParse(statId);
        return rl != null
                && rl.getNamespace().equals(Xlvergilbaubles.MODID)
                && rl.getPath().startsWith(WORN_TIME_KEY_PREFIX)
                && rl.getPath().length() > WORN_TIME_KEY_PREFIX.length();
    }

    /**
     * 从「佩戴时长」统计键解出饰品变体 id（{@code xlvergilbaubles:play_time_qishi_zhijian}
     * → {@code xlvergilbaubles:qishi_zhijian}）；不是该形态时返回 {@code null}。
     */
    @Nullable
    public static String wornTimeVariantOf(@Nullable String statId) {
        if (!isWornTimeStat(statId)) {
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(statId);
        return Xlvergilbaubles.MODID + ":" + rl.getPath().substring(WORN_TIME_KEY_PREFIX.length());
    }

    /**
     * 累计「佩戴时长」：对每条 {@code play_time} 定义，若它对应的饰品正被佩戴，就给该统计键
     * 加上 {@link #WORN_TIME_DELTA} 个 tick。
     *
     * <p>调用方是 {@code XlAchievementHandler.onPlayerTick}（每 {@link #WORN_TIME_POLL_TICKS} tick
     * 一次），故 delta 取轮询周期本身，累加值与真实经过的 tick 数一致。</p>
     */
    public static void accumulateWornTime(ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (XlAchievementDefinition definition : XlAchievementDefinitions
                .byTrigger(XlAchievementDefinition.TRIGGER_PLAY_TIME)) {
            XlAchievementDefinition.Conditions conditions = definition.conditions();
            String stat = conditions == null ? null : conditions.stat();
            String variant = wornTimeVariantOf(stat);
            if (variant == null) {
                // 无后缀的 play_time 是原版总时长，不需要累加；其它异常形态同理跳过。
                continue;
            }
            if (!XlAchievementMatcher.hasEquipped(player, variant)) {
                continue;
            }
            addCounter(player, stat, WORN_TIME_DELTA);
        }
    }

    /**
     * 玩家死亡后清零「佩戴时长」累计。
     *
     * <p>语义按「一条命内佩戴了多久」计量（旧版 {@code CurioPlaytimeTracker} 在死亡时重置每条饰品的
     * 佩戴计时），换维度不重置。只处理带后缀的 {@code play_time_*} 键：无后缀的
     * {@code play_time} 是原版总时长，归原版统计表管，不该被本方法改写。</p>
     *
     * @param player 死亡后的玩家（{@code PlayerEvent.Clone} 的 {@code replacement}）；为空时直接返回
     */
    public static void resetWornTimeOnDeath(@Nullable ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (XlAchievementDefinition definition : XlAchievementDefinitions
                .byTrigger(XlAchievementDefinition.TRIGGER_PLAY_TIME)) {
            XlAchievementDefinition.Conditions conditions = definition.conditions();
            String stat = conditions == null ? null : conditions.stat();
            if (!isWornTimeStat(stat)) {
                continue;
            }
            setCounter(player, stat, 0);
        }
    }

    // ------------------------------------------------------------------ 群系 / 维度

    /** 记录玩家当前所在群系与维度（每 20 tick 调一次）。 */
    public static void recordCurrentBiome(ServerPlayer player) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        if (handler == null) {
            return;
        }
        handler.addVisitedDimension(player.level().dimension().location().toString());
        player.level().getBiome(player.blockPosition()).unwrapKey()
                .ifPresent(biomeKey -> handler.addVisitedBiome(biomeKey.location().toString()));
        // 群系/维度条件是 tooltip 里要显示「是否到访」的一项，到访后必须重新下发
        XlAchievementDataStore.markProgressDirty(player);
    }

    /** 是否到访过该群系。 */
    public static boolean hasVisitedBiome(ServerPlayer player, String biomeId) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        return handler != null && biomeId != null && handler.hasVisitedBiome(biomeId);
    }

    /** 是否到访过该维度。 */
    public static boolean hasVisitedDimension(ServerPlayer player, String dimensionId) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        return handler != null && dimensionId != null && handler.hasVisitedDimension(dimensionId);
    }

    // ------------------------------------------------------------------ 进度存取

    /** 某成就的累计进度。 */
    public static int progress(ServerPlayer player, ResourceLocation id) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        return handler == null || id == null ? 0 : handler.progress(id.toString());
    }

    private static void setProgress(ServerPlayer player, ResourceLocation id, int value) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        if (handler == null || id == null) {
            return;
        }
        handler.setProgress(id.toString(), value);
        // 唯一的进度写入点 → 唯一的置脏点：tooltip 的 x/y 与成就判定共用这份账本
        XlAchievementDataStore.markProgressDirty(player);
    }

    /** 自定义计数器值。 */
    public static int counter(ServerPlayer player, String key) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        return handler == null || key == null ? 0 : handler.counter(key);
    }

    /** 自定义计数器 +delta，返回新值。 */
    public static int addCounter(ServerPlayer player, String key, int delta) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        if (handler == null || key == null) {
            return 0;
        }
        int value = handler.addCounter(key, delta);
        // 统计类触发（下矿/垂钓/交易等）走 addCounter，同样要下发给 tooltip
        XlAchievementDataStore.markProgressDirty(player);
        return value;
    }

    private static void setCounter(ServerPlayer player, String key, int value) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        if (handler == null || key == null) {
            return;
        }
        handler.setCounter(key, value);
        // 子击杀计数同样要下发（多类型击杀的 tooltip 显示「每种 n/target」）
        XlAchievementDataStore.markProgressDirty(player);
    }

    /** 调试用：清空全部成就进度（命令/测试用，不做游戏内入口）。 */
    public static void resetAll(ServerPlayer player) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        if (handler == null) {
            return;
        }
        handler.clearProgressAndCounters();
    }

    /** 全部已载入定义的 id 列表（日志/调试用）。 */
    public static List<ResourceLocation> ids() {
        return XlAchievementDefinitions.all().stream().map(XlAchievementDefinition::id).toList();
    }
}
