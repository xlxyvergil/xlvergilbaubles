package com.xlxyvergil.xlvergilbaubles.compat.kubejs;

import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.BooleanComponent;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponentTypeRegistry;
import dev.latvian.mods.kubejs.recipe.component.StringComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchemaRegistry;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 把祭坛配方（{@code xlvergilbaubles:altar}）暴露给 KubeJS 7。
 *
 * <p>KubeJS 通过 mod jar 根目录的 {@code kubejs.plugins.txt} 发现本类；本模组没装 KubeJS 时
 * 这个文件只是普通资源，不会加载任何 KubeJS 类型（本类也只在 KubeJS 存在时才被触碰）。</p>
 *
 * <p>脚本用法：</p>
 * <pre>
 *   ServerEvents.recipes(event =&gt; {
 *     event.recipes.xlvergilbaubles.altar(
 *       ['minecraft:diamond', { item: 'xlvergilbaubles:event_charm', nbt_min: { event_count: 50 } }],
 *       'xlvergilbaubles:aponia',
 *       'minecraft:netherite_ingot'
 *     ).id('mypack:custom_aponia')
 *
 *     // copy_target 动态产物：产出 = 投入的目标物本身 + 作者声明的组件（附魔等）
 *     event.recipes.xlvergilbaubles.altar(
 *       ['minecraft:diamond'],
 *       { copy_target: true, components: { 'minecraft:enchantments': { levels: { 'minecraft:sharpness': 5 } } } },
 *       { tag: 'minecraft:swords' }
 *     )
 *   })
 * </pre>
 *
 * <p><b>KubeJS 7 与 6 的差别</b>：{@code KubeJSPlugin} 从抽象类变成了<b>接口</b>（方法全是
 * default，所以这里是 {@code implements} 而不是 {@code extends}）；schema 注册的入口参数从
 * {@code RegisterRecipeSchemasEvent} 变成 {@link RecipeSchemaRegistry}；内置组件从
 * {@code ItemComponents.OUTPUT} / {@code StringComponent.ANY} 变成
 * {@code ItemStackComponent.ITEM_STACK} / {@code StringComponent.STRING}，而且它们是
 * {@link dev.latvian.mods.kubejs.recipe.component.RecipeComponentType} 而非组件实例，
 * {@code key(...)} 直接挂在类型上。</p>
 */
public class XlvbKubeJSPlugin implements KubeJSPlugin {

    /** 基座材料表：祭坛一次要摆好几个，按列表处理。 */
    private static final RecipeKey<List<ItemReq>> INGREDIENTS =
            ItemReqComponent.TYPE.instance().asList().inputKey("ingredients");

    /**
     * 产物。自定义 {@link AltarResultComponent}：静态写法与内置 {@code ItemStackComponent}
     * 完全兼容（{@code {"id":..,"count":..}}），另支持 copy_target 动态产物
     * （{@code {copy_target:true, count?, components?}} → {@code {"type":"xlvergilbaubles:copy_target",...}}）。
     */
    private static final RecipeKey<ItemStack> RESULT =
            AltarResultComponent.TYPE.outputKey("result");

    /** 祭坛自己那个槽里的东西：可选，省略时表示「祭坛槽必须是空的」。 */
    private static final RecipeKey<ItemReq> TARGET =
            ItemReqComponent.TYPE.otherKey("target").optional((ItemReq) null);

    private static final RecipeKey<String> ADVANCEMENT =
            StringComponent.STRING.otherKey("advancement").optional((String) null);

    private static final RecipeKey<Boolean> REQUIRE_OWNER =
            BooleanComponent.BOOLEAN.otherKey("require_owner").optional(false);

    /**
     * 注册自定义组件。
     *
     * <p>必须先于 schema 注册 —— schema 里的 {@code key} 是拿组件实例建的，组件类型没登记
     * 时 KubeJS 在导出/复读配方 JSON 时会找不到对应的 codec。</p>
     */
    @Override
    public void registerRecipeComponents(RecipeComponentTypeRegistry registry) {
        registry.register(ItemReqComponent.TYPE);
        registry.register(AltarResultComponent.TYPE);
    }

    @Override
    public void registerRecipeSchemas(RecipeSchemaRegistry registry) {
        registry.namespace("xlvergilbaubles").register("altar",
                new RecipeSchema(INGREDIENTS, RESULT, TARGET, ADVANCEMENT, REQUIRE_OWNER)
                        // altar(材料, 产物)
                        .constructor(INGREDIENTS, RESULT)
                        // altar(材料, 产物, 目标物)
                        .constructor(INGREDIENTS, RESULT, TARGET)
                        // altar(材料, 产物, 目标物, 进度)
                        .constructor(INGREDIENTS, RESULT, TARGET, ADVANCEMENT)
                        // altar(材料, 产物, 目标物, 进度, 是否要求绑定)
                        .constructor(INGREDIENTS, RESULT, TARGET, ADVANCEMENT, REQUIRE_OWNER));
    }
}
