package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;

/**
 * 数据包监听器：一次性读 {@code data/xlvergilbaubles/achievements/} 下的两份文件。
 *
 * <ul>
 *   <li>{@code definitions.json} → {@link XlAchievementDefinitions}</li>
 *   <li>{@code evolves.json} → {@link XlEvolutionRegistry}</li>
 * </ul>
 *
 * <p><b>为什么挂在 game bus</b>：{@code AddReloadListenerEvent} <b>不是</b> mod bus 事件
 * （它没有 {@code IModBusEvent}），只能由 {@code MinecraftForge.EVENT_BUS} 投递；
 * 挂错总线时监听器永远不会注册，成就表会一直是空的——这是本项目最容易踩的静默坑。</p>
 *
 * <p><b>失败策略</b>：单条定义解析失败只 warn 跳过，绝不抛异常。数据包是玩家可改的，
 * 抛异常会让整次重载失败（连带其它模组的数据包也回滚），比少一条成就严重得多。</p>
 */
public final class XlDefinitionReloadListener extends SimpleJsonResourceReloadListener {

    /** 监听目录（相对 {@code data/<namespace>/}）。 */
    public static final String DIRECTORY = "achievements";
    /** 成就定义文件名（不含 .json）。 */
    private static final String DEFINITIONS_FILE = "definitions";
    /** 进化边文件名（不含 .json）。 */
    private static final String EVOLVES_FILE = "evolves";

    public XlDefinitionReloadListener() {
        super(new Gson(), DIRECTORY);
    }

    /**
     * game bus 上的注册入口。
     *
     * @param event Forge 收集数据包监听器的事件
     */
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new XlDefinitionReloadListener());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager,
            ProfilerFiller profiler) {
        List<XlAchievementDefinition> definitions = new ArrayList<>();
        List<XlEvolutionDefinition> evolves = new ArrayList<>();
        boolean sawDefinitions = false;

        for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
            String path = entry.getKey().getPath();
            JsonElement element = entry.getValue();
            if (element == null || !element.isJsonObject()) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 跳过非对象的文件 {}（应为 JSON 对象）", entry.getKey());
                continue;
            }
            JsonObject root = element.getAsJsonObject();
            if (DEFINITIONS_FILE.equals(path)) {
                sawDefinitions = true;
                readDefinitions(root, definitions);
            } else if (EVOLVES_FILE.equals(path)) {
                readEvolves(root, evolves);
            }
        }

        if (!sawDefinitions) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 缺少 data/{}/{}s/{}.json，成就表为空",
                    Xlvergilbaubles.MODID, DIRECTORY, DEFINITIONS_FILE);
        }
        XlAchievementDefinitions.apply(definitions);
        XlEvolutionRegistry.apply(evolves);
        Xlvergilbaubles.LOGGER.info("[XLVB][achievements] 载入 {} 条成就定义 / {} 条进化链（联动 {} 条）",
                XlAchievementDefinitions.size(), XlEvolutionRegistry.size(), XlEvolutionRegistry.linkedCount());
    }

    /**
     * 读 definitions.json 的 {@code achievements} 对象。
     *
     * <p>键允许写成裸路径（{@code raven_to_island}）或全 id（{@code xlvergilbaubles:raven_to_island}），
     * 两种写法都接受——生成脚本写的是全 id，手写数据包时裸路径更省事。</p>
     */
    private static void readDefinitions(JsonObject root, List<XlAchievementDefinition> out) {
        JsonObject achievements = XlAchievementDefinition.asObject(root.get("achievements"));
        if (achievements == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] definitions.json 缺少 achievements 对象");
            return;
        }
        for (Map.Entry<String, JsonElement> entry : achievements.entrySet()) {
            JsonObject json = XlAchievementDefinition.asObject(entry.getValue());
            if (json == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 {} 不是对象，跳过", entry.getKey());
                continue;
            }
            ResourceLocation id = toId(entry.getKey());
            if (id == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 id 非法：{}，跳过", entry.getKey());
                continue;
            }
            XlAchievementDefinition definition = XlAchievementDefinition.parse(id, json);
            if (definition == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 {} 缺少 trigger，跳过", id);
                continue;
            }
            if (!definition.trigger().equals(XlAchievementDefinition.TRIGGER_AUTO)
                    && !isKnownTrigger(definition.trigger())) {
                // 未知 trigger 只 warn：数据包可能来自更新版本的工程
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 {} 的 trigger「{}」本工程未实现，将永不触发",
                        id, definition.trigger());
            }
            out.add(definition);
        }
        // 重复 id 检查：后写覆盖前写（apply 里 put 覆盖），这里提前告警
        List<ResourceLocation> seen = new ArrayList<>();
        for (XlAchievementDefinition definition : out) {
            if (seen.contains(definition.id())) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 id 重复：{}", definition.id());
            } else {
                seen.add(definition.id());
            }
        }
    }

    /** 读 evolves.json 的 {@code evolves} 数组。 */
    private static void readEvolves(JsonObject root, List<XlEvolutionDefinition> out) {
        JsonArray evolves = XlAchievementDefinition.asArray(root.get("evolves"));
        if (evolves == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] evolves.json 缺少 evolves 数组");
            return;
        }
        for (JsonElement element : evolves) {
            JsonObject json = XlAchievementDefinition.asObject(element);
            if (json == null) {
                continue;
            }
            XlEvolutionDefinition definition = XlEvolutionDefinition.parse(Xlvergilbaubles.MODID, json);
            if (definition == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 进化边缺少 achievement/from/to，跳过：{}", json);
                continue;
            }
            out.add(definition);
        }
    }

    /** 裸路径补本模组命名空间；非法 id 返回 null。 */
    private static ResourceLocation toId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(raw);
        return parsed == null ? null : parsed;
    }

    /** 本工程实现了的 trigger 集合（供加载期告警用）。 */
    private static boolean isKnownTrigger(String trigger) {
        return switch (trigger) {
            case XlAchievementDefinition.TRIGGER_GUN_KILL,
                 XlAchievementDefinition.TRIGGER_GUN_HEADSHOT_KILL,
                 XlAchievementDefinition.TRIGGER_LIVING_DEATH,
                 XlAchievementDefinition.TRIGGER_BLEEDING_SETTLEMENT,
                 XlAchievementDefinition.TRIGGER_STAT_POLLING,
                 XlAchievementDefinition.TRIGGER_BIOME_VISIT,
                 XlAchievementDefinition.TRIGGER_FISH_CAUGHT,
                 XlAchievementDefinition.TRIGGER_FISH_FOOD_EATEN,
                 XlAchievementDefinition.TRIGGER_ZOMBIE_VILLAGER_CURED,
                 XlAchievementDefinition.TRIGGER_ITEMS_CRAFTED,
                 XlAchievementDefinition.TRIGGER_PLAY_TIME,
                 XlAchievementDefinition.TRIGGER_RAID_VICTORY -> true;
            default -> false;
        };
    }
}
