package com.xlxyvergil.xlvergilbaubles.recipe;

import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * 崩坏结晶合成配方的序列化器。
 *
 * <p>配方没有任何可配置字段（判定全在 {@link CollapseCrystalCraftRecipe} 里），所以三个方法都只负责
 * 造对象 / 丢弃输入：{@code fromJson} 忽略 JSON，{@code fromNetwork} 忽略缓冲区，{@code toNetwork}
 * 不写任何东西。两侧必须对称 —— 只要 {@code toNetwork} 多写一个字节，客户端读流就会错位。</p>
 */
public class CollapseCrystalCraftSerializer implements RecipeSerializer<CollapseCrystalCraftRecipe> {

    @Override
    public CollapseCrystalCraftRecipe fromJson(ResourceLocation id, JsonObject json) {
        return new CollapseCrystalCraftRecipe(id);
    }

    @Override
    public CollapseCrystalCraftRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
        return new CollapseCrystalCraftRecipe(id);
    }

    @Override
    public void toNetwork(FriendlyByteBuf buffer, CollapseCrystalCraftRecipe recipe) {
        // 无额外数据：读取端也不读
    }
}
