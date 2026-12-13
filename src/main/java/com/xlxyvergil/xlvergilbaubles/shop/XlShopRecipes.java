package com.xlxyvergil.xlvergilbaubles.shop;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 商店商品条目的 {@link RecipeType} / 序列化器注册。
 *
 * <p>借配方系统做数据包与同步：条目写在 {@code data/<ns>/recipe/shop/*.json}，
 * 随原版配方一起加载、一起下发客户端，{@code /reload} 自然生效。</p>
 *
 * <p><b>1.21.1 迁移点</b>：注册表 id 用 {@link Registries#RECIPE_TYPE} /
 * {@link Registries#RECIPE_SERIALIZER}（NeoForge 的 {@code DeferredRegister}），
 * 不是 1.20.1 的 {@code ForgeRegistries.RECIPE_TYPES} / {@code ForgeRegistries.RECIPE_SERIALIZERS}；
 * 注册对象类型是 {@code DeferredHolder} 而不是 {@code RegistryObject}。</p>
 */
public final class XlShopRecipes {

    /** 配方类型注册器（{@code minecraft:recipe_type}）。 */
    public static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Xlvergilbaubles.MODID);

    /** 配方序列化器注册器（{@code minecraft:recipe_serializer}）。 */
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Xlvergilbaubles.MODID);

    /** 商店条目的配方类型；只借用配方系统做数据包与同步，不参与合成。 */
    public static final DeferredHolder<RecipeType<?>, RecipeType<ShopEntryRecipe>> SHOP_TYPE =
            TYPES.register("shop_entry", () -> new RecipeType<ShopEntryRecipe>() {
                @Override
                public String toString() {
                    return Xlvergilbaubles.MODID + ":shop_entry";
                }
            });

    /** 商店条目的序列化器。 */
    public static final DeferredHolder<RecipeSerializer<?>, ShopEntryRecipeSerializer> SHOP_SERIALIZER =
            SERIALIZERS.register("shop_entry", ShopEntryRecipeSerializer::new);

    private XlShopRecipes() {
    }

    /**
     * 挂 mod 总线。
     *
     * <p>必须在数据包装载之前完成（配方 JSON 的 {@code "type"} 在
     * {@code ReloadableResourceManager} 同步加载时就要求序列化器已注册），
     * 所以由主类构造器直接调用，不等 common setup。</p>
     */
    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        SERIALIZERS.register(modBus);
    }
}
