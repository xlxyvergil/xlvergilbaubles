package com.xlxyvergil.xlvergilbaubles.shop;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.stream.Stream;

/**
 * 商店商品条目的序列化器（1.21.1 形态：{@code MapCodec} + {@code StreamCodec}）。
 *
 * <p>数据包字段（与 TaczCurios 的 {@code tcc:shop_entry} 一致，不含件数 / NBT 扩展）：</p>
 * <pre>{@code
 * {
 *   "type": "xlvergilbaubles:shop_entry",
 *   "item": "xlvergilbaubles:event_charm",   // 商品物品 id（必填，任意已注册物品）
 *   "variant": "event_kill",                 // 可选：事件改装件填变体 id，记录残片填残片 id
 *   "currency": "minecraft:netherite_scrap", // 货币物品 id（必填，任意已注册物品）
     *   "price": 6,                              // 单价（必填，正整数）
     *   "nbt": "{eventCond:{event_inscribed:1b}}" // 可选：写进出货栈的额外 NBT
 * }
 * }</pre>
 *
 * <p>与 TaczCurios 同口径：货币是<b>逐条目</b>的，同一个购物车里可以混用多种货币；
 * 图标与余额按条目货币显示，没有「全局只有一种货币」的假设。</p>
 *
 * <p>没有排序号字段：目录顺序由价格、物品 id、配方 id 依次决定（见 {@link XlShopCatalog}）。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code fromJson / fromNetwork / toNetwork} 不再是
 * {@link RecipeSerializer} 的抽象方法，改为{@code codec()} + {@code streamCodec()}；
 * JSON 解析仍是同一套 Gson 逻辑（{@link RecipeSerializer} 的码表组合器表达不了可选字段
 * 与「正整数校验」），因此 {@code decode} 先把码表的 map 转成 {@link JsonOps} 的
 * {@link JsonObject} 再走原解析路径。注册表查询换成 {@code BuiltInRegistries.ITEM}。</p>
 */
public class ShopEntryRecipeSerializer implements RecipeSerializer<ShopEntryRecipe> {

    /**
     * 码表：解码时把整张 map 转回 {@link JsonObject}，交给与 1.20.1 同一套 Gson 解析。
     *
     * <p>{@code keys} 为空、{@code encode} 原样返回 —— 商店条目只被读取（数据包 → 两端），
     * 没有回写路径，因此不需要可逆的编码器。</p>
     */
    public static final MapCodec<ShopEntryRecipe> CODEC = new MapCodec<>() {
        @Override
        public <T> DataResult<ShopEntryRecipe> decode(DynamicOps<T> ops, MapLike<T> input) {
            try {
                JsonElement element = ops.convertTo(JsonOps.INSTANCE, ops.createMap(input.entries()));
                return DataResult.success(fromJson(element.getAsJsonObject()));
            } catch (RuntimeException e) {
                return DataResult.error(() -> String.valueOf(e.getMessage()));
            }
        }

        @Override
        public <T> RecordBuilder<T> encode(ShopEntryRecipe input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            return prefix;
        }

        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.empty();
        }
    };

    /**
     * 网络码表：只发四个字段（物品注册名 / 变体 id / 货币注册名 / 单价）。
     *
     * <p>变体 id 用 {@code writeUtf} 而不是 {@code ResourceLocation}：它允许是裸路径
     * （数据包写 {@code event_kill}），解析成全 id 是消费端的事，协议层不该替它补命名空间。</p>
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, ShopEntryRecipe> STREAM_CODEC =
            StreamCodec.of(ShopEntryRecipeSerializer::toNetwork, ShopEntryRecipeSerializer::fromNetwork);

    /** 变体 id 的最大长度（与 {@code FriendlyByteBuf#readUtf} 的校验一致）。 */
    private static final int MAX_VARIANT_ID_LENGTH = 128;

    public static ShopEntryRecipe fromJson(JsonObject json) {
        Item item = readItem(json, "item", "商店条目");
        Item currency = readItem(json, "currency", "商店条目");
        String variant = GsonHelper.getAsString(json, "variant", null);
        int price = GsonHelper.getAsInt(json, "price", 0);
        if (price <= 0) {
            throw new IllegalArgumentException("Shop entry 的 price 必须是正整数，实际是 " + price);
        }
        return new ShopEntryRecipe(item, variant, currency, price, readNbt(json));
    }

    public static ShopEntryRecipe fromNetwork(RegistryFriendlyByteBuf buf) {
        ResourceLocation itemId = buf.readResourceLocation();
        int hasVariant = buf.readVarInt();
        String variant = hasVariant == 0 ? null : buf.readUtf(MAX_VARIANT_ID_LENGTH);
        ResourceLocation currencyId = buf.readResourceLocation();
        int price = buf.readVarInt();
        CompoundTag extraNbt = buf.readBoolean() ? buf.readNbt() : null;
        Item item = BuiltInRegistries.ITEM.get(itemId);
        Item currency = BuiltInRegistries.ITEM.get(currencyId);
        if (item == null || item == Items.AIR || currency == null || currency == Items.AIR) {
            throw new IllegalArgumentException("Shop entry 同步时引用了未注册物品: " + itemId + " / " + currencyId);
        }
        return new ShopEntryRecipe(item, variant, currency, Math.max(1, price), extraNbt);
    }

    public static void toNetwork(RegistryFriendlyByteBuf buf, ShopEntryRecipe recipe) {
        buf.writeResourceLocation(BuiltInRegistries.ITEM.getKey(recipe.item()));
        boolean hasVariant = recipe.variantId() != null && !recipe.variantId().isBlank();
        buf.writeVarInt(hasVariant ? 1 : 0);
        if (hasVariant) {
            buf.writeUtf(recipe.variantId(), MAX_VARIANT_ID_LENGTH);
        }
        buf.writeResourceLocation(BuiltInRegistries.ITEM.getKey(recipe.currency()));
        buf.writeVarInt(recipe.price());
        CompoundTag extraNbt = recipe.extraNbt();
        buf.writeBoolean(extraNbt != null);
        if (extraNbt != null) {
            buf.writeNbt(extraNbt);
        }
    }

    private static CompoundTag readNbt(JsonObject json) {
        String raw = GsonHelper.getAsString(json, "nbt", null);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return TagParser.parseTag(raw);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalArgumentException("Shop entry 的 nbt 写法有误: " + raw, e);
        }
    }

    /** 读一个物品 id；缺失或未注册时抛异常（数据包写错就应该在加载日志里显眼）。 */
    private static Item readItem(JsonObject json, String key, String owner) {
        String raw = GsonHelper.getAsString(json, key, null);
        if (raw == null) {
            throw new IllegalArgumentException(owner + " 缺少 '" + key + "'");
        }
        ResourceLocation itemId = ResourceLocation.tryParse(raw);
        Item item = itemId == null ? null : BuiltInRegistries.ITEM.get(itemId);
        if (item == null || item == Items.AIR) {
            throw new IllegalArgumentException(owner + " 引用了未知物品 '" + raw + "'");
        }
        return item;
    }

    @Override
    public MapCodec<ShopEntryRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, ShopEntryRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
