package com.xlxyvergil.xlvergilbaubles.recipe;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * 崩坏结晶合成配方的序列化器。
 *
 * <p>配方没有任何可配置字段（判定全在 {@link CollapseCrystalCraftRecipe} 里），所以两个码表都是
 * 常量的：读 JSON / 读网络流时直接造一个「无状态实例」，写网络流不写入任何字节。两侧必须对称 ——
 * 只要 {@code streamCodec} 多写一个字节，客户端读流就会错位。</p>
 *
 * <p><b>1.21.1 的变化：</b>配方序列化器不再是 {@code fromJson/fromNetwork/toNetwork} 三件套，
 * 而是两个码表：{@link #codec()}（数据包 JSON）与 {@link #streamCodec()}（同步给客户端）。
 * 配方的 registry id 由外层 {@code RecipeHolder} 提供，配方对象本身不再持有 id。</p>
 */
public class CollapseCrystalCraftSerializer implements RecipeSerializer<CollapseCrystalCraftRecipe> {

    /** 无字段配方：JSON 里只需要 {@code {"type": "xlvergilbaubles:collapse_crystal_craft"}}。 */
    @Override
    public MapCodec<CollapseCrystalCraftRecipe> codec() {
        return MapCodec.unit(() -> new CollapseCrystalCraftRecipe(CraftingBookCategory.MISC));
    }

    /** 无字段配方：网络流里零字节（与 {@link #codec()} 对称）。 */
    @Override
    public StreamCodec<RegistryFriendlyByteBuf, CollapseCrystalCraftRecipe> streamCodec() {
        return StreamCodec.unit(new CollapseCrystalCraftRecipe(CraftingBookCategory.MISC));
    }
}
