package com.xlxyvergil.xlvergilbaubles.shop;

import com.google.gson.JsonObject;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * 商店商品条目的序列化器（1.20.1 形态：fromJson / fromNetwork / toNetwork）。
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
 * 图标与余额按条目货币显示，没有“全局只有一种货币”的假设。</p>
 *
 * <p>没有排序号字段：目录顺序由价格、物品 id、配方 id 依次决定（见 {@code XlShopCatalog}）。</p>
 */
public class ShopEntryRecipeSerializer implements RecipeSerializer<ShopEntryRecipe> {

    @Override
    public ShopEntryRecipe fromJson(ResourceLocation id, JsonObject json) {
        Item item = readItem(id, json, "item", true);
        Item currency = readItem(id, json, "currency", true);
        String variant = GsonHelper.getAsString(json, "variant", null);
        int price = GsonHelper.getAsInt(json, "price", 0);
        if (price <= 0) {
            throw new IllegalArgumentException("Shop entry " + id + " 的 price 必须是正整数，实际是 " + price);
        }
        return new ShopEntryRecipe(id, item, variant, currency, price, readNbt(id, json));
    }

    @Override
    public ShopEntryRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
        Item item = ForgeRegistries.ITEMS.getValue(buf.readResourceLocation());
        String variant = buf.readBoolean() ? buf.readUtf() : null;
        Item currency = ForgeRegistries.ITEMS.getValue(buf.readResourceLocation());
        int price = buf.readVarInt();
        CompoundTag extraNbt = buf.readBoolean() ? buf.readNbt() : null;
        if (item == null || item == Items.AIR || currency == null || currency == Items.AIR) {
            throw new IllegalArgumentException("Shop entry " + id + " 引用了未注册物品");
        }
        return new ShopEntryRecipe(id, item, variant, currency, price, extraNbt);
    }

    @Override
    public void toNetwork(FriendlyByteBuf buf, ShopEntryRecipe recipe) {
        buf.writeResourceLocation(ForgeRegistries.ITEMS.getKey(recipe.item()));
        boolean hasVariant = recipe.variantId() != null;
        buf.writeBoolean(hasVariant);
        if (hasVariant) {
            buf.writeUtf(recipe.variantId());
        }
        buf.writeResourceLocation(ForgeRegistries.ITEMS.getKey(recipe.currency()));
        buf.writeVarInt(recipe.price());
        CompoundTag extraNbt = recipe.extraNbt();
        buf.writeBoolean(extraNbt != null);
        if (extraNbt != null) {
            buf.writeNbt(extraNbt);
        }
    }

    @Nullable
    private static CompoundTag readNbt(ResourceLocation id, JsonObject json) {
        String raw = GsonHelper.getAsString(json, "nbt", null);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return TagParser.parseTag(raw);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalArgumentException("Shop entry " + id + " 的 nbt 写法有误: " + raw, e);
        }
    }

    /** 读一个物品 id；缺失或未注册时抛异常（数据包写错就应该在加载日志里显眼）。 */
    private static Item readItem(ResourceLocation id, JsonObject json, String key, boolean required) {
        String raw = GsonHelper.getAsString(json, key, null);
        if (raw == null) {
            if (required) {
                throw new IllegalArgumentException("Shop entry " + id + " 缺少 '" + key + "'");
            }
            return Items.AIR;
        }
        ResourceLocation itemId = ResourceLocation.tryParse(raw);
        Item item = itemId == null ? null : ForgeRegistries.ITEMS.getValue(itemId);
        if (item == null || item == Items.AIR) {
            throw new IllegalArgumentException("Shop entry " + id + " 引用了未知物品 '" + raw + "'");
        }
        return item;
    }
}
