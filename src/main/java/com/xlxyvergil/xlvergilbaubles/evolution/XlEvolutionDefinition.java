package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;

/**
 * 一条「饰品进化」定义，由 {@link XlEvolutionRegistry#applyFromRewards} 从成就定义的
 * {@code reward} 反推出来 —— 旧工程单文件 {@code achievement_definitions.json} 的形态。
 *
 * <p><b>语义</b>：铁砧左槽放 {@code from} 变体、右槽放 {@code material}，产出一件 {@code to} 变体；
 * 该配方的<b>解锁条件</b>是 {@code achievement} 已达成。联动条目 {@code linked} 共用同一把锁
 * （旧 {@code AnvilEvolutionHandler#resolveEvolutionTarget} 就是在一个 achievement 的 reward 里
 * 同时认主边与联动边）。</p>
 *
 * <p><b>数据来源</b>：主边取 {@code reward.item}/{@code reward.to}/{@code reward.bindToPlayer}，
 * 联动取 {@code reward.linkedEvolves}，联动授予取 {@code reward.autoAchievements}。
 * {@code material}/{@code requireBound} 在旧单文件 schema 里没有对应字段，由
 * {@link XlEvolutionRegistry#DEFAULT_MATERIAL} / {@link XlEvolutionRegistry#DEFAULT_REQUIRE_BOUND}
 * 补默认值（与旧铁砧实现一致）。</p>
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
}
