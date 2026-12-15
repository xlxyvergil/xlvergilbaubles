package com.xlxyvergil.xlvergilbaubles.compat.kubejs;

import com.xlxyvergil.xlvergilbaubles.altar.ItemReq;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.BooleanComponent;
import dev.latvian.mods.kubejs.recipe.component.StringComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeComponentFactoryRegistryEvent;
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
 *
 * <p>动态产物（copy_target）：产出 = 投入的目标物本身，只叠加显式 NBT：</p>
 * <pre>
 *   ServerEvents.recipes(event =&gt; {
 *     event.recipes.xlvergilbaubles.altar(
 *       ['minecraft:diamond'],
 *       { copy_target: true, nbt: '{Enchantments:[{id:"minecraft:sharpness",lvl:5s}]}' },
 *       { tag: 'minecraft:swords' }
 *     ).id('mypack:sharpen_sword')
 *   })
 * </pre>
 */
public class XlvbKubeJSPlugin extends KubeJSPlugin {

    private static final RecipeKey<ItemReq[]> INGREDIENTS =
            ItemReqComponent.INSTANCE.asArray().key("ingredients");
    // 自定义 result 组件：静态 ItemStack 照旧兼容，另接受 {copy_target:true, count?, nbt?}。
    private static final RecipeKey<AltarResult> RESULT =
            AltarResultComponent.INSTANCE.key("result");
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

    /** 注册自定义组件类型：让 KubeJS 的组件表认识祭坛产物（probe/类型描述用）。 */
    @Override
    public void registerRecipeComponents(RecipeComponentFactoryRegistryEvent event) {
        event.register("xlvergilbaubles:altar_result", AltarResultComponent.INSTANCE);
    }
}
