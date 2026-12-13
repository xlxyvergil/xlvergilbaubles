package com.xlxyvergil.xlvergilbaubles.shop;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 商店商品条目的 {@link RecipeType} / 序列化器注册。
 *
 * <p>借配方系统做数据包与同步：条目写在 {@code data/<ns>/recipes/shop/*.json}，
 * 随原版配方一起加载、一起下发客户端，{@code /reload} 自然生效。</p>
 */
public final class XlShopRecipes {

    private XlShopRecipes() {
    }

    public static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, Xlvergilbaubles.MODID);

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, Xlvergilbaubles.MODID);

    public static final RegistryObject<RecipeType<ShopEntryRecipe>> SHOP_TYPE =
            TYPES.register("shop_entry", () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return Xlvergilbaubles.MODID + ":shop_entry";
                }
            });

    public static final RegistryObject<RecipeSerializer<ShopEntryRecipe>> SHOP_SERIALIZER =
            SERIALIZERS.register("shop_entry", ShopEntryRecipeSerializer::new);

    /** 挂 mod 总线。 */
    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        SERIALIZERS.register(modBus);
    }
}
