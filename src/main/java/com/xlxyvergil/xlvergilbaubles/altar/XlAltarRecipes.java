package com.xlxyvergil.xlvergilbaubles.altar;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 祭坛配方的 {@link RecipeType} 与序列化器注册。
 *
 * <p>{@code xlvergilbaubles:altar} 这个配方类型由 {@link #ALTAR_TYPE} 提供，
 * 序列化器是 {@link AltarRecipe.Serializer}（1.21.1 形态：{@code MapCodec} + {@code StreamCodec}）。</p>
 *
 * <p><b>为什么用真的 {@code RecipeType}</b>：配方因此能进 {@code RecipeManager}，
 * {@code /reload} 会重新加载，接 JEI 也只需加一个分类；自建 JSON 表拿不到这些。</p>
 *
 * <p>注册表 id 用 {@link Registries#RECIPE_TYPE} / {@link Registries#RECIPE_SERIALIZER}，
 * 不是 1.20.1 的 {@code ForgeRegistries.RECIPE_TYPES} / {@code ForgeRegistries.RECIPE_SERIALIZERS}。</p>
 */
public final class XlAltarRecipes {

    /** 配方类型注册器（{@code minecraft:recipe_type}）。 */
    public static final DeferredRegister<RecipeType<?>> TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Xlvergilbaubles.MODID);

    /** 配方序列化器注册器（{@code minecraft:recipe_serializer}）。 */
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Xlvergilbaubles.MODID);

    /** 12 基座集合匹配的配方类型。 */
    public static final DeferredHolder<RecipeType<?>, RecipeType<AltarRecipe>> ALTAR_TYPE =
            TYPES.register("altar", () -> new RecipeType<AltarRecipe>() {
                @Override
                public String toString() {
                    return Xlvergilbaubles.MODID + ":altar";
                }
            });

    /** 祭坛配方的序列化器。 */
    public static final DeferredHolder<RecipeSerializer<?>, AltarRecipe.Serializer> ALTAR_SERIALIZER =
            SERIALIZERS.register("altar", AltarRecipe.Serializer::new);

    private XlAltarRecipes() {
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
