package com.xlxyvergil.xlvergilbaubles.compat.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import dev.latvian.mods.kubejs.plugin.builtin.wrapper.ItemWrapper;
import dev.latvian.mods.kubejs.recipe.RecipeScriptContext;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponentType;
import dev.latvian.mods.kubejs.recipe.component.UniqueIdBuilder;
import dev.latvian.mods.rhino.type.TypeInfo;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * 祭坛产物（result）的 KubeJS 7 配方组件：静态 ItemStack 与 copy_target 动态产物双形态。
 *
 * <p><b>为什么不能继续用内置 {@code ItemStackComponent.ITEM_STACK}</b>：它只能表达静态
 * {@code {"id":..,"count":..}}，写不出 {@link AltarRecipe#COPY_TARGET_TYPE} 的动态分支
 * （{@code {"type":"xlvergilbaubles:copy_target","count":..,"components":..}}）。</p>
 *
 * <p><b>值模型</b>：组件的 Java 值就是一个 {@link ItemStack} ——</p>
 * <ul>
 *   <li><b>静态</b>：真实产物栈，JSON 回写走原版 {@link ItemStack#CODEC}，与旧 schema 完全一致；</li>
 *   <li><b>动态</b>：与 {@code AltarRecipe.Serializer#fromJson} 相同的占位壳
 *       （BARRIER + count + 作者显式组件），另用 {@link #COPY_TARGETS} 按对象身份登记
 *       「这个壳是 copy_target」。回写时据登记表走 type 分支。<b>不能</b>拿「物品是不是
 *       BARRIER」当判据 —— 玩家真拿屏障当静态产物时必须照常写 {@code id}。</li>
 * </ul>
 *
 * <p>脚本写法（静态三种照旧兼容，动态是新增的对象形态）：</p>
 * <pre>
 *   'xlvergilbaubles:aponia'                                       // 物品 id 字符串
 *   Item.of('minecraft:diamond_sword', 1)                          // Item.of(...) → ItemStack
 *   { id: 'minecraft:diamond', count: 2 }                          // 原版 ItemStack 对象
 *   { copy_target: true }                                          // 动态产物，count 默认 1
 *   { copy_target: true, count: 2,
 *     components: { 'minecraft:enchantments': { levels: { 'minecraft:sharpness': 5 } } } }
 * </pre>
 *
 * <p>{@code components} 的解析复用 {@link AltarRecipe#parseCopyTargetComponents}
 * （{@code DataComponentPatch.CODEC}），与数据包 JSON 是同一条路径，不另造附魔解析。
 * copy_target 必须搭配 target 的守卫不在本组件重复 —— 构造 {@link AltarRecipe} 时统一拒绝。</p>
 */
public final class AltarResultComponent implements RecipeComponent<ItemStack> {

    /** 组件类型 id，注册到 KubeJS 的 {@code kubejs:recipe_component} 表里。 */
    public static final ResourceLocation TYPE_ID =
            ResourceLocation.fromNamespaceAndPath("xlvergilbaubles", "altar_result");

    /** 单例类型（函数版 unit，把 type 传给组件，与 {@link ItemReqComponent} 同一套写法）。 */
    public static final RecipeComponentType<ItemStack> TYPE =
            RecipeComponentType.unit(TYPE_ID, AltarResultComponent::new);

    /**
     * copy_target 占位壳的身份登记表：<b>弱引用键 + 对象身份比较</b>。
     *
     * <p>KubeJS 的组件实例可能不止一个（unit 缓存 / schema 重建），而 wrap 与 writeToJson
     * 未必落在同一实例上，所以登记表必须是<b>类级静态</b>。</p>
     *
     * <p>为什么手写而不用 WeakHashMap / IdentityHashMap：前者按 equals 比键 ——
     * ItemStack.equals 比内容，两个内容相同的壳（一个动态、一个静态屏障产物）会互相
     * 污染；后者按身份但强引用，配方被丢弃后壳永不释放。这里用「弱引用 + ==」自建小表，
     * 每次访问顺手清掉已被 GC 的条目；配方存活性由 KubeJS 的配方列表保证，壳被列表
     * 引用期间弱引用不会失效。</p>
     */
    private static final java.util.List<java.lang.ref.WeakReference<ItemStack>> COPY_TARGETS =
            new java.util.ArrayList<>();

    /** 该栈是否登记为 copy_target 占位壳（按对象身份判定）。 */
    private static boolean isCopyTargetShell(ItemStack stack) {
        synchronized (COPY_TARGETS) {
            boolean found = false;
            for (java.util.Iterator<java.lang.ref.WeakReference<ItemStack>> it = COPY_TARGETS.iterator(); it.hasNext(); ) {
                ItemStack ref = it.next().get();
                if (ref == null) {
                    it.remove();
                } else if (ref == stack) {
                    found = true;
                }
            }
            return found;
        }
    }

    private static void markCopyTarget(ItemStack shell) {
        synchronized (COPY_TARGETS) {
            COPY_TARGETS.add(new java.lang.ref.WeakReference<>(shell));
        }
    }

    private final RecipeComponentType<?> type;

    private AltarResultComponent(RecipeComponentType<?> type) {
        this.type = type;
    }

    @Override
    public RecipeComponentType<?> type() {
        return type;
    }

    /**
     * JSON ↔ 产物栈。读写都按「有没有 type 字段」分流，与 {@code fromJson} 完全对齐：
     * 动态走 {@link #writeCopyTargetJson} / 占位壳构造，静态走原版 {@link ItemStack#CODEC}。
     *
     * <p>编码用 {@code DynamicOps} 版 {@code encodeStart}：KubeJS 默认 writeToJson 传的是
     * 带注册表访问的 RegistryOps，附魔等含注册表引用的组件靠它才能正确序列化。</p>
     */
    private static final Codec<ItemStack> CODEC = new Codec<>() {
        @Override
        public <T> DataResult<T> encode(ItemStack input, DynamicOps<T> ops, T prefix) {
            if (isCopyTargetShell(input)) {
                // mapBuilder().add(key, value) + build(prefix)：RecordBuilder 的实证 API
                // （javap DFU 6.0.8）。不用 mergeToMap —— 编译类路径上的 DFU 没有 (T,T) 重载。
                com.mojang.serialization.RecordBuilder<T> builder = ops.mapBuilder();
                writeCopyTargetJson(input, ops, builder);
                return builder.build(prefix);
            }
            return ItemStack.CODEC.encode(input, ops, prefix);
        }

        @Override
        public <T> DataResult<com.mojang.datafixers.util.Pair<ItemStack, T>> decode(
                DynamicOps<T> ops, T input) {
            // 先转成 Gson 树看形态：祭坛 result 有「静态对象 / type 对象」两种合法写法，
            // 码表组合器表达不了，与 ItemReqComponent 的 PASSTHROUGH 思路一致。
            JsonElement json;
            try {
                json = ops.convertTo(JsonOps.INSTANCE, input);
            } catch (RuntimeException e) {
                return DataResult.error(() -> "祭坛产物的 JSON 无法读取: " + e.getMessage());
            }
            if (!json.isJsonObject()) {
                return DataResult.error(() -> "祭坛产物必须是对象（静态 {id,count} 或 {copy_target:true,...}）: " + json);
            }
            JsonObject obj = json.getAsJsonObject();
            try {
                if (obj.has("type")) {
                    String type = obj.get("type").getAsString();
                    if (!AltarRecipe.COPY_TARGET_TYPE.equals(type)) {
                        return DataResult.error(() ->
                                "祭坛产物 result.type 只支持 " + AltarRecipe.COPY_TARGET_TYPE + ": " + type);
                    }
                    if (obj.has("id")) {
                        return DataResult.error(() -> "copy_target 产物不允许再写 id（物品由目标槽决定）: " + obj);
                    }
                    int count = obj.has("count") ? obj.get("count").getAsInt() : 1;
                    if (count < 1) {
                        return DataResult.error(() -> "copy_target 产物的 count 必须 ≥ 1: " + count);
                    }
                    DataComponentPatch patch = AltarRecipe.parseCopyTargetComponents(obj.get("components"), ops);
                    ItemStack shell = new ItemStack(Items.BARRIER, count);
                    shell.applyComponents(patch);
                    markCopyTarget(shell);
                    return DataResult.success(com.mojang.datafixers.util.Pair.of(shell, ops.empty()));
                }
            } catch (RuntimeException e) {
                return DataResult.error(e::getMessage);
            }
            // 静态：原版 ItemStack.CODEC 原样解析（保留 ops 的注册表访问与剩余字段语义）。
            return ItemStack.CODEC.decode(ops, input);
        }
    };

    @Override
    public Codec<ItemStack> codec() {
        return CODEC;
    }

    @Override
    public TypeInfo typeInfo() {
        // 对外仍是 ItemStack：脚本函数签名、IDE 提示与旧 schema 保持一致。
        return TypeInfo.of(ItemStack.class);
    }

    /**
     * 把脚本给的值转成产物栈。
     *
     * <p>对象先看 {@code copy_target} 标记（Rhino 的 JS 对象不是 java.util.Map，
     * 必须经 {@code cx.optionalMapOf} 取）；其余一律交给 KubeJS 内置的
     * {@link ItemWrapper#wrapResult}（字符串 / Item.of / {id,count,components} 对象），
     * 静态行为与旧的 {@code ItemStackComponent.ITEM_STACK} 完全同源。</p>
     */
    @Override
    public ItemStack wrap(RecipeScriptContext recipeCx, @Nullable Object from) {
        if (from == null) {
            throw new IllegalArgumentException("祭坛产物不能为空：写物品 id、Item.of(...) 或 {copy_target:true,...}");
        }
        if (from instanceof ItemStack stack) {
            if (stack.isEmpty()) {
                throw new IllegalArgumentException("祭坛产物不能是空栈");
            }
            return stack;
        }
        Map<String, Object> map = recipeCx.cx().optionalMapOf(from);
        if (map != null && map.containsKey("copy_target")) {
            if (!truthy(map.get("copy_target"))) {
                throw new IllegalArgumentException("copy_target 只能是 true");
            }
            return ofCopyTarget(recipeCx, map);
        }
        DataResult<ItemStack> result = ItemWrapper.wrapResult(recipeCx.cx(), from);
        ItemStack stack = result.result().orElseThrow(() -> new IllegalArgumentException(
                "无法把 " + from + " 解析成祭坛产物：支持物品 id、Item.of(...)、{id,count,components} "
                        + "或 {copy_target:true, count?, components?}"));
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("祭坛产物不能是空栈");
        }
        return stack;
    }

    /**
     * {@code copy_target} 键的判定：值为 true（或字符串 "true"，方便 JSON 直拷）才算动态标记；
     * false / 其它值一律报中文错误 —— 静默当静态处理会把拼错的对象喂给 ItemStack.CODEC，
     * 报出来的英文缺 id 错误让人摸不着头脑。
     */
    private static boolean truthy(@Nullable Object value) {
        if (value instanceof Boolean b) {
            if (!b) {
                throw new IllegalArgumentException("copy_target 只能是 true：静态产物请直接写物品 id 或 Item.of(...)");
            }
            return true;
        }
        if (value instanceof CharSequence s && "true".contentEquals(s)) {
            return true;
        }
        throw new IllegalArgumentException("copy_target 只能是 true，收到: " + value);
    }

    /** {@code {copy_target:true, count?, components?}} → 占位壳（与 fromJson 的动态分支同构）。 */
    private static ItemStack ofCopyTarget(RecipeScriptContext recipeCx, Map<String, Object> map) {
        if (map.containsKey("id") || map.containsKey("item")) {
            throw new IllegalArgumentException("copy_target 产物不允许再写 id/item（物品由目标槽决定）");
        }
        int count = 1;
        Object rawCount = map.get("count");
        if (rawCount != null) {
            if (!(rawCount instanceof Number number)) {
                throw new IllegalArgumentException("copy_target 产物的 count 必须是数字: " + rawCount);
            }
            count = number.intValue();
            if (count < 1) {
                throw new IllegalArgumentException("copy_target 产物的 count 必须 ≥ 1: " + count);
            }
        }
        DataComponentPatch patch = DataComponentPatch.EMPTY;
        Object rawComponents = map.get("components");
        if (rawComponents != null) {
            // 组件对象先经 Rhino 转成 Java Map，再用 KubeJS 的注册表 ops（recipeCx.ops().java()）
            // 解析 —— 附魔等 holder 引用需要注册表上下文，裸 JsonOps 会解析失败。
            Map<String, Object> componentMap = recipeCx.cx().optionalMapOf(rawComponents);
            if (componentMap == null) {
                throw new IllegalArgumentException("copy_target 产物的 components 必须是对象: " + rawComponents);
            }
            DynamicOps<Object> registryOps = recipeCx.ops().java();
            JsonElement json = new Dynamic<>(registryOps, componentMap).convert(JsonOps.INSTANCE).getValue();
            patch = AltarRecipe.parseCopyTargetComponents(json, registryOps);
        }
        // 占位壳与 fromJson 完全一致：BARRIER 占位（AIR 会判空丢组件），组装/展示时被目标物替换。
        ItemStack shell = new ItemStack(Items.BARRIER, count);
        shell.applyComponents(patch);
        markCopyTarget(shell);
        return shell;
    }

    /**
     * copy_target 占位壳 → {@code {"type":..,"count":..,"components":..}}，逐键写进 builder。
     *
     * <p>components 用 {@link ItemStack#getComponentsPatch()}（只含显式声明/移除的条目，
     * 不会把 BARRIER 的默认组件混进去），经传入 ops 编码以保留注册表引用；
     * {@code add(String, DataResult)} 让编码错误自然并入 build 的 DataResult，不抛异常。</p>
     */
    private static <T> void writeCopyTargetJson(ItemStack shell, DynamicOps<T> ops,
                                                com.mojang.serialization.RecordBuilder<T> builder) {
        builder.add("type", ops.createString(AltarRecipe.COPY_TARGET_TYPE));
        if (shell.getCount() != 1) {
            builder.add("count", ops.createNumeric(shell.getCount()));
        }
        DataComponentPatch patch = shell.getComponentsPatch();
        if (!patch.isEmpty()) {
            builder.add("components", DataComponentPatch.CODEC.encodeStart(ops, patch));
        }
    }

    @Override
    public boolean isEmpty(ItemStack value) {
        return value.isEmpty();
    }

    /** 配方唯一 id：静态用物品 id；动态用 copy_target 标记（同类配方靠材料区分）。 */
    @Override
    public void buildUniqueId(UniqueIdBuilder builder, ItemStack value) {
        if (isCopyTargetShell(value)) {
            builder.append(ResourceLocation.fromNamespaceAndPath("xlvergilbaubles", "copy_target"));
        } else {
            builder.append(BuiltInRegistries.ITEM.getKey(value.getItem()));
        }
    }

    @Override
    public String toString() {
        return "xlvergilbaubles:altar_result";
    }
}