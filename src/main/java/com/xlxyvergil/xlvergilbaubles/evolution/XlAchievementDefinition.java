package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.resources.ResourceLocation;

/**
 * 一条成就定义，对应 {@code config/xlvergilbaubles/achievement_definitions.json}（旧版单文件形态）
 * 里的一个条目；文件由 {@code XlAchievementDataStore} 释放/读取，进化链就写在它自己的
 * {@code reward} 里。
 *
 * <p>字段与旧工程 {@code AchievementDefinitions.AchievementDef} 一一对应，只有两处刻意不同：</p>
 * <ul>
 *   <li><b>不解析 {@code display}</b>：成就的标题/描述/图标/边框全部由
 *       {@code data/xlvergilbaubles/advancements/*.json} 负责，运行期不需要再读一遍，
 *       少一份会漂移的重复数据（旧工程读它是为了自绘进度条，本工程不搬那套 UI）。</li>
 *   <li><b>id 用 {@link ResourceLocation}</b>：旧工程全程 String，新工程里的物品/变体/成就
 *       都是带命名空间的 id，用 ResourceLocation 避免到处手拼字符串。</li>
 * </ul>
 *
 * <p><b>为什么 trigger 是字符串而不是枚举</b>：数据文件里就是字符串，且允许出现本工程未实现的
 * trigger（只 warn 一次，不阻断加载）——与 tcclib 变体数据「单条坏数据不炸整包」的口径一致。</p>
 *
 * @param id            成就 id（同时就是 advancement id）
 * @param trigger       触发类型，取值见本类 {@code TRIGGER_*} 常量
 * @param playerKilled  {@code living_death} 专用：true 表示「玩家自身死亡」，false 表示「玩家击杀」
 * @param conditions    附加条件，可为 null（无附加条件）
 * @param prerequisites 前置成就，全部达成后才允许授予
 * @param reward        奖励，可为 null（纯展示成就，如终章 {@code zhen_wo}）
 * @param enabled       数据开关，false 时整条跳过
 */
