package com.xlxyvergil.xlvergilbaubles.altar;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 祭坛配方的 {@link RecipeType} 与序列化器注册。
 *
 * <p>用真的 {@code RecipeType} 而不是自建 JSON 表：配方因此能进 {@code RecipeManager}，
 * {@code /reload} 会重新加载，接 JEI 也只需加一个分类。</p>
 */
public final class XlAltarRecipes {

    private XlAltarRecipes() {
    }

    public static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, Xlvergilbaubles.MODID);

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, Xlvergilbaubles.MODID);

    public static final RegistryObject<RecipeType<AltarRecipe>> ALTAR_TYPE =
            TYPES.register("altar", () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return Xlvergilbaubles.MODID + ":altar";
                }
            });

    public static final RegistryObject<RecipeSerializer<AltarRecipe>> ALTAR_SERIALIZER =
            SERIALIZERS.register("altar", AltarRecipe.Serializer::new);

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        SERIALIZERS.register(modBus);
    }
}
