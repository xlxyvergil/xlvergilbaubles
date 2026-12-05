package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;

/**
 * 进化边注册表，由 {@link XlAchievementDataStore} 在装载 config 文件时整体替换。
 *
 * <p>进化链不再是独立文件：每条定义自己的 {@code reward}（{@code type=evolve}）就是一条边，
 * 由 {@link #applyFromRewards} 反推出来 —— 这正是旧工程 {@code achievement_definitions.json}
 * 的单文件形态。</p>
 *
 * <p>与 {@link XlAchievementDefinitions} 同样的静态表 + volatile 整体换引用策略：
 * 执行器在事件线程里被调用，读到的永远是一张完整表。</p>
 */
public final class XlEvolutionRegistry {

    /**
     * {@code material}/{@code requireBound} 在旧单文件 schema 里没有字段，一律取代码默认值。
     *
     * <p>与 {@link XlEvolutionExecutor#DEFAULT_MATERIAL_PATH} 同源：旧铁砧实现里材料固定是
     * 崩坏结晶（按 path 跨命名空间匹配），左槽也固定要求已绑定；36 条边原本全部取这两个值，
     * 因此写死默认值与历史行为等价。</p>
     */
    public static final String DEFAULT_MATERIAL = XlEvolutionExecutor.DEFAULT_MATERIAL_PATH;

    /** 旧铁砧实现硬要求左槽已绑定，故默认 true。 */
    public static final boolean DEFAULT_REQUIRE_BOUND = true;

    /** 成就 id → 该成就触发的进化边。 */
    private static volatile Map<ResourceLocation, List<XlEvolutionDefinition>> byAchievement = Collections.emptyMap();
    /** 全部边（保持数据顺序）。 */
    private static volatile List<XlEvolutionDefinition> all = Collections.emptyList();

    private XlEvolutionRegistry() {
    }

    /**
     * 从成就定义的 {@code reward} 反推进化边并整体替换。
     *
     * <p>只认 {@code reward.type == "evolve"} 且 {@code item}/{@code to} 都写全的定义；缺字段只 warn
     * 跳过该条（配置文件是玩家可改的）。联动条目一并搬进 {@code linked}，{@code autoAchievements}
     * 原样保留 —— 与旧单文件里 reward 的语义完全一致。</p>
     *
     * @param definitions 已解析的成就定义
     */
    public static void applyFromRewards(Collection<XlAchievementDefinition> definitions) {
        List<XlEvolutionDefinition> edges = new ArrayList<>();
        for (XlAchievementDefinition definition : definitions) {
            XlAchievementDefinition.Reward reward = definition.reward();
            if (reward == null || !reward.isEvolve()) {
                continue;
            }
            String from = reward.item();
            String to = reward.to();
            if (from == null || from.isBlank() || to == null || to.isBlank()) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 {} 的 evolve 奖励缺少 item/to，进化链跳过",
                        definition.id());
                continue;
            }
            List<XlEvolutionDefinition.LinkedEdges> linked = new ArrayList<>();
            for (XlAchievementDefinition.LinkedEvolve link : reward.linkedEvolves()) {
                if (link.item() == null || link.to() == null) {
                    continue;
                }
                linked.add(new XlEvolutionDefinition.LinkedEdges(link.item(), link.to()));
            }
            edges.add(new XlEvolutionDefinition(
                    definition.id(),
                    from,
                    to,
                    reward.bindToPlayer(),
                    DEFAULT_MATERIAL,
                    DEFAULT_REQUIRE_BOUND,
                    linked,
                    reward.autoAchievements()));
        }
        apply(edges);
    }

    /**
     * 整体替换。
     *
     * @param definitions 已解析的进化边
     */
    public static void apply(List<XlEvolutionDefinition> definitions) {
        Map<ResourceLocation, List<XlEvolutionDefinition>> map = new HashMap<>();
        List<XlEvolutionDefinition> list = new ArrayList<>();
        for (XlEvolutionDefinition definition : definitions) {
            map.computeIfAbsent(definition.achievement(), key -> new ArrayList<>()).add(definition);
            list.add(definition);
        }
        byAchievement = Collections.unmodifiableMap(map);
        all = Collections.unmodifiableList(list);
    }

    public static void clear() {
        apply(List.of());
    }

    /** 该成就触发的进化边（无则空列表）。 */
    public static List<XlEvolutionDefinition> forAchievement(@Nullable ResourceLocation achievementId) {
        if (achievementId == null) {
            return List.of();
        }
        List<XlEvolutionDefinition> list = byAchievement.get(achievementId);
        return list == null ? List.of() : list;
    }

    public static List<XlEvolutionDefinition> all() {
        return all;
    }

    /** 主链条数（联动条数单独算，见 {@link #linkedCount()}）。 */
    public static int size() {
        return all.size();
    }

    /** 联动条数（所有边的 linked 之和）。 */
    public static int linkedCount() {
        int count = 0;
        for (XlEvolutionDefinition definition : all) {
            count += definition.linked().size();
        }
        return count;
    }
}