public record XlAchievementDefinition(
        ResourceLocation id,
        String trigger,
        boolean playerKilled,
        @Nullable Conditions conditions,
        List<ResourceLocation> prerequisites,
        @Nullable Reward reward,
        boolean enabled) {

    // ------------------------------------------------------------------ trigger 常量

    /** 枪械击杀（子弹直接实体致死）。 */
    public static final String TRIGGER_GUN_KILL = "gun_kill";
    /** 枪械爆头击杀。 */
    public static final String TRIGGER_GUN_HEADSHOT_KILL = "gun_headshot_kill";
    /** 通用击杀 / 自身死亡。 */
    public static final String TRIGGER_LIVING_DEATH = "living_death";
    /** 天火流血结算。 */
    public static final String TRIGGER_BLEEDING_SETTLEMENT = "bleeding_settlement";
    /** 原版统计数据轮询。 */
    public static final String TRIGGER_STAT_POLLING = "stat_polling";
    /** 到达群系。 */
    public static final String TRIGGER_BIOME_VISIT = "biome_visit";
    /** 钓到鱼。 */
    public static final String TRIGGER_FISH_CAUGHT = "fish_caught";
    /** 吃鱼。 */
    public static final String TRIGGER_FISH_FOOD_EATEN = "fish_food_eaten";
    /** 治愈僵尸村民。 */
    public static final String TRIGGER_ZOMBIE_VILLAGER_CURED = "zombie_villager_cured";
    /** 合成物品。 */
    public static final String TRIGGER_ITEMS_CRAFTED = "items_crafted";
    /** 游戏时长。 */
    public static final String TRIGGER_PLAY_TIME = "play_time";
    /** 袭击胜利。 */
    public static final String TRIGGER_RAID_VICTORY = "raid_victory";
    /** 无触发源：只允许被 {@code autoAchievements} 联动授予。 */
    public static final String TRIGGER_AUTO = "auto";

    // ------------------------------------------------------------------ 便捷判定

    /**
     * 达成阈值（要累计多少步才发成就）。
     *
     * <p>优先级照旧工程 {@code AchievementDefinitions#targetCount()}：</p>
     * <ol>
     *   <li>有 {@code kills} 列表 → 各目标的 {@code criteria_count} <b>求和</b>
     *      （「击杀 A 30 只」这类阈值只写在 kills 里，<b>不看</b>外层 criteria_count）；</li>
     *   <li>有 {@code stat}，或 trigger 属于按次数累计的统计/行为类 → 外层 {@code criteria_count}；</li>
     *   <li>其余（一次性事件，如枪杀/死亡/群系到访）→ 1。</li>
     * </ol>
     *
     * <p><b>这里是「开一枪完成三个成就」的第二个根因</b>：旧实现漏掉 kills 求和分支时，
     * 科斯魔/华（kills 各 200）、梅比乌斯（kills 40）的阈值全变成 1，配合
     * {@link XlAchievementMachine#awardSteps} 缺阈值判定，一次击杀就连发三条。</p>
     */
    public int targetCount() {
        if (conditions == null) {
            return 1;
        }
        List<KillCondition> kills = conditions.kills();
        if (kills != null && !kills.isEmpty()) {
            int sum = 0;
            for (KillCondition killCondition : kills) {
                if (killCondition != null) {
                    sum += Math.max(0, killCondition.criteriaCount());
                }
            }
            return Math.max(1, sum);
        }
        if (conditions.stat() != null && !conditions.stat().isBlank()) {
            return Math.max(1, conditions.criteriaCount());
        }
        if (TRIGGER_RAID_VICTORY.equals(trigger)
                || TRIGGER_FISH_CAUGHT.equals(trigger)
                || TRIGGER_FISH_FOOD_EATEN.equals(trigger)
                || TRIGGER_ZOMBIE_VILLAGER_CURED.equals(trigger)
                || TRIGGER_ITEMS_CRAFTED.equals(trigger)
                || TRIGGER_PLAY_TIME.equals(trigger)) {
            return Math.max(1, conditions.criteriaCount());
        }
        return 1;
    }

    /**
     * 是否走「多类型击杀分别计数」分支。
     *
     * <p><b>判定条件照旧工程的分派点，不是 {@code isMultiTypeKill()}：</b>
     * 旧 {@code GunKillEventHandler.java:91} 与 {@code GunHeadshotEventHandler.java:84}
     * 都用 {@code kills != null && kills.size() > 1} 分派；旧
     * {@code AchievementDefinitions#isMultiTypeKill()}（要求 {@code mode == "and"}）
     * 全工程<b>没有任何调用点</b>，是死代码。</p>
     *
     * <p>两者差别是实质性的：现存的 3 条多目标定义
     * （{@code eden_star_to_tuntian_zhijian} / {@code wangshi_de_sheying_grant} /
     * {@code wangshi_de_sheying_to_si_zhi_yi}）都不写 {@code mode}，旧逻辑按 OR
     * 「任一子目标达标即完成」，若按 {@code isMultiTypeKill()} 会被打回
     * {@link #targetCount()} 求和分支，把「杀掉其中任意一种 25 只」变成
     * 「五种合共 125 只」，难度翻五倍。</p>
     */
    public boolean hasMultipleKillTargets() {
        if (conditions == null) {
            return false;
        }
        List<KillCondition> kills = conditions.kills();
        return kills != null && kills.size() > 1;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** 是否为「发放饰品」奖励。 */
    public boolean isGrant() {
        return reward != null && reward.isGrant();
    }

    /** 是否为「饰品进化」奖励。 */
    public boolean isEvolve() {
        return reward != null && reward.isEvolve();
    }

    /** 发放/进化时是否要把饰品绑定给玩家。 */
    public boolean shouldBind() {
        return reward != null && reward.bindToPlayer();
    }

    // ------------------------------------------------------------------ 解析

    /**
     * 解析一条定义。缺必填字段（trigger）时返回 null，由调用方 warn 并跳过该条。
     *
     * <p>任何字段类型不对都按「缺失」处理，绝不抛异常——数据包是玩家可改的，
     * 单条写错不该让整次数据包重载失败。</p>
     */
    @Nullable
    public static XlAchievementDefinition parse(ResourceLocation id, JsonObject json) {
        String trigger = optString(json, "trigger");
        if (trigger == null || trigger.isBlank()) {
            return null;
        }
        boolean playerKilled = optBoolean(json, "playerKilled", false);
        boolean enabled = optBoolean(json, "enabled", true);
        Conditions conditions = Conditions.parse(asObject(json.get("conditions")));
        Reward reward = Reward.parse(asObject(json.get("reward")));
        List<ResourceLocation> prerequisites = parseIdList(json.get("prerequisites"));
        return new XlAchievementDefinition(id, trigger, playerKilled, conditions, prerequisites, reward, enabled);
    }

    // ------------------------------------------------------------------ 条件

    /**
     * 附加条件。
     *
     * @param kills           击杀目标列表（可多类型，配合 {@code mode} 决定「全部」还是「任一」）
     * @param equippedCurios  必须佩戴的饰品（变体 id）
     * @param requiredEffects 必须持有的效果
     * @param holdingGunTypes 必须手持的枪械类型（TACZ gun type，如 sniper/pistol）
     * @param minDistance     与击杀目标的最小距离
     * @param killer          击杀者的实体 id（{@code living_death} 用）
     * @param mode            {@code and}/{@code or}，决定多类型击杀的收束方式
     * @param stat            {@code stat_polling}/{@code play_time} 读取的统计键
     * @param criteriaCount   达成阈值（同时是击杀类成就的次数）
     * @param biome           目标群系 id
     * @param dimension       目标维度 id
     * @param extraStats      额外统计门槛
     * @param healthMin       玩家血量下限（旧数据未使用，保留解析以保证 schema 完整）
     * @param healthMax       玩家血量上限
     * @param minHeight       玩家最低 Y
     */
    public record Conditions(
            List<KillCondition> kills,
            List<String> equippedCurios,
            List<String> requiredEffects,
            List<String> holdingGunTypes,
            @Nullable Double minDistance,
            @Nullable String killer,
            String mode,
            @Nullable String stat,
            int criteriaCount,
            @Nullable String biome,
            @Nullable String dimension,
            List<ExtraStat> extraStats,
            @Nullable Double healthMin,
            @Nullable Double healthMax,
            @Nullable Double minHeight) {

        @Nullable
        public static Conditions parse(@Nullable JsonObject json) {
            if (json == null) {
                return null;
            }
            List<KillCondition> kills = new ArrayList<>();
            JsonArray killsJson = asArray(json.get("kills"));
            if (killsJson != null) {
                for (JsonElement element : killsJson) {
                    JsonObject killJson = asObject(element);
                    if (killJson == null) {
                        continue;
                    }
                    String entity = optString(killJson, "entity");
                    if (entity == null) {
                        continue;
                    }
                    kills.add(new KillCondition(entity,
                            optInt(killJson, "criteria_count", 1)));
                }
            }
            List<ExtraStat> extraStats = new ArrayList<>();
            JsonArray extraJson = asArray(json.get("extraStats"));
            if (extraJson != null) {
                for (JsonElement element : extraJson) {
                    JsonObject statJson = asObject(element);
                    if (statJson == null) {
                        continue;
                    }
                    String statId = optString(statJson, "stat");
                    if (statId == null) {
                        continue;
                    }
                    extraStats.add(new ExtraStat(statId, optInt(statJson, "criteria_count", 1)));
                }
            }
            return new Conditions(
                    kills,
                    parseStringList(json.get("equippedCurios")),
                    parseStringList(json.get("requiredEffects")),
                    parseStringList(json.get("holdingGunTypes")),
                    optDouble(json, "minDistance"),
                    optString(json, "killer"),
                    // 缺省必须是「非 and」：旧工程 mode 没有默认值，未写 mode 时
                    // `"and".equals(null)` 恒为 false，kills 多条也只按 targetCount() 求和累计。
                    // 这里若默认 "and"，kosma/hua 这类 kills 多条的定义就会被错误地拆成
                    // 「每种各 200」，与旧行为不一致。
                    optString(json, "mode") == null ? "or" : optString(json, "mode"),
                    optString(json, "stat"),
                    optInt(json, "criteria_count", 1),
                    optString(json, "biome"),
                    optString(json, "dimension"),
                    extraStats,
                    optDouble(json, "healthMin"),
                    optDouble(json, "healthMax"),
                    optDouble(json, "minHeight"));
        }
    }

    /**
     * 单个击杀目标。
     *
     * @param entity        实体 id；{@code *} 任意、{@code #tag} 实体标签、{@code #MobType} 原版生物分类
     * @param criteriaCount 该目标需要击杀的次数
     */
    public record KillCondition(String entity, int criteriaCount) {
    }

    /**
     * 额外统计门槛。
     *
     * @param stat          统计键（原版 {@code minecraft:xxx} 走 Vanilla 统计表）
     * @param criteriaCount 门槛值
     */
    public record ExtraStat(String stat, int criteriaCount) {
    }

    // ------------------------------------------------------------------ 奖励

    /**
     * 奖励。
     *
     * @param type             {@code grant}（发放饰品）/ {@code evolve}（饰品进化）
     * @param item             grant 时是要发的饰品；evolve 时是进化<b>源</b>的变体 id（人读标识，
     *                         实际产物由 {@code VariantStacks.of(宿主, 变体id)} 造栈）
     * @param to               evolve 的目标变体 id
     * @param overflowMode     背包满时的处理方式（{@code INVENTORY_THEN_DROP}）
     * @param bindToPlayer     是否把结果绑定给玩家
     * @param linkedEvolves    evolve 的联动：主链达成时，另一条链的同档饰品也一起进化
     * @param autoAchievements 联动进化后自动授予的成就 id
     */
    public record Reward(
            String type,
            @Nullable String item,
            @Nullable String to,
            @Nullable String overflowMode,
            boolean bindToPlayer,
            List<LinkedEvolve> linkedEvolves,
            List<ResourceLocation> autoAchievements) {

        public static final String TYPE_GRANT = "grant";
        public static final String TYPE_EVOLVE = "evolve";

        @Nullable
        public static Reward parse(@Nullable JsonObject json) {
            if (json == null) {
                return null;
            }
            String type = optString(json, "type");
            if (type == null) {
                return null;
            }
            List<LinkedEvolve> linked = new ArrayList<>();
            JsonArray linkedJson = asArray(json.get("linkedEvolves"));
            if (linkedJson != null) {
                for (JsonElement element : linkedJson) {
                    JsonObject linkJson = asObject(element);
                    if (linkJson == null) {
                        continue;
                    }
                    String linkItem = optString(linkJson, "item");
                    String linkTo = optString(linkJson, "to");
                    if (linkItem == null || linkTo == null) {
                        continue;
                    }
                    linked.add(new LinkedEvolve(linkItem, linkTo));
                }
            }
            return new Reward(
                    type,
                    optString(json, "item"),
                    optString(json, "to"),
                    optString(json, "overflowMode"),
                    optBoolean(json, "bindToPlayer", false),
                    linked,
                    parseIdList(json.get("autoAchievements")));
        }

        public boolean isGrant() {
            return TYPE_GRANT.equals(type);
        }

        public boolean isEvolve() {
            return TYPE_EVOLVE.equals(type);
        }

        /** 背包放不下时是否直接掉落（旧工程两种模式只有这一种，保留字段以便未来扩展）。 */
        public String overflowModeOrDefault() {
            return overflowMode == null ? "INVENTORY_THEN_DROP" : overflowMode;
        }
    }

    /**
     * 联动进化条目。
     *
     * @param item 联动链的<b>源</b>变体
     * @param to   联动链的<b>目标</b>变体
     */
    public record LinkedEvolve(String item, String to) {
    }

    // ------------------------------------------------------------------ JSON 小工具

    /** JsonElement → JsonObject；类型不对返回 null。 */
    @Nullable
    static JsonObject asObject(@Nullable JsonElement element) {
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    /** JsonElement → JsonArray；类型不对返回 null。 */
    @Nullable
    static JsonArray asArray(@Nullable JsonElement element) {
        return element != null && element.isJsonArray() ? element.getAsJsonArray() : null;
    }

    @Nullable
    static String optString(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        return element.getAsString();
    }

    static boolean optBoolean(JsonObject json, String key, boolean fallback) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return element.getAsBoolean();
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    static int optInt(JsonObject json, String key, int fallback) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return element.getAsInt();
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    @Nullable
    static Double optDouble(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        try {
            return element.getAsDouble();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** 字符串数组 → List&lt;String&gt;（缺失返回空列表）。 */
    static List<String> parseStringList(@Nullable JsonElement element) {
        List<String> out = new ArrayList<>();
        JsonArray array = asArray(element);
        if (array == null) {
            return out;
        }
        for (JsonElement child : array) {
            if (child != null && child.isJsonPrimitive()) {
                out.add(child.getAsString());
            }
        }
        return out;
    }

    /** id 数组 → List&lt;ResourceLocation&gt;（非法 id 跳过）。 */
    static List<ResourceLocation> parseIdList(@Nullable JsonElement element) {
        List<ResourceLocation> out = new ArrayList<>();
        JsonArray array = asArray(element);
        if (array == null) {
            return out;
        }
        for (JsonElement child : array) {
            if (child == null || !child.isJsonPrimitive()) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(child.getAsString());
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }
}
