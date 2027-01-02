package com.xlxyvergil.xlvergilbaubles.compat.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.item.OutputItem;
import dev.latvian.mods.kubejs.recipe.ItemMatch;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.ReplacementMatch;
import dev.latvian.mods.kubejs.recipe.component.ComponentRole;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

/**
 * 祭坛产物（{@link AltarResult}）的 KubeJS 配方组件 —— 照 {@link ItemReqComponent} 的形态做。
 *
 * <p>脚本里两类写法都支持：</p>
 * <pre>
 *   // ① 静态产物（与旧脚本完全一致）
 *   Item.of('xlvergilbaubles:aponia', '{xlvlib_variant:"xlvergilbaubles:aponia"}')
 *   'minecraft:diamond'
 *
 *   // ② copy_target 动态产物：产出 = 投入的目标物本身，只叠加显式 NBT
 *   { copy_target: true }
 *   { copy_target: true, count: 1, nbt: '{Enchantments:[{id:"minecraft:sharpness",lvl:5s}]}' }
 * </pre>
 *
 * <p>回写 JSON：静态走 KubeJS 原生 {@code RecipeJS#writeOutputItem}（{item,count,nbt}），
 * 动态写 {@code {"type":"xlvergilbaubles:copy_target", count?, nbt?}}，
 * 与 {@code AltarRecipe.Serializer#fromJson} 的动态分支逐键对齐。</p>
 *
 * <p>「copy_target 却没有 target」不在这里拦：target 是另一个键，读取顺序不保证，
 * 统一由 {@code AltarRecipe} 构造器守卫在配方真正实例化时中文报错。</p>
 */
public final class AltarResultComponent implements RecipeComponent<AltarResult> {

    public static final AltarResultComponent INSTANCE = new AltarResultComponent();

    private AltarResultComponent() {
    }

    @Override
    public Class<?> componentClass() {
        return AltarResult.class;
    }

    @Override
    public String componentType() {
        return "xlvergilbaubles:altar_result";
    }

    @Override
    public ComponentRole role() {
        return ComponentRole.OUTPUT;
    }

    @Override
    public JsonElement write(RecipeJS recipe, AltarResult value) {
        if (!value.copyTarget()) {
            // 静态：原样走 KubeJS 的输出写法（含 chance/rolls 等既有语义），行为不变。
            return recipe.writeOutputItem(value.output());
        }
        JsonObject json = new JsonObject();
        json.addProperty("type", AltarResult.COPY_TARGET_TYPE);
        if (value.count() != 1) {
            json.addProperty("count", value.count());
        }
        if (value.nbt() != null) {
            json.addProperty("nbt", value.nbt().toString());
        }
        return json;
    }

    @Override
    public AltarResult read(RecipeJS recipe, Object from) {
        if (from instanceof AltarResult result) {
            return result;
        }
        // KubeJS 加载已有数据包配方时把 result 原样丢进来（Gson JsonObject）：
        // 动态分支按 type 识别；静态分支复用 KubeJS 的 OutputItem 解析，两条路径不走偏。
        if (from instanceof JsonObject json) {
            if (isCopyTargetType(json.get("type"))) {
                return readCopyTarget(json);
            }
            return AltarResult.ofStatic(recipe.readOutputItem(json));
        }
        if (from instanceof Map<?, ?> map) {
            if (isCopyTargetFlag(map.get("copy_target"))) {
                return readCopyTargetMap(map);
            }
            // 普通对象（{item:..., count:...} 等）交给 KubeJS 原生解析。
            return AltarResult.ofStatic(recipe.readOutputItem(from));
        }
        if (from instanceof OutputItem out) {
            return AltarResult.ofStatic(out);
        }
        if (from instanceof ItemStack stack) {
            return AltarResult.ofStatic(OutputItem.of(stack));
        }
        if (from instanceof CharSequence text) {
            return AltarResult.ofStatic(recipe.readOutputItem(text.toString()));
        }
        throw new IllegalArgumentException(
                "无法把 " + from + " 解析成祭坛产物：支持 Item.of(...)、物品 id 字符串，或 {copy_target:true, count?, nbt?} 对象");
    }

    /** replace/remove 输出时按物品匹配：静态看产物栈，动态没有固定物品、永不命中。 */
    @Override
    public boolean isOutput(RecipeJS recipe, AltarResult value, ReplacementMatch match) {
        return !value.copyTarget()
                && match instanceof ItemMatch itemMatch
                && itemMatch.contains(value.output().item);
    }

    /** 空值检查：静态空产物直接中文报错（动态形态永远合法）。 */
    @Override
    public String checkEmpty(dev.latvian.mods.kubejs.recipe.RecipeKey<AltarResult> key, AltarResult value) {
        if (!value.copyTarget() && value.output().isEmpty()) {
            return "祭坛配方的 " + key.name + " 不能是空物品";
        }
        return "";
    }

    private static boolean isCopyTargetType(JsonElement type) {
        return type != null && type.isJsonPrimitive()
                && AltarResult.COPY_TARGET_TYPE.equals(type.getAsString());
    }

    private static boolean isCopyTargetFlag(Object flag) {
        // JS 里 true 到 Java 可能是 Boolean，也可能是 "true" 字符串；从严只认这两种真值。
        return Boolean.TRUE.equals(flag) || "true".equals(String.valueOf(flag));
    }

    /** 数据包 JSON 形态：{"type":"xlvergilbaubles:copy_target", count?, nbt?}。 */
    private static AltarResult readCopyTarget(JsonObject json) {
        int count = json.has("count") ? json.get("count").getAsInt() : 1;
        CompoundTag nbt = json.has("nbt") ? parseNbt(json.get("nbt").getAsString()) : null;
        return AltarResult.ofCopyTarget(count, nbt);
    }

    /** 脚本对象形态：{copy_target:true, count?, nbt?}。 */
    private static AltarResult readCopyTargetMap(Map<?, ?> map) {
        int count = 1;
        Object rawCount = map.get("count");
        if (rawCount != null) {
            if (!(rawCount instanceof Number number)) {
                throw new IllegalArgumentException("copy_target 的 count 必须是数字：" + rawCount);
            }
            count = number.intValue();
        }
        CompoundTag nbt = null;
        Object rawNbt = map.get("nbt");
        if (rawNbt != null && !rawNbt.toString().isBlank()) {
            nbt = parseNbt(rawNbt.toString());
        }
        return AltarResult.ofCopyTarget(count, nbt);
    }

    /** NBT 解析复用 AltarRecipe 同一条 TagParser.parseTag 路径，报错中文。 */
    private static CompoundTag parseNbt(String snbt) {
        try {
            return TagParser.parseTag(snbt);
        } catch (Exception e) {
            throw new IllegalArgumentException("祭坛产物的 nbt 写法有误：" + snbt, e);
        }
    }
}