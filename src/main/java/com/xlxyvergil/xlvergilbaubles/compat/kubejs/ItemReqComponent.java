package com.xlxyvergil.xlvergilbaubles.compat.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import dev.latvian.mods.kubejs.item.InputItem;
import dev.latvian.mods.kubejs.item.OutputItem;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 祭坛材料（{@link ItemReq}）的 KubeJS 配方组件。
 *
 * <p>为什么不能直接用 KubeJS 内置的 {@code ItemComponents.INPUT}：{@code ItemReq} 比原版
 * {@code Ingredient} 多一层 {@code nbt_min}（数值下限，如「event_count ≥ 50」），
 * 这是祭坛「计数达标才算」的语义，原版组件表达不了。</p>
 *
 * <p>脚本里四种写法都支持：</p>
 * <pre>
 *   'minecraft:diamond'                                            // 纯物品 id
 *   Item.of('xlvergilbaubles:event_charm', '{xlvlib_variant:"..."}')   // 物品 + 完整 NBT
 *   { item: 'xlvergilbaubles:event_charm', nbt_min: { event_count: 50 } }  // 带数值下限
 *   '#minecraft:swords'                                            // 标签（任意剑）
 *   { tag: 'forge:armors/helmets', nbt_min: { event_count: 64 } }  // 标签 + 下限
 * </pre>
 *
 * <p>item 与 tag 二选一，同时写直接报错；标签写法与数据包共用
 * {@link ItemReq#ofTag} 校验入口，两条路径不会走偏。</p>
 */
public final class ItemReqComponent implements RecipeComponent<ItemReq> {

    public static final ItemReqComponent INSTANCE = new ItemReqComponent();

    private ItemReqComponent() {
    }

    @Override
    public Class<?> componentClass() {
        return ItemReq.class;
    }

    @Override
    public JsonElement write(RecipeJS recipe, ItemReq value) {
        JsonObject json = new JsonObject();
        if (value.tag() != null) {
            json.addProperty("tag", value.tag().location().toString());
        } else {
            json.addProperty("item", ForgeRegistries.ITEMS.getKey(value.item()).toString());
        }
        if (value.nbt() != null) {
            json.addProperty("nbt", value.nbt().toString());
        }
        if (value.nbtMin() != null && !value.nbtMin().isEmpty()) {
            JsonObject min = new JsonObject();
            value.nbtMin().forEach(min::addProperty);
            json.add("nbt_min", min);
        }
        return json;
    }

    @Override
    public ItemReq read(RecipeJS recipe, Object from) {
        if (from instanceof ItemReq req) {
            return req;
        }
        // KubeJS 6 加载已有数据包配方时把每一条原样丢进来，是 Gson 的 JsonObject
        // （不是 Map、也不是 ItemStack）。没有这个分支，本模组全部祭坛配方都会
        // 报「Failed to parse recipe ... Falling back to vanilla」，日志刷屏且 KubeJS
        // 侧再也改不动它们。这里直接复用数据包的解析入口，两条路径不会走偏。
        if (from instanceof JsonElement json) {
            return ItemReq.fromJson(json);
        }
        if (from instanceof OutputItem out) {
            return ofStack(out.item);
        }
        if (from instanceof InputItem in) {
            return ofIngredient(in.ingredient);
        }
        if (from instanceof ItemStack stack) {
            return ofStack(stack);
        }
        if (from instanceof CharSequence text) {
            String raw = text.toString().trim();
            // '#命名空间:路径' 是标签写法（与原版 Ingredient / KubeJS 的标签字符串同形）。
            if (raw.startsWith("#")) {
                return ItemReq.ofTag(raw.substring(1), null, null);
            }
            return ofItemId(raw);
        }
        if (from instanceof Map<?, ?> map) {
            return ofMap(map);
        }
        throw new IllegalArgumentException(
                "无法把 " + from + " 解析成祭坛材料：支持字符串、'#标签'、Item.of(...) 或 {item|tag,nbt,nbt_min} 对象");
    }

    private static ItemReq ofItemId(String raw) {
        ResourceLocation id = ResourceLocation.tryParse(raw.trim());
        Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
        if (item == null) {
            throw new IllegalArgumentException("未知物品 id：" + raw);
        }
        return new ItemReq(item, null, null, null);
    }

    private static ItemReq ofStack(ItemStack stack) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("祭坛材料不能是空栈");
        }
        CompoundTag tag = stack.getTag();
        return new ItemReq(stack.getItem(), null, tag == null ? null : tag.copy(), null);
    }

    private static ItemReq ofIngredient(Ingredient ingredient) {
        ItemStack[] items = ingredient.getItems();
        if (items.length == 0) {
            throw new IllegalArgumentException("祭坛材料是空 Ingredient");
        }
        if (items.length > 1) {
            throw new IllegalArgumentException(
                    "祭坛材料只接受单一物品（" + items.length + " 个候选）；标签请写成 '#命名空间:标签名' 字符串或 {tag:...} 对象");
        }
        return ofStack(items[0]);
    }

    private static ItemReq ofMap(Map<?, ?> map) {
        Object rawItem = map.get("item");
        Object rawTag = map.get("tag");
        if (rawItem != null && rawTag != null) {
            throw new IllegalArgumentException("祭坛材料的 item 与 tag 只能二选一，不能同时写");
        }
        if (rawItem == null && rawTag == null) {
            throw new IllegalArgumentException("祭坛材料对象必须写 item 或 tag 之一");
        }

        CompoundTag nbt = null;
        Object rawNbt = map.get("nbt");
        if (rawNbt != null && !rawNbt.toString().isBlank()) {
            try {
                nbt = TagParser.parseTag(rawNbt.toString());
            } catch (Exception e) {
                throw new IllegalArgumentException("NBT 解析失败：" + rawNbt, e);
            }
        }

        Map<String, Integer> nbtMin = null;
        Object rawMin = map.get("nbt_min");
        if (rawMin instanceof Map<?, ?> minMap && !minMap.isEmpty()) {
            nbtMin = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : minMap.entrySet()) {
                if (!(entry.getValue() instanceof Number number)) {
                    throw new IllegalArgumentException("nbt_min 的值必须是数字：" + entry.getKey());
                }
                nbtMin.put(entry.getKey().toString(), number.intValue());
            }
        }
        if (rawTag != null) {
            // 标签合法性校验与数据包共用同一入口（不存在的标签中文报错）。
            return ItemReq.ofTag(rawTag.toString().trim(), nbt, nbtMin);
        }
        ResourceLocation id = ResourceLocation.tryParse(rawItem.toString().trim());
        Item item = id == null ? null : ForgeRegistries.ITEMS.getValue(id);
        if (item == null) {
            throw new IllegalArgumentException("未知物品 id：" + rawItem);
        }
        return new ItemReq(item, null, nbt, nbtMin);
    }
}
