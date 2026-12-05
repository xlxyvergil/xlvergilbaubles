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

import net.minecraft.network.chat.Component;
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
    /**
     * 成就 id → (locale → 标题)，来自定义表的 {@code display.title}。
     *
     * <p>这是标题的<b>唯一真值</b>（旧工程 tooltip 口径）：成就界面的
     * {@code advancement.<namespace>.<path>.title} 是另一套文案，两者用途不同、互不替代，
     * 本类不读 lang。</p>
     */
    private static final Map<String, Map<String, String>> TITLES = new LinkedHashMap<>();
    /**
     * 成就 id → (locale → 描述)，来自定义表的 {@code display.description}。
     *
     * <p>这是 tooltip 进化描述（按住 Shift 显示的长句）的<b>唯一真值</b>，例如
     * 「佩戴希奥拉，隐身后使用狙击枪击杀末影龙」。成就界面用的
     * {@code advancement.<namespace>.<path>.description} 是短句（如「神之键:诛愆尤」），
     * 两者用途不同、互不替代，本类不读 lang。</p>
     */
    private static final Map<String, Map<String, String>> DESCRIPTIONS = new LinkedHashMap<>();
    /**
     * 进化源物品 id → 进化成就 id。
     *
     * <p>与 {@link #BY_ITEM} 是两套口径，不能合并：{@code BY_ITEM} 记的是「物品的进度从哪条成就取」，
     * 这里记的是「物品还能进化成什么」。旧工程同样是两个索引
     * （{@code TaczCuriosClientTooltip#getRewardMap} 与
     * {@code AchievementProgressRenderer#getEvolveSourceIndex}）。</p>
     */
    private static final Map<String, String> EVOLVE_SOURCES = new LinkedHashMap<>();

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
        DESCRIPTIONS.clear();
        EVOLVE_SOURCES.clear();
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
        Map<String, Map<String, String>> descriptions = new LinkedHashMap<>();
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
            Map<String, String> localeTitles = readLocalized(definitionJson, "title");
            if (!localeTitles.isEmpty()) {
                titles.put(id.toString(), localeTitles);
            }
            Map<String, String> localeDescriptions = readLocalized(definitionJson, "description");
            if (!localeDescriptions.isEmpty()) {
                descriptions.put(id.toString(), localeDescriptions);
            }
        }
        if (byId.isEmpty()) {
            return false;
        }
        Map<String, List<String>> byItem = buildItemIndex(byId);
        Map<String, String> evolveSources = buildEvolveSourceIndex(byId);
        BY_ID.clear();
        BY_ID.putAll(byId);
        BY_ITEM.clear();
        BY_ITEM.putAll(byItem);
        TITLES.clear();
        TITLES.putAll(titles);
        DESCRIPTIONS.clear();
        DESCRIPTIONS.putAll(descriptions);
        EVOLVE_SOURCES.clear();
        EVOLVE_SOURCES.putAll(evolveSources);
        return true;
    }

    /**
     * 建「物品 → 成就」索引，优先级照旧工程 {@code TaczCuriosClientTooltip#getRewardMap}：
     * ① 发奖成就要发的饰品；② 进化目标（{@code reward.to}）；③ 联动进化目标；④ 必须佩戴的饰品；
     * ⑤ 只有 id 能说明归属的自动成就（神之键 T3 那一批）。
     *
     * <p><b>为什么需要 ⑤</b>：T3 变体在定义表里没有 {@code reward}，只有两种引用方式 ——
     * 成就 id 本身就是变体名（{@code xlvergilbaubles:judgement_key}）、
     * 或 id 是 {@code <变体>_grant} / {@code <来源>_to_<变体>}。这类成就的 {@code trigger} 是
     * {@code auto}，靠 {@code reward.autoAchievements} 或进化联动发出来，四条旧规则一条都命中不了，
     * 于是 T3 的 tooltip 连「达成「…」：…」那行都没有（T1/T2 有 {@code reward.item}/{@code reward.to} 所以正常）。</p>
     *
     * <p>同一物品被多条成就引用时保持插入顺序（grant 优先），tooltip 只显示第一条，
     * 与旧工程「一个物品一个成就」的取值口径一致；⑤ 排在最后，只补空位，绝不覆盖 ①~④ 的选择。</p>
     */
    private static Map<String, List<String>> buildItemIndex(Map<String, XlAchievementDefinition> definitions) {
        Map<String, List<String>> grants = new LinkedHashMap<>();
        Map<String, List<String>> evolves = new LinkedHashMap<>();
        Map<String, List<String>> worn = new LinkedHashMap<>();
        Map<String, List<String>> autos = new LinkedHashMap<>();
        for (XlAchievementDefinition definition : definitions.values()) {
            if (!definition.isEnabled()) {
                // 旧工程 TaczCuriosClientTooltip#getRewardMap 在索引层就跳过停用的定义；
                // 与 buildEvolveSourceIndex 保持同一口径，否则停用成就仍会出现在 tooltip 里。
                continue;
            }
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
            index(autos, variantPathOf(definition.id().getPath()), id);
        }
        Map<String, List<String>> out = new LinkedHashMap<>();
        merge(out, grants);
        merge(out, evolves);
        merge(out, worn);
        merge(out, autos);
        return out;
    }

    /**
     * 从成就 id 的路径反推它「说明的是哪个变体」，供 {@code buildItemIndex} 的第 ⑤ 桶使用。
     *
     * <p>三种命名约定（定义表里实际存在的写法，逐条核对过 73 条定义）：</p>
     * <ul>
     *   <li>{@code judgement_key}、{@code heaven_fire_apocalypse_endless} —— id 就是变体名。</li>
     *   <li>{@code shesha_grant}、{@code meta_morph_grant} —— 去掉 {@code _grant} 后缀。</li>
     *   <li>{@code tingzhi_zhijian_to_yinguo_zhuanlun} —— 取最后一个 {@code _to_} 之后。</li>
     * </ul>
     *
     * @param path 定义 id 的路径部分（不含命名空间）
     * @return 推导出的变体路径；推不出来时返回原路径（索引不到就是空桶，不会误配）
     */
    private static String variantPathOf(String path) {
        String value = path;
        if (value.endsWith("_grant")) {
            value = value.substring(0, value.length() - "_grant".length());
        }
        int cut = value.lastIndexOf("_to_");
        if (cut > 0) {
            value = value.substring(cut + "_to_".length());
        }
        return value;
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

    /**
     * 建「进化源物品 → 进化成就」索引，照旧工程
     * {@code AchievementProgressRenderer#appendNextEvolutionCondition} 里那份
     * {@code getEvolveSourceIndex()}：只收 {@code reward.type = evolve} 的 {@code reward.item}
     * （进化<b>源</b>物品，不是 {@code to}）与联动的 {@code linkedEvolves[].item}，
     * 同一物品保留先出现的那条（旧代码用 {@code putIfAbsent}），
     * 且 {@code enabled = false} 的定义不进索引（旧代码同样先判 {@code isEnabled()}）。
     *
     * <p>这份索引与 {@link #buildItemIndex} 的 {@code evolves} 桶刻意不同：后者按 {@code to}
     * 命中「进化出来的物品要显示哪条成就」，这里按 {@code item} 命中「该物品还能进化成什么」。</p>
     */
    private static Map<String, String> buildEvolveSourceIndex(Map<String, XlAchievementDefinition> definitions) {
        Map<String, String> out = new LinkedHashMap<>();
        for (XlAchievementDefinition definition : definitions.values()) {
            if (!definition.isEnabled()) {
                continue;
            }
            XlAchievementDefinition.Reward reward = definition.reward();
            if (reward == null || !reward.isEvolve()) {
                continue;
            }
            String achievementId = definition.id().toString();
            indexEvolveSource(out, reward.item(), achievementId);
            for (XlAchievementDefinition.LinkedEvolve linked : reward.linkedEvolves()) {
                indexEvolveSource(out, linked.item(), achievementId);
            }
        }
        return out;
    }

    private static void indexEvolveSource(Map<String, String> map, @Nullable String item, String achievementId) {
        if (item == null || item.isBlank()) {
            return;
        }
        ResourceLocation id = normalize(item);
        if (id == null) {
            return;
        }
        map.putIfAbsent(id.toString(), achievementId);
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

    /**
     * 读 {@code display.<field>}：既支持 {@code {"zh_cn":"…"}}，也支持纯字符串。
     *
     * <p>{@code XlAchievementDefinition} 只解析逻辑字段，{@code display} 留给 tooltip，
     * 所以标题与（进化提示用的）描述都从这里取。</p>
     */
    private static Map<String, String> readLocalized(JsonObject definitionJson, String field) {
        Map<String, String> out = new LinkedHashMap<>();
        JsonElement displayElement = definitionJson.get("display");
        if (displayElement == null || !displayElement.isJsonObject()) {
            return out;
        }
        JsonElement valueElement = displayElement.getAsJsonObject().get(field);
        if (valueElement == null) {
            return out;
        }
        if (valueElement.isJsonPrimitive()) {
            out.put("", valueElement.getAsString());
            return out;
        }
        if (!valueElement.isJsonObject()) {
            return out;
        }
        for (Map.Entry<String, JsonElement> entry : valueElement.getAsJsonObject().entrySet()) {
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

    /**
     * 成就标题：取自定义表的 {@code display.title}。
     *
     * <p>目前 tooltip 不打印成就标题（进度块只有「达成条件：」段标题，见
     * {@code XlvbAchievementTooltip#headerLine}），本方法保留为唯一的标题取数入口，
     * 将来要加标题行时直接调它即可。</p>
     *
     * @return 标题组件；定义表里没有该成就的标题时 {@code null}
     */
    @Nullable
    public static Component title(@Nullable String achievementId) {
        return definitionText(achievementId, TITLES);
    }

    /**
     * 该物品作为进化源时对应的进化成就 id；不是任何进化的源则 {@code null}。
     *
     * <p>tooltip 用它决定要不要追加「下一次进化」提示（旧工程
     * {@code AchievementProgressRenderer#appendNextEvolutionCondition} 的同款判断）。</p>
     */
    @Nullable
    public static String evolveSourceForItem(@Nullable String itemId) {
        ensureLoaded();
        return itemId == null ? null : EVOLVE_SOURCES.get(itemId);
    }

    /**
     * 成就描述（进化提示用）：取自定义表的 {@code display.description}，
     * 即旧工程 tooltip 按住 Shift 时显示的那行长句（例如
     * 「佩戴希奥拉，隐身后使用狙击枪击杀末影龙」）。
     *
     * <p>与成就界面的 lang 短句 {@code advancement.<id>.description} 是两套文案，
     * 不能互相替代：成就界面用短句，tooltip 用定义表里的长句。</p>
     *
     * @return 描述组件；定义表里没有该成就的描述时 {@code null}
     */
    @Nullable
    public static Component description(@Nullable String achievementId) {
        return definitionText(achievementId, DESCRIPTIONS);
    }

    /**
     * 按客户端语言从定义表 {@code display.<field>} 取文案。
     *
     * <p>回落顺序：当前语言 → {@code en_us} → 纯字符串写法（无语言键）的通用值。
     * 全部缺失时返回 {@code null}，由调用方决定是否显示。</p>
     */
    @Nullable
    private static Component definitionText(@Nullable String achievementId,
            Map<String, Map<String, String>> byId) {
        if (achievementId == null || achievementId.isBlank()) {
            return null;
        }
        ensureLoaded();
        Map<String, String> byLocale = byId.get(achievementId);
        if (byLocale == null || byLocale.isEmpty()) {
            return null;
        }
        String text = byLocale.get(currentLocale());
        if (text == null) {
            text = byLocale.get("en_us");
        }
        if (text == null) {
            text = byLocale.get("");
        }
        return text == null || text.isBlank() ? null : Component.literal(text);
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
