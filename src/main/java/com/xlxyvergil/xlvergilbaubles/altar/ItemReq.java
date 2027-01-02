package com.xlxyvergil.xlvergilbaubles.altar;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.event.XlEventWitness;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一条材料/目标物的要求：<b>指定物品或物品标签 + 指定 NBT 子集 / 数值下限</b>。
 *
 * <p><b>标签匹配</b>：{@code item} 与 {@code tag} 二选一（同时写会在解析期报错）。
 * 写 {@code tag} 时，栈的物品落在该标签成员集合里就算物品层命中；{@code nbt} /
 * {@code nbt_min} 照常叠加 —— 标签命中 <b>且</b> NBT 条件满足才算匹配。
 * 标签未绑定或为空集时物品层恒不命中（{@code Holder.Reference} 的标签集默认空集，
 * 不会抛异常），因此这里不在解析期强校验标签存在性：成就配置可能在标签绑定前加载。</p>
 *
 * <p>为什么不用原版 {@code Ingredient}：T1/T2/T3 是同一个物品 id，靠 {@code xlvlib_variant}
 * 区分。原版 {@code forge:nbt} 走 {@code NbtUtils.compareNbt(required, actual, true)}，
 * 那个 {@code true} 是 Fuzzy 模式，<b>先比键的数量</b>，数量不等直接 false。改装件一旦绑定，
 * 根标签多出 {@code IsBound} / {@code BoundPlayer} / {@code BoundPlayerName} 三个键，
 * 配方里的单键 NBT 立刻失效，表现为「没绑定的能匹配、绑定后就不认了」。</p>
 *
 * <p>这里改成<b>子集匹配</b>：配方要求的每个键都必须存在且值相等，多余键不管。绑定与否、
 * 有没有附魔、带不带计数，都不影响身份判定。</p>
 *
 * <p>{@code nbt_min} 是并列的<b>数值下限</b>：键必须存在、必须是数字、实际值 ≥ 要求值。
 * 典型用途是事件改装件：「至少 64 次击杀」。它与 {@code nbt} 同时存在时两者都要满足。</p>
 *
 * <p>JSON 写法：</p>
 * <pre>
 *   "minecraft:diamond"                                    // 只要求物品
 *   {"item": "minecraft:diamond"}                          // 同上
 *   "#minecraft:swords"                                    // 只要求标签（字符串简写）
 *   {"tag": "minecraft:swords"}                            // 同上
 *   {"tag": "minecraft:swords", "nbt": "{RepairCost:0}"}   // 标签 + NBT 叠加
 *   {"item": "xlvergilbaubles:kalpas", "nbt": "{xlvlib_variant:\"kalpas\"}"}
 *   {"item": "xlvergilbaubles:event_charm",
 *    "nbt": "{xlvlib_variant:\"event_kill\"}", "nbt_min": {"event_count": 64}}
 * </pre>
 *
 * <p><b>1.21.1 改写点</b>：{@code ForgeRegistries.ITEMS} → {@code BuiltInRegistries.ITEM}；
 * {@code ItemStack#getTag/setTag} 已删除 → 统一走 xlvlib 的
 * {@link ItemNbtHelper#getTag}/{@link ItemNbtHelper#updateTag}（1.20.5 起自定义 NBT 落在
 * {@code minecraft:custom_data} 组件里）。</p>
 */
public record ItemReq(@Nullable Item item, @Nullable TagKey<Item> tag,
                      @Nullable CompoundTag nbt, @Nullable Map<String, Integer> nbtMin) {

    /**
     * 需要「忽略命名空间」比较的键：变体 id 与系列 id。
     *
     * <p><b>为什么必须特殊对待</b>：配方 JSON 里写的是裸路径 {@code aomie}，而
     * {@code ItemVariantStacks.of(host, definition.id().toString())} 写进 NBT 的是全 id
     * {@code xlvergilbaubles:aomie}。{@code StringTag.equals} 逐字符比较，两者永远不等 ——
     * 表现为「物品 id 完全正确、配方却一个都不匹配」。</p>
     */
    private static final java.util.Set<String> VARIANT_KEYS =
            java.util.Set.of("xlvlib_variant", "xlvlib_series");

    /**
     * 规范化约束：{@code item} 与 {@code tag} 必须恰好指定一个；
     * 空 map 视为「没有下限要求」，统一归一成 null，避免下游到处判空。
     */
    public ItemReq {
        if ((item == null) == (tag == null)) {
            throw new IllegalArgumentException("ItemReq 必须且只能指定 item 或 tag 之一");
        }
        if (nbtMin != null) {
            nbtMin = nbtMin.isEmpty() ? null : Map.copyOf(nbtMin);
        }
    }

    /** 单物品写法的便捷构造器（标签为 null），保持既有调用点不变。 */
    public ItemReq(Item item, @Nullable CompoundTag nbt, @Nullable Map<String, Integer> nbtMin) {
        this(item, null, nbt, nbtMin);
    }

    /**
     * 两个变体 id 是否指向同一变体：裸路径按本模组命名空间补全后再比。
     */
    private static boolean variantIdEquals(Tag want, Tag have) {
        if (!(want instanceof net.minecraft.nbt.StringTag w)
                || !(have instanceof net.minecraft.nbt.StringTag h)) {
            return want.equals(have);
        }
        return qualifyVariantId(w.getAsString()).equals(qualifyVariantId(h.getAsString()));
    }

    private static String qualifyVariantId(String id) {
        return id.indexOf(':') >= 0 ? id : com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles.MODID + ":" + id;
    }

    /**
     * 造一个示例 stack：物品 + 配方要求的 NBT。
     *
     * <p>JEI 显示用：原版 {@code Ingredient} 表达不了 NBT 子集匹配，只能塞一个带完整 NBT 的
     * 示例栈；玩家从 JEI 拖出来的就是这个带变体的 stack，能直接放进祭坛。{@code nbt_min}
     * 的键按「刚好达标」写成 int，拖出来的示例栈同样能直接用。</p>
     *
     * <p>标签要求取 {@link #displayItem()}（首个成员）做示例；要轮播全部成员用
     * {@link #exampleStacks()}。</p>
     */
    public ItemStack exampleStack() {
        return com.xlxyvergil.xlvergilbaubles.variant.VariantDisplay.displayStack(displayItem(), requiredTag());
    }

    /**
     * 全部示例栈：单物品要求只有一个；标签要求为<b>每个成员</b>各造一个带要求 NBT 的示例栈，
     * JEI 塞进 {@code Ingredient.of(ItemStack...)} 后自动轮播。标签未绑定/为空时返回空数组。
     */
    public ItemStack[] exampleStacks() {
        if (tag == null) {
            return new ItemStack[]{exampleStack()};
        }
        CompoundTag required = requiredTag();
        List<ItemStack> stacks = new ArrayList<>();
        for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            stacks.add(com.xlxyvergil.xlvergilbaubles.variant.VariantDisplay.displayStack(holder.value(), required));
        }
        return stacks.toArray(ItemStack[]::new);
    }

    /** 配方要求的 NBT（nbt 子集 + nbt_min 按「刚好达标」取值）；没有任何要求时为 null。 */
    @Nullable
    private CompoundTag requiredTag() {
        CompoundTag tag = nbt == null ? null : nbt.copy();
        if (nbtMin != null && !nbtMin.isEmpty()) {
            if (tag == null) {
                tag = new CompoundTag();
            }
            for (Map.Entry<String, Integer> entry : nbtMin.entrySet()) {
                tag.putInt(entry.getKey(), entry.getValue());
            }
        }
        return tag;
    }

    /**
     * 展示用物品：单物品要求就是它自己；标签要求取首个成员。
     * 标签未绑定/为空时退回 {@code minecraft:barrier} 占位（只用于展示，不参与匹配）。
     */
    public Item displayItem() {
        if (item != null) {
            return item;
        }
        for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            return holder.value();
        }
        return Items.BARRIER;
    }

    /**
     * 物品层匹配（不看 NBT）：标签要求判成员资格，单物品要求判物品相等。
     * 诊断里「同物品但数据不符」的第二遍扫描用它。
     */
    public boolean testItem(ItemStack stack) {
        return tag != null ? stack.is(tag) : stack.is(item);
    }

    /**
     * 转成原版 {@code Ingredient}（只表达物品/标签这一层，NBT 条件表达不了）。
     * 供 {@code AltarRecipe#getIngredients} 这类原版接口使用。
     */
    public Ingredient toItemIngredient() {
        return tag != null ? Ingredient.of(tag) : Ingredient.of(item);
    }

    public boolean test(ItemStack stack) {
        if (stack.isEmpty() || !testItem(stack)) {
            return false;
        }
        CompoundTag actual = ItemNbtHelper.getTag(stack);
        if (nbt != null && !nbt.isEmpty() && !nbtMatches(actual, nbt)) {
            return false;
        }
        return nbtMin == null || nbtMin.isEmpty() || nbtAtLeast(actual, nbtMin);
    }

    /**
     * {@code nbt} 的整体匹配：{@code eventCond} 按「出厂限定是否满足门槛」判定，其余键仍是子集。
     *
     * <p>{@code eventCond} 是商店造货时写入的出厂限定，配方写的是门槛
     * （距离 ≥100、高度 ≥200、目标亡灵类），所以不能按等值比；
     * 判定交给 {@link XlEventWitness#satisfies}。配方没写 {@code eventCond} 时照旧子集匹配。</p>
     */
    public static boolean nbtMatches(@Nullable CompoundTag actual, CompoundTag required) {
        if (required.isEmpty()) {
            return true;
        }
        if (actual == null) {
            return false;
        }
        if (required.contains(XlEventWitness.TAG_EVENT_COND, Tag.TAG_COMPOUND)) {
            CompoundTag requiredCond = required.getCompound(XlEventWitness.TAG_EVENT_COND);
            CompoundTag haveCond = actual.getCompound(XlEventWitness.TAG_EVENT_COND);
            if (haveCond.isEmpty() || !XlEventWitness.satisfies(requiredCond, haveCond)) {
                return false;
            }
            CompoundTag rest = required.copy();
            rest.remove(XlEventWitness.TAG_EVENT_COND);
            return nbtSubset(actual, rest);
        }
        return nbtSubset(actual, required);
    }

    /**
     * {@code actual} 的每个 {@code nbt_min} 键都存在、都是数字、且实际值 ≥ 要求值。
     *
     * <p>键缺失或类型不是数字一律判失败（不猜、不放行）：阈值只对数字键有意义，
     * 这里也不做 {@code xlvlib_variant} 那套命名空间归一化。</p>
     */
    public static boolean nbtAtLeast(@Nullable CompoundTag actual, Map<String, Integer> required) {
        if (required.isEmpty()) {
            return true;
        }
        if (actual == null) {
            return false;
        }
        for (Map.Entry<String, Integer> entry : required.entrySet()) {
            Tag have = actual.get(entry.getKey());
            double value = numericValue(have);
            if (Double.isNaN(value) || value < entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    /** 数字标签 → double；非数字/缺失返回 NaN。 */
    /** 数值标签取值；非数字返回 {@code 0}。 */
    public static double numericValue(@Nullable Tag tag) {
        if (tag instanceof ByteTag t) {
            return t.getAsByte();
        }
        if (tag instanceof ShortTag t) {
            return t.getAsShort();
        }
        if (tag instanceof IntTag t) {
            return t.getAsInt();
        }
        if (tag instanceof LongTag t) {
            return t.getAsLong();
        }
        if (tag instanceof FloatTag t) {
            return t.getAsFloat();
        }
        if (tag instanceof DoubleTag t) {
            return t.getAsDouble();
        }
        return Double.NaN;
    }

    /**
     * {@code required} 是 {@code actual} 的子集吗。
     *
     * <p>CompoundTag 逐键递归，ListTag 按长度 + 逐元素比较，其余类型直接 {@code equals}；
     * 不比对类型名，{@code Tag.equals} 已包含类型判断。</p>
     */
    public static boolean nbtSubset(@Nullable CompoundTag actual, CompoundTag required) {
        if (required.isEmpty()) {
            return true;
        }
        if (actual == null) {
            return false;
        }
        for (String key : required.getAllKeys()) {
            Tag want = required.get(key);
            Tag have = actual.get(key);
            if (have == null) {
                return false;
            }
            if (want instanceof CompoundTag wantCompound) {
                if (!(have instanceof CompoundTag haveCompound)
                        || !nbtSubset(haveCompound, wantCompound)) {
                    return false;
                }
            } else if (want instanceof ListTag wantList) {
                if (!(have instanceof ListTag haveList) || !listEquals(haveList, wantList)) {
                    return false;
                }
            } else if (VARIANT_KEYS.contains(key)) {
                // 变体 id 允许裸路径与全 id 两种写法：aomie == xlvergilbaubles:aomie。
                // 数据包里写的是裸路径，而栈上的 NBT 可能是全 id，逐字符比较会漏配。
                if (!variantIdEquals(want, have)) {
                    return false;
                }
            } else if (!want.equals(have)) {
                return false;
            }
        }
        return true;
    }

    private static boolean listEquals(ListTag a, ListTag b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            Tag x = a.get(i);
            Tag y = b.get(i);
            if (x instanceof CompoundTag xc && y instanceof CompoundTag yc) {
                if (!nbtSubset(xc, yc)) {
                    return false;
                }
            } else if (!x.equals(y)) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- 诊断展示

    /**
     * 给玩家看的「这条要求是什么」摘要，例如 {@code xlvlib_variant=event_mine, event_count≥100}。
     * 没有额外要求时返回空串。
     */
    public String requirementSummary() {
        StringBuilder sb = new StringBuilder();
        if (tag != null) {
            appendSummary(sb, "#" + tag.location());
        }
        if (nbt != null) {
            for (String key : nbt.getAllKeys()) {
                appendSummary(sb, key + "=" + nbt.get(key).getAsString());
            }
        }
        if (nbtMin != null) {
            for (Map.Entry<String, Integer> entry : nbtMin.entrySet()) {
                appendSummary(sb, entry.getKey() + "≥" + entry.getValue());
            }
        }
        return sb.toString();
    }

    /**
     * 同一个 stack 上相关键的实际值，键集合与 {@link #requirementSummary()} 一致；缺键显示 {@code ?}。
     */
    public String actualSummary(ItemStack stack) {
        CompoundTag actual = ItemNbtHelper.getTag(stack);
        StringBuilder sb = new StringBuilder();
        if (tag != null) {
            appendSummary(sb, "#" + tag.location());
        }
        if (nbt != null) {
            for (String key : nbt.getAllKeys()) {
                appendSummary(sb, key + "=" + actualValue(actual, key));
            }
        }
        if (nbtMin != null) {
            for (Map.Entry<String, Integer> entry : nbtMin.entrySet()) {
                appendSummary(sb, entry.getKey() + "=" + actualValue(actual, entry.getKey()));
            }
        }
        return sb.toString();
    }

    private static String actualValue(@Nullable CompoundTag actual, String key) {
        if (actual == null) {
            return "?";
        }
        Tag have = actual.get(key);
        return have == null ? "?" : have.getAsString();
    }

    private static void appendSummary(StringBuilder sb, String part) {
        if (sb.length() > 0) {
            sb.append(", ");
        }
        sb.append(part);
    }

    // ---------------------------------------------------------------- 人类可读描述

    /**
     * 给玩家看的「这条要求是什么」，用游戏内名称而不是原始 SNBT：
     * 变体名、枪械/目标/维度/距离/高度/生命/效果等条件，以及计数下限。
     */
    public Component requirementComponent() {
        MutableComponent title = titleComponent(nbt == null ? null : nbt.getString("xlvlib_variant"));
        MutableComponent details = Component.empty();
        if (tag != null) {
            appendPart(details, tagComponent());
        }
        if (nbt != null) {
            CompoundTag cond = nbt.getCompound(XlEventWitness.TAG_EVENT_COND);
            if (!cond.isEmpty()) {
                appendPart(details, XlEventWitness.describe(cond));
            }
            appendRawKeys(details, nbt);
        }
        if (nbtMin != null) {
            for (Map.Entry<String, Integer> entry : nbtMin.entrySet()) {
                if ("event_count".equals(entry.getKey())) {
                    appendPart(details, Component.translatable(
                            "message.xlvergilbaubles.altar.req_count", entry.getValue()));
                } else {
                    appendPart(details, Component.literal(entry.getKey() + "≥" + entry.getValue()));
                }
            }
        }
        return wrap(title, details);
    }

    /** 同一个 stack 实际带的东西（变体名、出厂限定、当前计数）。 */
    public Component actualComponent(ItemStack stack) {
        CompoundTag actual = ItemNbtHelper.getTag(stack);
        MutableComponent title = titleComponent(actual.getString("xlvlib_variant"));
        MutableComponent details = Component.empty();
        if (tag != null) {
            appendPart(details, tagComponent());
        }
        CompoundTag cond = actual.getCompound(XlEventWitness.TAG_EVENT_COND);
        if (!actual.getString("xlvlib_variant").isBlank()) {
            appendPart(details, cond.isEmpty()
                    ? Component.translatable("message.xlvergilbaubles.altar.no_limit")
                    : XlEventWitness.describe(cond));
        }
        if (nbt != null) {
            for (String key : new java.util.TreeSet<>(nbt.getAllKeys())) {
                if (isIdentityKey(key)) {
                    continue;
                }
                appendPart(details, Component.literal(key + "=" + actualValue(actual, key)));
            }
        }
        if (nbtMin != null && nbtMin.containsKey("event_count")) {
            appendPart(details, Component.translatable(
                    "message.xlvergilbaubles.altar.have_count", actual.getInt("event_count")));
        }
        return wrap(title, details);
    }

    /** xlvlib_variant/xlvlib_series 是「这是哪个分体道具」的身份键，eventCond 已单独翻译成文字。 */
    private static boolean isIdentityKey(String key) {
        return "xlvlib_variant".equals(key) || "xlvlib_series".equals(key)
                || XlEventWitness.TAG_EVENT_COND.equals(key);
    }

    /** 普通物品（不是我们的分体道具）带的 NBT：只列配方用到的键，不打印整段 SNBT。 */
    private static void appendRawKeys(MutableComponent out, CompoundTag tag) {
        for (String key : new java.util.TreeSet<>(tag.getAllKeys())) {
            if (isIdentityKey(key)) {
                continue;
            }
            Tag value = tag.get(key);
            appendPart(out, Component.literal(key + "=" + (value == null ? "?" : value.getAsString())));
        }
    }

    /** 借 {@code wrap} 把名称和明细拼成「名｛明细｝」，没有明细就只留名称。 */
    private static Component wrap(MutableComponent title, MutableComponent details) {
        if (details.getString().isEmpty()) {
            return title;
        }
        title.append("｛").append(details).append("｝");
        return title;
    }

    /** 物品身份名：有变体就用变体名（分体道具的身份在 NBT 里），否则用物品名。 */
    private MutableComponent titleComponent(@Nullable String variant) {
        if (variant != null && !variant.isBlank()) {
            return variantComponent(variant);
        }
        return Component.translatable(displayItem().getDescriptionId());
    }

    /** 标签要求的「人话」：#命名空间:路径（N 种物品）；标签未绑定时数量显示 ?。 */
    private Component tagComponent() {
        int size = BuiltInRegistries.ITEM.getTag(tag).map(HolderSet::size).orElse(-1);
        return Component.translatable("message.xlvergilbaubles.altar.req_tag",
                "#" + tag.location(), size < 0 ? "?" : String.valueOf(size));
    }

    private static MutableComponent variantComponent(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return Component.empty();
        }
        String path = raw;
        int colon = path.indexOf(':');
        if (colon >= 0) {
            path = path.substring(colon + 1);
        }
        return Component.translatable("item." + Xlvergilbaubles.MODID + "." + path);
    }

    private static void appendPart(MutableComponent out, Component part) {
        if (part.getString().isEmpty()) {
            return;
        }
        if (out.getString().length() > 0) {
            out.append("；");
        }
        out.append(part);
    }

    // ---------------------------------------------------------------- 序列化

    public static ItemReq fromJson(JsonElement element) {
        if (element.isJsonPrimitive()) {
            String raw = element.getAsString();
            // 与原版 Ingredient 一致的字符串简写：# 开头是标签，否则是物品 id。
            if (raw.startsWith("#")) {
                return ofTag(raw.substring(1), null, null);
            }
            return ofItem(raw, null, null);
        }
        JsonObject json = element.getAsJsonObject();
        boolean hasItem = json.has("item");
        boolean hasTag = json.has("tag");
        if (hasItem && hasTag) {
            throw new JsonParseException("祭坛材料不能同时写 item 和 tag（二选一）: " + json);
        }
        if (!hasItem && !hasTag) {
            throw new JsonParseException("祭坛材料必须写 item 或 tag 之一: " + json);
        }
        String owner = hasItem
                ? GsonHelper.getAsString(json, "item")
                : "#" + GsonHelper.getAsString(json, "tag");
        CompoundTag tag = json.has("nbt") ? parseSnbt(GsonHelper.getAsString(json, "nbt"), owner) : null;
        Map<String, Integer> min = parseNbtMin(json, owner);
        return hasItem
                ? ofItem(GsonHelper.getAsString(json, "item"), tag, min)
                : ofTag(GsonHelper.getAsString(json, "tag"), tag, min);
    }

    private static ItemReq ofItem(String id, @Nullable CompoundTag tag, @Nullable Map<String, Integer> min) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        Item item = key == null ? null : BuiltInRegistries.ITEM.get(key);
        if (item == null) {
            throw new IllegalArgumentException("祭坛配方引用了未注册物品: " + id);
        }
        return new ItemReq(item, tag, min);
    }

    /**
     * 标签写法：只解析 id 并造 {@link TagKey}，不强校验标签存在 ——
     * 未绑定/空标签在匹配期自然不命中（见类 javadoc），解析期报错反而会误伤
     * 标签绑定前加载的成就配置。
     */
    private static ItemReq ofTag(String id, @Nullable CompoundTag tag, @Nullable Map<String, Integer> min) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null) {
            throw new IllegalArgumentException("祭坛配方的标签 id 非法: " + id);
        }
        return new ItemReq(null, TagKey.create(Registries.ITEM, key), tag, min);
    }

    /**
     * 解析 {@code nbt_min}：形如 {@code {"event_count": 64}}，每个值必须是整数。
     *
     * <p>这里从严：类型不对直接抛，由配方加载器把整条配方标出来；静默忽略会让数据包
     * 写成 {@code "64"}（字符串）时「看起来生效了、其实没限制」。</p>
     */
    @Nullable
    private static Map<String, Integer> parseNbtMin(JsonObject json, String owner) {
        if (!json.has("nbt_min")) {
            return null;
        }
        JsonElement element = json.get("nbt_min");
        if (element == null || !element.isJsonObject()) {
            throw new IllegalArgumentException("祭坛配方的 nbt_min 必须是对象（" + owner + "）: " + element);
        }
        Map<String, Integer> min = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            JsonElement value = entry.getValue();
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("祭坛配方的 nbt_min." + entry.getKey()
                        + " 必须是数字（" + owner + "）: " + value);
            }
            double raw = value.getAsDouble();
            if (raw != Math.rint(raw) || raw > Integer.MAX_VALUE || raw < Integer.MIN_VALUE) {
                throw new IllegalArgumentException("祭坛配方的 nbt_min." + entry.getKey()
                        + " 必须是整数（" + owner + "）: " + value);
            }
            min.put(entry.getKey(), (int) raw);
        }
        return min.isEmpty() ? null : min;
    }

    private static CompoundTag parseSnbt(String snbt, String owner) {
        try {
            return TagParser.parseTag(snbt);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalArgumentException("祭坛配方的 nbt 写法有误（" + owner + "）: " + snbt, e);
        }
    }

    public void toNetwork(FriendlyByteBuf buf) {
        // 标签标志位：true 后跟标签 id，false 后跟物品 id（协议号已随之 +1）。
        buf.writeBoolean(tag != null);
        if (tag != null) {
            buf.writeResourceLocation(tag.location());
        } else {
            buf.writeResourceLocation(BuiltInRegistries.ITEM.getKey(item));
        }
        buf.writeBoolean(nbt != null);
        if (nbt != null) {
            buf.writeNbt(nbt);
        }
        Map<String, Integer> min = nbtMin;
        buf.writeVarInt(min == null ? 0 : min.size());
        if (min != null) {
            for (Map.Entry<String, Integer> entry : min.entrySet()) {
                buf.writeUtf(entry.getKey());
                buf.writeVarInt(entry.getValue());
            }
        }
    }

    public static ItemReq fromNetwork(FriendlyByteBuf buf) {
        boolean isTag = buf.readBoolean();
        ResourceLocation id = buf.readResourceLocation();
        Item item = null;
        TagKey<Item> tagKey = null;
        if (isTag) {
            tagKey = TagKey.create(Registries.ITEM, id);
        } else {
            item = BuiltInRegistries.ITEM.get(id);
        }
        CompoundTag tag = buf.readBoolean() ? buf.readNbt() : null;
        int minSize = buf.readVarInt();
        Map<String, Integer> min = null;
        if (minSize > 0) {
            min = new LinkedHashMap<>();
            for (int i = 0; i < minSize; i++) {
                min.put(buf.readUtf(), buf.readVarInt());
            }
        }
        if (!isTag && item == null) {
            throw new IllegalStateException("祭坛配方同步时收到未注册物品");
        }
        return new ItemReq(item, tagKey, tag, min);
    }
}
