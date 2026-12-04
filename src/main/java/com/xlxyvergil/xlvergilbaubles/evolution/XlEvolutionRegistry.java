package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

/**
 * 进化边注册表，由 {@link XlDefinitionReloadListener} 在数据包重载时整体替换。
 *
 * <p>与 {@link XlAchievementDefinitions} 同样的静态表 + volatile 整体换引用策略：
 * 执行器在事件线程里被调用，读到的永远是一张完整表。</p>
 */
public final class XlEvolutionRegistry {

    /** 成就 id → 该成就触发的进化边。 */
    private static volatile Map<ResourceLocation, List<XlEvolutionDefinition>> byAchievement = Collections.emptyMap();
    /** 全部边（保持数据顺序）。 */
    private static volatile List<XlEvolutionDefinition> all = Collections.emptyList();

    private XlEvolutionRegistry() {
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
