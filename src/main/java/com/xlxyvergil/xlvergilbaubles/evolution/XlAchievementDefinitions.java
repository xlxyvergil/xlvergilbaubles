package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

/**
 * 成就定义的运行期注册表，由 {@link XlAchievementDataStore} 在装载 config 文件时整体替换。
 *
 * <p><b>为什么是静态而不是实例</b>：触发点散落在事件分派层（击杀、钓鱼、合成、轮询……），
 * 那 些位置拿不到监听器实例。旧工程同样用静态表，这里保持一致。</p>
 *
 * <p><b>线程模型</b>：只在服务端主线程（服务器启动 / 登录 / {@code /reload}）里整体替换，注入用
 * {@link #apply(List)} 里「先建新表、再整体换引用」，读方永远看到一张完整的表。</p>
 */
public final class XlAchievementDefinitions {

    /** id → 定义。 */
    private static volatile Map<ResourceLocation, XlAchievementDefinition> byId = Collections.emptyMap();
    /** trigger → 定义列表（触发点是「按 trigger 捞一批」，建索引避免每次全表扫）。 */
    private static volatile Map<String, List<XlAchievementDefinition>> byTrigger = Collections.emptyMap();
    /** 全部定义（保持数据文件顺序，便于日志与调试）。 */
    private static volatile List<XlAchievementDefinition> all = Collections.emptyList();

    private XlAchievementDefinitions() {
    }

    /**
     * 整体替换定义表。
     *
     * @param definitions 已解析的定义；同 id 重复时后者覆盖前者（并已在监听器里 warn）
     */
    public static void apply(List<XlAchievementDefinition> definitions) {
        Map<ResourceLocation, XlAchievementDefinition> idMap = new LinkedHashMap<>();
        Map<String, List<XlAchievementDefinition>> triggerMap = new HashMap<>();
        for (XlAchievementDefinition def : definitions) {
            idMap.put(def.id(), def);
            triggerMap.computeIfAbsent(def.trigger(), key -> new ArrayList<>()).add(def);
        }
        byId = Collections.unmodifiableMap(idMap);
        byTrigger = Collections.unmodifiableMap(triggerMap);
        all = Collections.unmodifiableList(new ArrayList<>(idMap.values()));
    }

    /** 清空（重载开始时调用，失败时保留旧表而不是变成空表——这里提供显式清空备用）。 */
    public static void clear() {
        apply(List.of());
    }

    @Nullable
    public static XlAchievementDefinition get(@Nullable ResourceLocation id) {
        return id == null ? null : byId.get(id);
    }

    @Nullable
    public static XlAchievementDefinition get(@Nullable String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        return parsed == null ? null : byId.get(parsed);
    }

    /** 按 trigger 取一批定义（无匹配返回空列表，不返回 null）。 */
    public static List<XlAchievementDefinition> byTrigger(@Nullable String trigger) {
        if (trigger == null) {
            return List.of();
        }
        List<XlAchievementDefinition> list = byTrigger.get(trigger);
        return list == null ? List.of() : list;
    }

    public static Collection<XlAchievementDefinition> all() {
        return all;
    }

    public static int size() {
        return all.size();
    }
}
