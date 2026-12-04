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
 * <p><b>为什么单独成文件</b>：{@code definitions.json} 的 {@code reward} 里已经写了 {@code item→to}，
 * 但进化执行器只需要「达成成就 X 时，把源变体换成目标变体」这一条边，不需要触发器、条件、展示信息。
 * 单独抽一张边表，执行器读起来只有一条直线，也不会因为条件字段写错而误伤进化。</p>
 *
 * <p>该文件由 {@code _split-analysis/s6-tools/gen_s6_data.py} 从 definitions.json 派生生成，
 * 两者必须同源；改进化链请改生成脚本后重跑，不要手改本文件。</p>
 *
 * @param achievement      触发进化的成就 id
 * @param from             **源**变体 id（源 stack 必须带着这个变体才认）
 * @param to               **目标**变体 id
 * @param bindToPlayer     进化结果是否绑定给玩家
 * @param linked           联动进化：主链达成时，另一条链的饰品一起进化
 * @param autoAchievements 联动后自动授予的成就（通常是对应联动链下一步的成就）
 */
public record XlEvolutionDefinition(
        ResourceLocation achievement,
        String from,
        String to,
        boolean bindToPlayer,
        List<LinkedEdges> linked,
        List<ResourceLocation> autoAchievements) {

    /**
     * 联动进化边（主链达成 → 另一条链的同档饰品也进化）。
     *
     * @param item 联动链源变体
     * @param to   联动链目标变体
     */
    public record LinkedEdges(String item, String to) {
    }

    /**
     * 解析一条进化边；{@code achievement}/{@code from}/{@code to} 任一缺失返回 null。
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
                linked,
                XlAchievementDefinition.parseIdList(json.get("autoAchievements")));
    }
}
