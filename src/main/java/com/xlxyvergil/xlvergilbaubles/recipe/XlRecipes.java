package com.xlxyvergil.xlvergilbaubles.recipe;

import net.minecraft.core.Holder;
import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 本模组的自定义配方序列化器注册表。
 *
 * <p><b>为什么只注册 serializer、不注册 {@code RecipeType}：</b>{@code CraftingRecipe#getType()}
 * 默认返回 {@code RecipeType.CRAFTING}，而 {@code CustomRecipe} 就是合成类配方；数据包按
 * {@code "type": "xlvergilbaubles:collapse_crystal_craft"} 找 serializer，registry key 必须是
 * {@code minecraft:recipe_serializer}（{@link Registries#RECIPE_SERIALIZER}）。</p>
 *
 * <p>DeferredRegister 必须挂 mod 总线；配方管理器在 common setup 之后才读数据包，晚不到。</p>
 */
public final class XlRecipes {

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Xlvergilbaubles.MODID);

    /** {@code xlvergilbaubles:collapse_crystal_craft}：崩坏结晶吸素材 / 换终章。 */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<?>> COLLAPSE_CRYSTAL_CRAFT =
            SERIALIZERS.register("collapse_crystal_craft", CollapseCrystalCraftSerializer::new);

    /** {@code xlvergilbaubles:jiu_chan_zhi_yuan_craft}：纠缠之缘复制饰品（只消耗 1 个纠缠之缘）。 */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<?>> JIU_CHAN_ZHI_YUAN_CRAFT =
            SERIALIZERS.register("jiu_chan_zhi_yuan_craft", JiuChanZhiYuanCraftSerializer::new);

    private XlRecipes() {
    }

    /** 挂 mod 总线（DeferredRegister 必须挂 mod 事件总线上）。 */
    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }
}
