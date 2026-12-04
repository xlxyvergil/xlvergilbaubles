package com.xlxyvergil.xlvergilbaubles.client;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.tcclib.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementDefinition;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 客户端的成就定义只读快照（tooltip 用）。
 *
 * <p><b>与 {@link XlvbClientAchievementView} 的分工</b>：那个类只抽「进化边」给 JEI 画路径，
 * 不保留 trigger/conditions；tooltip 要显示「达成条件 / 计数 / 是否达成」，必须拿到
 * 完整的定义对象，所以这里另存一份<b>解析后</b>的定义表。两者读的是同一份下发文本
 * （{@code SyncAchievementDefinitionsS2CPacket}），不会出现两套数据源。</p>
 *
 * <p><b>回退顺序</b>：服务端下发 → jar 内种子
 * （{@code /xlvergilbaubles_defaults/achievement_definitions.json}）。
 * 单人游戏进世界前、或服务端尚未加载定义表时，种子保证 tooltip 仍有条件可显示。</p>
 *
 * <p>只读、只在客户端主线程访问（定义表在收到包时整体替换，不做增量合并）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class XlvbClientAchievements {

    private static final String SEED_RESOURCE = "/xlvergilbaubles_defaults/achievement_definitions.json";
    /** 与 {@code SyncAchievementDefinitionsS2CPacket#FORMAT_VERSION} 对齐；版本不符时只记日志仍尝试解析。 */
    private static final int EXPECTED_FORMAT_VERSION = 1;

    /** id（{@code namespace:path}）→ 定义；保持文件顺序，tooltip 取第一条命中的即可稳定。 */
    private static final Map<String, XlAchievementDefinition> BY_ID = new LinkedHashMap<>();
    /** 物品 id → 与之相关的成就 id（发奖 / 进化目标 / 联动进化目标 / 佩戴条件），按优先级排序。 */
    private static final Map<String, List<String>> BY_ITEM = new LinkedHashMap<>();
    /** 成就 id → (locale → 标题)，来自定义表的 {@code display.title}。 */
    private static final Map<String, Map<String, String>> TITLES = new LinkedHashMap<>();

    private static boolean synced;
    private static boolean seedLoaded;

    private XlvbClientAchievements() {
    }

    // ============================================================== 装载

    /** 服务端下发的定义文本（{@code SyncAchievementDefinitionsS2CPacket} 的落地口）。 */
    public static synchronized void applySynced(@Nullable String json, int formatVersion) {
        if (formatVersion != EXPECTED_FORMAT_VERSION) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 客户端成就定义格式版本 {} 与服务端期望 {} 不一致，仍尝试解析",
                    formatVersion, EXPECTED_FORMAT_VERSION);
        }
        if (json == null || json.isBlank()) {
            return;
        }
        if (parse(json)) {
            synced = true;
            seedLoaded = true;
        }
    }

    /** 清空（断连时调用；下次取用会重新读 jar 内种子）。 */
    public static synchronized void clear() {
        BY_ID.clear();
        BY_ITEM.clear();
        TITLES.clear();
        synced = false;
        seedLoaded = false;
    }

    public static boolean isSynced() {
        return synced;
    }

    /** 保证至少有一份表可用（没有同步数据时读 jar 内种子）。 */
    public static void ensureLoaded() {
        if (!BY_ID.isEmpty() || seedLoaded) {
            return;
        }
        seedLoaded = true;
        try (InputStream stream = XlvbClientAchievements.class.getResourceAsStream(SEED_RESOURCE)) {
            if (stream == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 客户端找不到种子 {}，tooltip 不显示成就条件", SEED_RESOURCE);
                return;
            }
            String text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            parse(text);
        } catch (Exception exception) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 客户端读取种子 {} 失败", SEED_RESOURCE, exception);
        }
    }

    /**
     * 解析定义文本，成功时整体替换三张表。
     *
     * @return 是否解析出了至少一条定义
     */
    private static boolean parse(String json) {
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (parsed == null || !parsed.isJsonObject()) {
                return false;
            }
            root = parsed.getAsJsonObject();
        } catch (RuntimeException exception) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 客户端成就定义不是合法 JSON，保留旧表", exception);
            return false;
        }
        JsonObject achievements = root;
        if (root.has("achievements") && root.get("achievements").isJsonObject()) {
            achievements = root.getAsJsonObject("achievements");
        }

        Map<String, XlAchievementDefinition> byId = new LinkedHashMap<>();
        Map<String, Map<String, String>> titles = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : achievements.entrySet()) {
            if (entry.getValue() == null || !entry.getValue().isJsonObject()) {
                continue;
            }
            ResourceLocation id = normalize(entry.getKey());
            if (id == null) {
                continue;
            }
            JsonObject definitionJson = entry.getValue().getAsJsonObject();
            XlAchievementDefinition definition = XlAchievementDefinition.parse(id, definitionJson);
            if (definition == null) {
                continue;
            }
            byId.put(id.toString(), definition);
            Map<String, String> localeTitles = readTitles(definitionJson);
            if (!localeTitles.isEmpty()) {
                titles.put(id.toString(), localeTitles);
            }
        }
        if (byId.isEmpty()) {
            return false;
        }
        Map<String, List<String>> byItem = buildItemIndex(byId);
        BY_ID.clear();
        BY_ID.putAll(byId);
        BY_ITEM.clear();
        BY_ITEM.putAll(byItem);
        TITLES.clear();
        TITLES.putAll(titles);
        return true;
    }

    /**
     * 建「物品 → 成就」索引，优先级照旧工程 {@code TaczCuriosClientTooltip#getRewardMap}：
     * ① 发奖成就要发的饰品；② 进化目标（{@code reward.to}）；③ 联动进化目标；④ 必须佩戴的饰品。
     *
     * <p>同一物品被多条成就引用时保持插入顺序（grant 优先），tooltip 只显示第一条，
     * 与旧工程「一个物品一个成就」的取值口径一致。</p>
     */
    private static Map<String, List<String>> buildItemIndex(Map<String, XlAchievementDefinition> definitions) {
        Map<String, List<String>> grants = new LinkedHashMap<>();
        Map<String, List<String>> evolves = new LinkedHashMap<>();
        Map<String, List<String>> worn = new LinkedHashMap<>();
        for (XlAchievementDefinition definition : definitions.values()) {
            String id = definition.id().toString();
            XlAchievementDefinition.Reward reward = definition.reward();
            if (reward != null) {
                if (reward.isGrant()) {
                    index(grants, reward.item(), id);
                } else if (reward.isEvolve()) {
                    index(evolves, reward.to(), id);
                }
                for (XlAchievementDefinition.LinkedEvolve linked : reward.linkedEvolves()) {
                    index(evolves, linked.to(), id);
                }
            }
            XlAchievementDefinition.Conditions conditions = definition.conditions();
            if (conditions != null) {
                for (String curio : conditions.equippedCurios()) {
                    index(worn, curio, id);
                }
            }
        }
        Map<String, List<String>> out = new LinkedHashMap<>();
        merge(out, grants);
        merge(out, evolves);
        merge(out, worn);
        return out;
    }

    private static void index(Map<String, List<String>> map, @Nullable String item, String achievementId) {
        if (item == null || item.isBlank()) {
            return;
        }
        ResourceLocation id = normalize(item);
        if (id == null) {
            return;
        }
        List<String> list = map.computeIfAbsent(id.toString(), key -> new ArrayList<>());
        if (!list.contains(achievementId)) {
            list.add(achievementId);
        }
    }

    private static void merge(Map<String, List<String>> target, Map<String, List<String>> source) {
        for (Map.Entry<String, List<String>> entry : source.entrySet()) {
            List<String> list = target.computeIfAbsent(entry.getKey(), key -> new ArrayList<>());
            for (String id : entry.getValue()) {
                if (!list.contains(id)) {
                    list.add(id);
                }
            }
        }
    }

    /** 裸路径补本模组命名空间（定义表两种写法都允许）。 */
    @Nullable
    private static ResourceLocation normalize(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (!value.contains(":")) {
            value = Xlvergilbaubles.MODID + ":" + value;
        }
        return ResourceLocation.tryParse(value);
    }

    /** 读 {@code display.title}：既支持 {@code {"zh_cn":"…"}}，也支持纯字符串。 */
    private static Map<String, String> readTitles(JsonObject definitionJson) {
        Map<String, String> out = new LinkedHashMap<>();
        JsonElement displayElement = definitionJson.get("display");
        if (displayElement == null || !displayElement.isJsonObject()) {
            return out;
        }
        JsonElement titleElement = displayElement.getAsJsonObject().get("title");
        if (titleElement == null) {
            return out;
        }
        if (titleElement.isJsonPrimitive()) {
            out.put("", titleElement.getAsString());
            return out;
        }
        if (!titleElement.isJsonObject()) {
            return out;
        }
        for (Map.Entry<String, JsonElement> entry : titleElement.getAsJsonObject().entrySet()) {
            if (entry.getValue() != null && entry.getValue().isJsonPrimitive()) {
                out.put(entry.getKey(), entry.getValue().getAsString());
            }
        }
        return out;
    }

    // ============================================================== 查询

    /** 与某物品相关的成就 id 列表（按优先级）。 */
    public static List<String> achievementsForItem(@Nullable String itemId) {
        ensureLoaded();
        if (itemId == null) {
            return List.of();
        }
        List<String> ids = BY_ITEM.get(itemId);
        return ids == null ? List.of() : List.copyOf(ids);
    }

    @Nullable
    public static XlAchievementDefinition definition(@Nullable String achievementId) {
        ensureLoaded();
        return achievementId == null ? null : BY_ID.get(achievementId);
    }

    /** 全部已载入的成就 id（调试/测试用）。 */
    public static Set<String> ids() {
        ensureLoaded();
        return new LinkedHashSet<>(BY_ID.keySet());
    }

    /** 按客户端语言取标题；缺失时回落 {@code en_us}，再回落成就 id。 */
    public static String title(@Nullable String achievementId) {
        if (achievementId == null) {
            return "";
        }
        ensureLoaded();
        Map<String, String> titles = TITLES.get(achievementId);
        if (titles == null || titles.isEmpty()) {
            return achievementId;
        }
        String locale = currentLocale();
        String title = titles.get(locale);
        if (title == null) {
            title = titles.get("en_us");
        }
        if (title == null) {
            title = titles.get("");
        }
        return title == null ? achievementId : title;
    }

    /** 客户端语言码，形如 {@code zh_cn}（与 lang 文件名同口径）。 */
    public static String currentLocale() {
        String raw = LibClientTooltip.getClientLocale();
        if (raw == null || raw.isBlank()) {
            return "en_us";
        }
        return raw.toLowerCase(Locale.ROOT);
    }
}
