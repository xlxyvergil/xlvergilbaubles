package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.resources.ResourceLocation;

/**
 * 一条「饰品进化」定义，对应 {@code data/xlvergilbaubles/achievements/evolves.json} 的一个条目。
 *
 * <p><b>语义</b>：铁砧左槽放 {@code from} 变体、右槽放 {@code material}，产出一件 {@code to} 变体；
 * 该配方的<b>解锁条件</b>是 {@code achievement} 已达成。联动条目 {@code linked} 共用同一把锁
 * （旧 {@code AnvilEvolutionHandler#resolveEvolutionTarget} 就是在一个 achievement 的 reward 里
 * 同时认主边与联动边）。</p>
 *
 * <p><b>为什么单独成文件</b>：{@code definitions.json} 的 {@code reward} 里已经写了 {@code item→to}，
 * 但铁砧只需要「源变体 + 材料 → 目标变体 + 解锁成就」这一条配方，不需要触发器、条件、展示信息。
 * 单独抽一张配方表，执行器读起来只有一条直线，也不会因为条件字段写错而误伤进化。</p>
 *
 * <p>该文件由 {@code _split-analysis/s6-tools/gen_s6_data.py} 从 definitions.json 派生生成，
 * 两者必须同源；改进化链请改生成脚本后重跑，不要手改本文件。</p>
 *
 * @param achievement      解锁这条铁砧配方的成就 id（未达成则铁砧不出货、不扣材料）
 * @param from             **源**变体 id（铁砧左槽必须带着这个变体才认）
 * @param to               **目标**变体 id
 * @param bindToPlayer     产出是否绑定给合成者（旧 {@code reward.shouldBind()} 同义）
 * @param material         材料物品 id；只写 path（如 {@code collapse_crystal}）时跨命名空间按 path 匹配，
 *                         省略则默认 {@code collapse_crystal}
 * @param requireBound     是否要求左槽已绑定给合成者（旧铁砧实现硬要求，故默认 {@code true}）
 * @param linked           联动配方：同一把锁下，另一条链的饰品也能用同一份材料进化
 * @param autoAchievements 达成该成就时联动授予的成就（旧 {@code AchievementEventListener} 在达成时无条件授予）
 */
public record XlEvolutionDefinition(
        ResourceLocation achievement,
        String from,
        String to,
        boolean bindToPlayer,
        @Nullable String material,
        boolean requireBound,
        List<LinkedEdges> linked,
        List<ResourceLocation> autoAchievements) {

    /**
     * 联动进化边（主链解锁时，另一条链的同档饰品也能进化）。
     *
     * @param item 联动链源变体
     * @param to   联动链目标变体
     */
    public record LinkedEdges(String item, String to) {
    }

    /**
     * 解析一条进化配方；{@code achievement}/{@code from}/{@code to} 任一缺失返回 null。
     *
     * @param defaultNamespace 成就 id 未写命名空间时补的前缀（evolves.json 里的 achievement 一般已写全）
     */
    @Nullable
    public static XlEvolutionDefinition parse(String defaultNamespace, JsonObject json) {
        String achievement = XlAchievementDefinition.optString(json, "achievement");
        String from = XlAchievementDefinition.optString(json, "from");
        String to = XlAchievementDefinition.optString(json, "to");
        if (achievement == null || from == null || to == null) {
            return null;
        }
        ResourceLocation achievementId = ResourceLocation.tryParse(achievement);
        if (achievementId == null) {
            achievementId = ResourceLocation.tryParse(defaultNamespace + ":" + achievement);
        }
        if (achievementId == null) {
            return null;
        }
        List<LinkedEdges> linked = new ArrayList<>();
        JsonArray linkedArray = XlAchievementDefinition.asArray(json.get("linked"));
        if (linkedArray != null) {
            for (JsonElement element : linkedArray) {
                JsonObject linkJson = XlAchievementDefinition.asObject(element);
                if (linkJson == null) {
                    continue;
                }
                String item = XlAchievementDefinition.optString(linkJson, "item");
                String target = XlAchievementDefinition.optString(linkJson, "to");
                if (item == null || target == null) {
                    continue;
                }
                linked.add(new LinkedEdges(item, target));
            }
        }
        return new XlEvolutionDefinition(
                achievementId,
                from,
                to,
                XlAchievementDefinition.optBoolean(json, "bindToPlayer", false),
                XlAchievementDefinition.optString(json, "material"),
                XlAchievementDefinition.optBoolean(json, "requireBound", true),
                linked,
                XlAchievementDefinition.parseIdList(json.get("autoAchievements")));
    }
}
