package com.xlxyvergil.xlvergilbaubles.compat.kubejs;

import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.item.OutputItem;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.BooleanComponent;
import dev.latvian.mods.kubejs.recipe.component.ItemComponents;
import dev.latvian.mods.kubejs.recipe.component.StringComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;
import dev.latvian.mods.kubejs.recipe.schema.RegisterRecipeSchemasEvent;

/**
 * 把祭坛配方（{@code xlvergilbaubles:altar}）暴露给 KubeJS。
 *
 * <p>KubeJS 通过 mod jar 根目录的 {@code kubejs.plugins.txt} 发现本类；本模组没装 KubeJS 时
 * 这个文件只是普通资源，不会加载任何 KubeJS 类型（本类也只在 KubeJS 存在时才被触碰）。</p>
 *
 * <p>脚本用法：</p>
 * <pre>
 *   ServerEvents.recipes(event =&gt; {
 *     event.recipes.xlvergilbaubles.altar(
 *       ['minecraft:diamond', { item: 'xlvergilbaubles:event_charm', nbt_min: { event_count: 50 } }],
 *       Item.of('xlvergilbaubles:aponia', '{tcc_variant:"xlvergilbaubles:aponia"}'),
 *       'minecraft:netherite_ingot'
 *     ).id('mypack:custom_aponia')
 *   })
 * </pre>
 */
public class XlvbKubeJSPlugin extends KubeJSPlugin {

    private static final RecipeKey<ItemReq[]> INGREDIENTS =
            ItemReqComponent.INSTANCE.asArray().key("ingredients");
    private static final RecipeKey<OutputItem> RESULT =
            ItemComponents.OUTPUT.key("result");
    private static final RecipeKey<ItemReq> TARGET =
            ItemReqComponent.INSTANCE.key("target").optional((ItemReq) null);
    private static final RecipeKey<String> ADVANCEMENT =
            StringComponent.ANY.key("advancement").optional((String) null);
    private static final RecipeKey<Boolean> REQUIRE_OWNER =
            BooleanComponent.BOOLEAN.key("require_owner").optional(false);

    @Override
    public void registerRecipeSchemas(RegisterRecipeSchemasEvent event) {
        event.namespace("xlvergilbaubles").register("altar",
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
