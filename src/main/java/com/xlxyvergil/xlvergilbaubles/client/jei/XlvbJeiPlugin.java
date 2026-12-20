package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.tcclib.client.ItemVariantSubtypeInterpreter;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;

import java.util.ArrayList;
import java.util.List;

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
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 本模组自己的 JEI 插件（每个模组一份，不跨模组共用）。
 *
 * <p><b>子类型解释器：</b>26 个宿主物品共用 id、靠 NBT 变体区分，不注册解释器时 JEI 会按
 * 「物品 + 全量 NBT」当子类型，同一变体换个附魔就成另一个条目。共用库的
 * {@link ItemVariantSubtypeInterpreter} 把子类型收敛成变体 id。</p>
 *
 * <p><b>祭坛配方页：</b>分类、催化剂、配方三处注册都在本类。配方来源是服务端的
 * {@code RecipeManager}：{@link XlAltarRecipes#ALTAR_TYPE} 下的每条 {@link RecipeHolder}
 * 取出 {@code value()} 交给 JEI。JEI 启动时服务端已经起来了，所以
 * {@link ServerLifecycleHooks#getCurrentServer()} 一定是非 null；万一为 null 就静默跳过，
 * 宁可这一页空着也不要抛异常把整个 JEI 拖崩。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code IRecipeCategory}/{@code IModPlugin} 走 JEI 19.21 的新 API；
 * 配方一律是 {@code RecipeHolder}（{@code holder.value()}），
 * {@code registerCategories(IRegistration)} 用 {@code addCategory}。</p>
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
        for (DeferredHolder<Item, Item> host : XlItems.orderedHosts()) {
            ItemVariantSubtypeInterpreter.register(registration, host.get());
        }
        // 空白之键已注册（tcc_kb 唯一占用者），但它没有变体定义，解释器只会返 NONE
        BuiltInRegistries.ITEM.getOptional(KONGBAI_ZHIJIAN)
                .ifPresent(item -> ItemVariantSubtypeInterpreter.register(registration, item));
    }

    /** 祭坛页本身。 */
    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new AltarRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    /** 祭坛方块作为「用途」入口出现在 JEI 里。 */
    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(XlBlocks.ALTAR.get()), AltarRecipeCategory.TYPE);
    }

    /**
     * 把客户端同步过来的祭坛配方交给 JEI。
     *
     * <p><b>不能用 {@code ServerLifecycleHooks.getCurrentServer()}：</b>纯客户端连别人的专用服时
     * 没有集成服务端，那个钩子恒返回 {@code null}，于是整页配方被静默跳过——这正是
     * 「1.21.1 JEI 祭坛配方全部失效」的根因（dev 单机测不出来，只有纯客户端连专用服才暴露）。
     * 客户端 {@code Level} 上有服务端同步过来的 RecipeManager，用它即可。</p>
     */
    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        List<RecipeHolder<AltarRecipe>> holders =
                level.getRecipeManager().getAllRecipesFor(XlAltarRecipes.ALTAR_TYPE.get());
        List<AltarRecipe> recipes = new ArrayList<>(holders.size());
        for (RecipeHolder<AltarRecipe> holder : holders) {
            recipes.add(holder.value());
        }
        registration.addRecipes(AltarRecipeCategory.TYPE, recipes);
    }
}
