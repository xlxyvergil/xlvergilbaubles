package com.xlxyvergil.xlvergilbaubles.recipe;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * 纠缠之缘复制配方的序列化器（旧工程 {@code tcc:jiu_chan_zhi_yuan_craft} 同款）。
 *
 * <p>配方本体没有参数：JSON 里只有 {@code "type"} 一个字段，网络包里也没有额外数据，
 * 因此 {@link #codec()} 与 {@link #streamCodec()} 都只是常量码表。</p>
 *
 * <p><b>1.21.1 的变化：</b>三件套 {@code fromJson/fromNetwork/toNetwork} 已被两个码表取代，
 * 配方 id 由外层 {@code RecipeHolder} 提供。</p>
 */
public class JiuChanZhiYuanCraftSerializer implements RecipeSerializer<JiuChanZhiYuanCraftRecipe> {

    @Override
    public MapCodec<JiuChanZhiYuanCraftRecipe> codec() {
        return MapCodec.unit(() -> new JiuChanZhiYuanCraftRecipe(CraftingBookCategory.MISC));
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, JiuChanZhiYuanCraftRecipe> streamCodec() {
        return StreamCodec.unit(new JiuChanZhiYuanCraftRecipe(CraftingBookCategory.MISC));
    }
}
