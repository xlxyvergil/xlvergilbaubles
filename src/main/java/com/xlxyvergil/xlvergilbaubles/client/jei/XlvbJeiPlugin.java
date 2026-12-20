package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.tcclib.client.ItemVariantSubtypeInterpreter;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.XlAltarRecipes;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.RegistryObject;

/**
 * 本模组自己的 JEI 插件（每个模组一份，不跨模组共用）。
 *
 * <p><b>只展示祭坛配方。</b>祭坛是一个真正的 {@code RecipeType}
 * （{@link XlAltarRecipes#TYPE}），配方数据在 {@code data/xlvergilbaubles/recipes/*.json} 里，
 * JEI 会自动从 {@code RecipeManager} 取，这里只负责注册类别和催化剂。</p>
 *
 * <p>旧的两类展示配方已删除：崩坏结晶吸素材（{@code CollapseCrystalRecipe}）与铁砧进化路径
 * （{@code EvolutionRecipe}）。前者随旧机制整体下线，后者随铁砧进化一起删掉 ——
 * 现在所有饰品进阶都走祭坛，JEI 里只需要一种配方形态。</p>
 *
 * <p><b>子类型解释器：</b>26 个宿主物品共用 id、靠 NBT 变体区分，不注册解释器时 JEI 会按
 * 「物品 + 全量 NBT」当子类型，同一变体换个附魔就成另一个条目。共用库的
 * {@link ItemVariantSubtypeInterpreter} 把子类型收敛成变体 id。</p>
 */
@JeiPlugin
public final class XlvbJeiPlugin implements IModPlugin {

    /** 空白之键：没有变体定义（不写 {@code curio_variants/}），注册它的子类型解释器只会得到 NONE，纯为成组。 */
    private static final ResourceLocation KONGBAI_ZHIJIAN = Xlvergilbaubles.id("kongbai_zhijian");

    @Override
    public ResourceLocation getPluginUid() {
        return Xlvergilbaubles.id("jei");
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        // 26 个宿主物品：保留未注册的变体条目（无 NBT 的宿主物品仍然可搜）
        for (RegistryObject<Item> host : XlItems.orderedHosts()) {
            ItemVariantSubtypeInterpreter.register(registration, host.get());
        }
        // 空白之键已注册（tcc_kb 唯一占用者），但它没有变体定义，解释器只会返 NONE
        BuiltInRegistries.ITEM.getOptional(KONGBAI_ZHIJIAN)
                .ifPresent(item -> ItemVariantSubtypeInterpreter.register(registration, item));
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(
                new AltarRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        // 世界还没建好时 RecipeManager 还没准备好，等下一次刷新
        if (Minecraft.getInstance().level == null) {
            return;
        }
        var recipes = Minecraft.getInstance().level.getRecipeManager()
                .getAllRecipesFor(XlAltarRecipes.ALTAR_TYPE.get());
        registration.addRecipes(AltarRecipeCategory.TYPE, recipes);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        // 祭坛方块是这类配方的操作台：搜「祭坛」就能翻到全部进阶路线
        registration.addRecipeCatalyst(new ItemStack(XlBlocks.ALTAR.get()),
                AltarRecipeCategory.TYPE);
    }
}
