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

    /**
     * 网络码表：空 encode + 每次 decode 新建实例。
     *
     * <p><b>不能用 {@code StreamCodec.unit(实例)}</b>：那个编码器在 encode 时会做
     * 引用相等检查（{@code input != value} 就抛
     * {@code IllegalStateException: Can't encode ... expected ...}）。而服务端
     * {@code RecipeManager} 解析数据包时每个配方都会新建实例，与绑定在
     * serializer 上的那个实例引用必然不同 → 登录同步 {@code update_recipes} 时
     * 直接 {@code EncoderException} 把玩家踢下线。</p>
     *
     * <p>配方本身无参数，所以 encode 不写任何字节、decode 现场构造即可。</p>
     */
    @Override
    public StreamCodec<RegistryFriendlyByteBuf, JiuChanZhiYuanCraftRecipe> streamCodec() {
        return StreamCodec.of(
                (buf, recipe) -> { },
                buf -> new JiuChanZhiYuanCraftRecipe(CraftingBookCategory.MISC));
    }
}
