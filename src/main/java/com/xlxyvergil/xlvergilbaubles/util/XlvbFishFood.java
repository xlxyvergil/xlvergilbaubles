package com.xlxyvergil.xlvergilbaubles.util;

import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 「这口吃的算不算鱼」的唯一定义处（成就 {@code fish_food_eaten} 的计数前置判定）。
 *
 * <p>判定顺序与旧工程 {@code tcc/event/FishFoodStatHandler.java} 一致：<b>先标签、后物品</b>，
 * 两者是「或」的关系。标签来自 {@code fish_food_tags.tags}，物品来自 {@code fish_food_items.items}，
 * 默认值逐条照搬旧工程（标签 7 条、物品 64 条）。</p>
 *
 * <p><b>为什么不是一句 {@code stack.is(ItemTags.FISHES)}</b>：原版 {@code minecraft:fishes} 标签只覆盖
 * 生鳕鱼 / 生鲑鱼 / 热带鱼 / 河豚四条，各类模组鱼料理（Miner's Delight 的鱿鱼料理、Crabber's Delight 的
 * 贝类与甲壳、Farmer's Delight 的鱼汤、Youkai's Feasts 的寿司）都不在里面，只用原版标签会让「吃了鱼
 * 却不计数」。反过来也不能用「食物里带鱼」这类模糊判定，会把鱼形装饰品算进去。</p>
 *
 * <p>配置每次判定现读：吃这件事的频率以「分钟」计，标签与物品各一二十条的解析成本可以忽略，
 * 换来的是改配置后立刻生效、不需要重启。</p>
 */
public final class XlvbFishFood {

    private XlvbFishFood() {
    }

    /**
     * 该物品是否算「食用鱼类」。
     *
     * @param stack 刚被吃掉的物品栈（已扣除数量前的引用，只读，不修改）
     * @return 命中任一标签或物品列表中的条目时 {@code true}
     */
    public static boolean isFishFood(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        for (String raw : XlvbConfig.fishFoodTagIds()) {
            ResourceLocation id = parse(raw);
            if (id != null && stack.is(TagKey.create(Registries.ITEM, id))) {
                return true;
            }
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId == null) {
            return false;
        }
        for (String raw : XlvbConfig.fishFoodItemIds()) {
            if (itemId.equals(parse(raw))) {
                return true;
            }
        }
        return false;
    }

    /** 解析配置条目；空串与非法 id 返回 {@code null}，由调用方跳过。 */
    private static ResourceLocation parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return ResourceLocation.tryParse(raw.trim());
    }

    /**
     * 物品 → 注册名的便捷入口，避免每个调用点都自己判空。
     *
     * @param stack 目标物品栈
     * @return 注册名；栈为空或物品未注册时返回 {@code null}
     */
    public static ResourceLocation idOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        Item item = stack.getItem();
        return BuiltInRegistries.ITEM.getKey(item);
    }
}
