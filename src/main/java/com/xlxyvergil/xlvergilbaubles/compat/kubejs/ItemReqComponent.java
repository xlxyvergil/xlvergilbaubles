package com.xlxyvergil.xlvergilbaubles.compat.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import dev.latvian.mods.kubejs.recipe.RecipeScriptContext;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponentType;
import dev.latvian.mods.rhino.type.TypeInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 祭坛材料（{@link ItemReq}）的 KubeJS 7 配方组件。
 *
 * <p>为什么不能直接用 KubeJS 内置的 {@code ItemStackComponent}：{@code ItemReq} 比原版物品多一层
 * {@code nbt_min}（数值下限，如「event_count ≥ 50」），这是祭坛「计数达标才算」的语义，
 * 内置组件表达不了。</p>
 *
 * <p><b>KubeJS 7 与 6 的差别</b>（本类是按 7 的 API 写的）：</p>
 * <ul>
 *   <li>{@code RecipeComponent} 是接口，必须实现 {@link #type()} / {@link #codec()} /
 *       {@link #typeInfo()}；写入与读取 JSON 走接口的 default 实现，它们内部只依赖
 *       {@link #codec()}，所以编解码器是唯一权威的数据格式定义；</li>
 *   <li>组件必须先注册成 {@link RecipeComponentType}（{@code registerRecipeComponents}），
 *       再经由 {@code type.instance()} 或 {@code type.inputKey(...)} 取用；</li>
 *   <li>7 里没有 {@code InputItem}/{@code OutputItem}，脚本里的 {@code Item.of(...)} 直接给
 *       {@link ItemStack}，字符串由 KubeJS 自己包装，所以 {@link #wrap} 拿到的是原始 JS 值。</li>
 * </ul>
 *
 * <p>脚本里三种写法都支持：</p>
 * <pre>
 *   'minecraft:diamond'                                            // 纯物品 id
 *   '#minecraft:swords'                                            // 物品标签（字符串简写）
 *   Item.of('xlvergilbaubles:event_charm', '{custom_data:{...}}')   // 物品 + 数据组件
 *   { item: 'xlvergilbaubles:event_charm', nbt_min: { event_count: 50 } }  // 带数值下限
 *   { item: 'xlvergilbaubles:kalpas', nbt: '{xlvlib_variant:"kalpas"}' }      // 带自定义 NBT
 *   { tag: 'minecraft:swords', nbt: '{RepairCost:0}' }              // 标签 + NBT 叠加
 * </pre>
 *
 * <p>{@code item} 与 {@code tag} 二选一，同时写会报中文错误；标签可与 {@code nbt} /
 * {@code nbt_min} 叠加，语义与数据包 JSON 完全一致（同一条 {@link ItemReq#fromJson} 路径）。</p>
 */
public final class ItemReqComponent implements RecipeComponent<ItemReq> {

    /** 组件类型 id，注册到 KubeJS 的 {@code kubejs:recipe_component} 表里。 */
    public static final ResourceLocation TYPE_ID =
            ResourceLocation.fromNamespaceAndPath("xlvergilbaubles", "item_req");

    /**
     * 单例类型。
     *
     * <p>用「函数版 unit」而不是「实例版」，是为了把 type 自己传给组件 —— 组件在
     * {@link #type()} 里原样返回它，和 KubeJS 内置的 {@code NumberComponent} 是同一套写法。
     * 直接传实例会让 {@link #type()} 只能硬编码一个静态字段，静态初始化顺序一错就拿到 null。</p>
     */
    public static final RecipeComponentType<ItemReq> TYPE =
            RecipeComponentType.unit(TYPE_ID, ItemReqComponent::new);

    /**
     * JSON ↔ {@link ItemReq}。
     *
     * <p>走 {@code PASSTHROUGH} 是因为祭坛材料有两种合法写法（裸字符串 / 对象），码表组合器
     * 表达不了这种「要么是 A 要么是 B」的形态；这里直接把整块原文转成 Gson 树，交给
     * {@link ItemReq#fromJson} —— 数据包和脚本走的是<b>同一条</b>解析路径，不会出现
     * 「配方文件能读、脚本写不进去」这种两套逻辑对不上的情况。</p>
     */
    private static final Codec<ItemReq> CODEC = Codec.PASSTHROUGH.comapFlatMap(
            dynamic -> {
                JsonElement json = dynamic.convert(JsonOps.INSTANCE).getValue();
                try {
                    return DataResult.success(ItemReq.fromJson(json));
                } catch (RuntimeException e) {
                    return DataResult.error(e::getMessage);
                }
            },
            req -> new Dynamic<>(JsonOps.INSTANCE, writeJson(req))
    );

    private final RecipeComponentType<?> type;

    private ItemReqComponent(RecipeComponentType<?> type) {
        this.type = type;
    }

    @Override
    public RecipeComponentType<?> type() {
        return type;
    }

    @Override
    public Codec<ItemReq> codec() {
        return CODEC;
    }

    @Override
    public TypeInfo typeInfo() {
        return TypeInfo.of(ItemReq.class);
    }

    /**
     * 把脚本里给的值转成 {@link ItemReq}。
     *
     * <p>KubeJS 7 的 {@code Item.of(...)} 返回 {@link ItemStack}；裸字符串、对象字面量则是
     * 原始 JS 值，对象要用 {@code cx.optionalMapOf} 取成 Map —— 直接判 {@code instanceof Map}
     * 是拿不到的，Rhino 的 JS 对象不是 java.util.Map。</p>
     */
    @Override
    @Nullable
    public ItemReq wrap(RecipeScriptContext recipeCx, @Nullable Object from) {
        if (from == null) {
            return null;
        }
        if (from instanceof ItemReq req) {
            return req;
        }
        if (from instanceof ItemStack stack) {
            return ofStack(stack);
        }
        if (from instanceof Ingredient ingredient) {
            return ofIngredient(ingredient);
        }
        if (from instanceof CharSequence text) {
            return ofItemId(text.toString());
        }
        if (from instanceof JsonElement json) {
            return ItemReq.fromJson(json);
        }

        Map<String, Object> map = recipeCx.cx().optionalMapOf(from);
        if (map != null) {
            return ofMap(recipeCx, map);
        }

        throw new IllegalArgumentException(
                "无法把 " + from + " 解析成祭坛材料：支持字符串、'#标签'、Item.of(...) 或 {item|tag,nbt,nbt_min} 对象");
    }

    @Override
    public String toString() {
        return "xlvergilbaubles:item_req";
    }

    // ---------------------------------------------------------------- 编解码

    /** {@link ItemReq} → 与数据包完全一致的 JSON 写法。 */
    private static JsonElement writeJson(ItemReq req) {
        JsonObject json = new JsonObject();
        // 标签要求写 tag，单物品要求写 item —— 与 ItemReq.fromJson 的二选一约定对齐。
        if (req.tag() != null) {
            json.addProperty("tag", req.tag().location().toString());
        } else {
            json.addProperty("item", BuiltInRegistries.ITEM.getKey(req.item()).toString());
        }

        // 空标签不写：写出去是个空串，读回来又被当成「要求空 NBT」，语义会变窄
        CompoundTag nbt = req.nbt();
        if (nbt != null && !nbt.isEmpty()) {
            json.addProperty("nbt", nbt.toString());
        }

        Map<String, Integer> min = req.nbtMin();
        if (min != null && !min.isEmpty()) {
            JsonObject minJson = new JsonObject();
            min.forEach(minJson::addProperty);
            json.add("nbt_min", minJson);
        }

        return json;
    }

    // ---------------------------------------------------------------- 各种入参形态

    private static ItemReq ofItemId(String raw) {
        String trimmed = raw.trim();
        // 与原版 Ingredient 一致：# 开头是标签简写。
        if (trimmed.startsWith("#")) {
            return ofTagId(trimmed.substring(1));
        }
        ResourceLocation id = ResourceLocation.tryParse(trimmed);
        Item item = id == null ? null : BuiltInRegistries.ITEM.get(id);
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            throw new IllegalArgumentException("未知物品 id：" + raw);
        }
        return new ItemReq(item, null, null);
    }

    /** 标签 id → 标签要求（允许带 # 前缀）；id 非法时报中文错误。 */
    private static ItemReq ofTagId(String raw) {
        String trimmed = raw.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1);
        }
        ResourceLocation id = ResourceLocation.tryParse(trimmed);
        if (id == null) {
            throw new IllegalArgumentException("非法的物品标签 id：" + raw);
        }
        return new ItemReq(null, TagKey.create(Registries.ITEM, id), null, null);
    }

    private static ItemReq ofStack(ItemStack stack) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("祭坛材料不能是空栈");
        }
        // 1.21.1 起自定义 NBT 在 minecraft:custom_data 组件里，只能经 xlvlib 的助手读写
        CompoundTag tag = ItemNbtHelper.getTag(stack).copy();
        return new ItemReq(stack.getItem(), tag.isEmpty() ? null : tag, null);
    }

    private static ItemReq ofIngredient(Ingredient ingredient) {
        ItemStack[] items = ingredient.getItems();
        if (items.length == 0) {
            throw new IllegalArgumentException("祭坛材料是空 Ingredient");
        }
        if (items.length > 1) {
            throw new IllegalArgumentException(
                    "祭坛材料只接受单一物品（" + items.length + " 个候选）；标签请写成 '#minecraft:swords' 或 {tag: 'minecraft:swords'}");
        }
        return ofStack(items[0]);
    }

    private static ItemReq ofMap(RecipeScriptContext recipeCx, Map<?, ?> map) {
        Object rawItem = map.get("item");
        Object rawTag = map.get("tag");
        if (rawItem != null && rawTag != null) {
            throw new IllegalArgumentException("祭坛材料不能同时写 item 和 tag（二选一）");
        }
        if (rawItem == null && rawTag == null) {
            throw new IllegalArgumentException("祭坛材料对象必须写 item 或 tag 之一");
        }

        CompoundTag nbt = parseNbt(rawNbt(map.get("nbt")));

        Map<String, Integer> nbtMin = null;
        Map<String, Object> minMap = optionalMap(recipeCx, map.get("nbt_min"));
        if (minMap != null && !minMap.isEmpty()) {
            nbtMin = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : minMap.entrySet()) {
                if (!(entry.getValue() instanceof Number number)) {
                    throw new IllegalArgumentException("nbt_min 的值必须是数字：" + entry.getKey());
                }
                nbtMin.put(entry.getKey(), number.intValue());
            }
        }
        if (rawTag != null) {
            String tagRaw = rawTag.toString().trim();
            if (tagRaw.startsWith("#")) {
                tagRaw = tagRaw.substring(1);
            }
            ResourceLocation tagId = ResourceLocation.tryParse(tagRaw);
            if (tagId == null) {
                throw new IllegalArgumentException("非法的物品标签 id：" + rawTag);
            }
            return new ItemReq(null, TagKey.create(Registries.ITEM, tagId), nbt, nbtMin);
        }
        ResourceLocation id = ResourceLocation.tryParse(rawItem.toString().trim());
        Item item = id == null ? null : BuiltInRegistries.ITEM.get(id);
        if (item == null || item == Items.AIR) {
            throw new IllegalArgumentException("未知物品 id：" + rawItem);
        }
        return new ItemReq(item, nbt, nbtMin);
    }

    /** {@code nbt} 字段原样返回；顺手把 Rhino 的 NBT 标签拆成字符串。 */
    @Nullable
    private static Object rawNbt(@Nullable Object value) {
        if (value instanceof net.minecraft.nbt.StringTag stringTag) {
            return stringTag.getAsString();
        }
        if (value instanceof net.minecraft.nbt.Tag tag) {
            return tag.toString();
        }
        return value;
    }

    @Nullable
    private static CompoundTag parseNbt(@Nullable Object raw) {
        if (raw == null) {
            return null;
        }
        String snbt = raw.toString().trim();
        if (snbt.isEmpty()) {
            return null;
        }
        try {
            return TagParser.parseTag(snbt);
        } catch (Exception e) {
            throw new IllegalArgumentException("NBT 解析失败：" + snbt, e);
        }
    }

    /** 取「对象形态」的值；不是对象就返回 null（{@code nbt_min} 缺省时是 undefined）。 */
    @Nullable
    private static Map<String, Object> optionalMap(RecipeScriptContext recipeCx, @Nullable Object value) {
        if (value == null) {
            return null;
        }
        return recipeCx.cx().optionalMapOf(value);
    }
}
