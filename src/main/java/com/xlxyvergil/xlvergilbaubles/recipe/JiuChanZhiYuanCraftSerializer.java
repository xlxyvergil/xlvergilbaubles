package com.xlxyvergil.xlvergilbaubles.recipe;

import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * 纠缠之缘复制配方的序列化器（旧工程 {@code tcc:jiu_chan_zhi_yuan_craft} 同款）。
 *
 * <p>配方本体没有参数：JSON 里只有 {@code "type"} 一个字段，网络包里也没有额外数据，
 * 因此 {@link #fromJson} 与 {@link #fromNetwork} 都只读 id 构造，{@link #toNetwork} 空实现。</p>
 */
public class JiuChanZhiYuanCraftSerializer implements RecipeSerializer<JiuChanZhiYuanCraftRecipe> {

    @Override
    public JiuChanZhiYuanCraftRecipe fromJson(ResourceLocation recipeId, JsonObject json) {
        return new JiuChanZhiYuanCraftRecipe(recipeId);
    }

    @Override
    public JiuChanZhiYuanCraftRecipe fromNetwork(ResourceLocation recipeId, FriendlyByteBuf buffer) {
        return new JiuChanZhiYuanCraftRecipe(recipeId);
    }

    @Override
    public void toNetwork(FriendlyByteBuf buffer, JiuChanZhiYuanCraftRecipe recipe) {
        // 无额外数据
    }
}
