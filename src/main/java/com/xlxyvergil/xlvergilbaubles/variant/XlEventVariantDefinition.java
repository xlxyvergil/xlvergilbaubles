package com.xlxyvergil.xlvergilbaubles.variant;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 事件改装件变体的私有字段读取器。
 *
 * <p>形态与 {@link XlBoundVariantDefinition} 完全一致：共用库只保留变体 JSON 的<b>原文</b>
 * （{@link ItemVariantDatapackSource#rawJson(ResourceLocation)}），事件相关的几个私有字段
 * 由本模组自己解读 —— 库既不懂 {@code eventType}，也不为它留位。</p>
 *
 * <p>字段（契约见 PLAN §5）：</p>
 * <ul>
 *   <li>{@link #EVENT_TYPE_KEY}：{@code eventType}，事件类型串（{@code kill} / {@code headshot} …）；</li>
 *   <li>{@link #SHOP_PRICE_KEY}：{@code shopPrice}，泰辛商店售价（下界合金碎片），int ≥ 0，0 表示不上架；</li>
 *   <li>{@link #EVENT_TARGET_KEY}：{@code eventTarget}，可选目标限定；</li>
 *   <li>{@link #FLAVOR_KEY} / {@link #DESC_KEY}：纯 tooltip 文本；</li>
 *   <li>{@link #EVENT_COND_KEY}：{@code eventCond}，击杀类附加条件（见 {@link XlEventCondition}）。</li>
 * </ul>
 *
 * <p><b>校验策略（内置数据包，从严）</b>：字段缺失或类型非法 → 返回「无」（{@code null} / 0），
 * 并只 warn 一次；不做「缺省按 1 处理」这类兜底。</p>
 *
 * <p><b>缓存</b>：tooltip 每帧都可能读、商店目录每轮刷新都会读，逐次查 Gson 太浪费。
 * 缓存项记住解析时用的原文对象；数据包重载后 {@link ItemVariantDatapackSource} 会换掉整张
 * 原文表，对象身份变化即视为失效并重新解析 —— 不需要额外的 reload 监听也能拿到新字段。</p>
 *
 * <p><b>1.21.1</b>：本类不碰任何 Forge API，逐字从 1.20.1 等价搬来（唯一差异是
 * {@link XlEventCondition} 内部的药水效果查表方式）。</p>
 */
public final class XlEventVariantDefinition {

    /** 事件类型字段名。 */
    public static final String EVENT_TYPE_KEY = "eventType";
    /** 商店价格字段名。 */
    public static final String SHOP_PRICE_KEY = "shopPrice";
    /** 事件目标字段名（可选）。 */
    public static final String EVENT_TARGET_KEY = "eventTarget";
    /** 可选的彩蛋文本键；数据包写了就在 tooltip 里多显示一行。 */
    public static final String FLAVOR_KEY = "flavor";

    /** 计数方式说明键（tooltip 里「方式：xxx」那一行）。 */
    public static final String DESC_KEY = "eventDesc";

    /** 击杀类附加条件（距离 / 药水 / 效果数量），可选。 */
    public static final String EVENT_COND_KEY = "eventCond";

    /** 已 warn 过的键（{@code 字段:id}），避免每次 reload / 每次 tick 刷同一条。 */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    /** 变体 id → 已解析字段；原文对象身份变化时单条失效。 */
    private static final Map<ResourceLocation, XlEventVariantDefinition> CACHE = new ConcurrentHashMap<>();

    /** 解析时的原文对象，仅用于判断数据包是否重载过。 */
    private final JsonObject source;
    @Nullable
    private final String eventType;
    private final int shopPrice;
    @Nullable
    private final String eventTarget;
    @Nullable
    private final String flavor;

    @Nullable
    private final String eventDesc;

    private final XlEventCondition eventCondition;

    private XlEventVariantDefinition(JsonObject source, @Nullable String eventType,
                                     int shopPrice, @Nullable String eventTarget,
                                     @Nullable String flavor,
                                     @Nullable String eventDesc, XlEventCondition eventCondition) {
        this.source = source;
        this.eventType = eventType;
        this.shopPrice = shopPrice;
        this.eventTarget = eventTarget;
        this.flavor = flavor;
        this.eventDesc = eventDesc;
        this.eventCondition = eventCondition;
    }

    /** 事件目标串（{@code mob_type:xxx} / {@code entity:xxx} / {@code block:xxx} …）；未写时为 {@code null}。 */
    @Nullable
    public String eventTarget() {
        return eventTarget;
    }

    /** 击杀类附加条件；未写 {@code eventCond} 时为 {@link XlEventCondition#EMPTY}。 */
    public XlEventCondition eventCondition() {
        return eventCondition;
    }

    /**
     * 实际用于匹配的目标串：条件里写了 {@code target} 就用它，否则沿用变体自带的。
     *
     * <p>变体的 {@code eventTarget} 是「这个改装件默认数什么」，条件的 {@code target} 是
     * 「这条配方只认其中的哪一部分」。后者更具体，所以优先；两者都没写时返回 {@code null}，
     * 表示「不限目标」（所有匹配该事件类型的都计数）。</p>
     *
     * @return 目标串；无任何限定时为 {@code null}
     */
    @Nullable
    public String effectiveTarget() {
        return eventCondition.target() != null ? eventCondition.target() : eventTarget;
    }

    /**
     * 实际用于判定的条件：物品 NBT 里写了 {@code eventCond} 就用它，否则用变体自带的。
     *
     * <p>配方可以给单件材料写更具体的条件，覆盖变体的默认判定 —— 例如 {@code event_gunkill}
     * 默认数「枪杀任意生物」，某个配方要求「枪杀末影龙」，就在那件材料上写
     * {@code {eventCond:{target:"entity:minecraft:ender_dragon"}}}。物品 NBT 的条件是
     * <b>整体覆盖</b>（不是与变体条件合并）：写一半字段就只保留那一半，其余视为不限。</p>
     *
     * @param stackTag 物品 NBT；{@code null} 或没有 {@code eventCond} 时返回变体默认条件
     * @return 生效的条件，永不为 {@code null}
     */
    public XlEventCondition effectiveCondition(@Nullable CompoundTag stackTag) {
        CompoundTag override = stackTag == null
                ? null
                : stackTag.getCompound(EVENT_COND_KEY);
        if (override == null || override.isEmpty()) {
            return eventCondition;
        }
        return XlEventCondition.fromNbt(override);
    }

    /**
     * 与 {@link #effectiveCondition(CompoundTag)} 配套的目标串。
     *
     * @param stackTag 物品 NBT
     * @return 目标串；无任何限定时为 {@code null}
     */
    @Nullable
    public String effectiveTarget(@Nullable CompoundTag stackTag) {
        XlEventCondition cond = effectiveCondition(stackTag);
        return cond.target() != null ? cond.target() : eventTarget;
    }

    /**
     * 读某个变体的事件类型。
     *
     * @param variantId 变体 id；{@code null} 或定义不存在时返回 {@code null}
     * @return 事件类型串，如 {@code "kill"}；字段缺失/非法时返回 {@code null}
     */
    @Nullable
    public static String eventTypeOf(@Nullable ResourceLocation variantId) {
        XlEventVariantDefinition definition = of(variantId);
        return definition == null ? null : definition.eventType;
    }

    /**
     * 读某个变体的商店售价。
     *
     * @return 价格（下界合金碎片）；缺失/非法/&lt;0 时返回 0（= 不上架）
     */
    public static int shopPriceOf(@Nullable ResourceLocation variantId) {
        XlEventVariantDefinition definition = of(variantId);
        return definition == null ? 0 : definition.shopPrice;
    }

    /**
     * 读某个变体的事件目标。
     *
     * <p>三种形态：</p>
     * <ul>
     *   <li>{@code null}：不限目标（对 {@code kill} 就是「任意击杀」）；</li>
     *   <li>{@code "mob_type:undead"}：按实体类型标签分类（1.21.1 已无实体类别枚举，
     *       改由 {@code EntityTypeTags} 表达），另加伪类型 {@code illager}（走 {@code instanceof Raider}）；</li>
     *   <li>{@code "entity:minecraft:wither"}：按精确实体类型。</li>
     * </ul>
     *
     * @return 目标串；字段缺失时返回 {@code null}
     */
    @Nullable
    public static String eventTargetOf(@Nullable ResourceLocation variantId) {
        XlEventVariantDefinition definition = of(variantId);
        return definition == null ? null : definition.eventTarget;
    }

    /**
     * 变体的彩蛋文本键（数据包 {@code flavor} 字段）。
     *
     * <p>没有写这个字段时返回 {@code null}，tooltip 不加那一行。</p>
     */
    @Nullable
    public static String flavorOf(@Nullable ResourceLocation variantId) {
        XlEventVariantDefinition def = of(variantId);
        return def == null ? null : def.flavor;
    }

    /**
     * 变体的击杀附加条件（数据包 {@code eventCond} 字段）。
     *
     * <p>没写该字段时返回 {@link XlEventCondition#EMPTY}（判定恒真），不会返回 null。</p>
     */
    public static XlEventCondition eventConditionOf(@Nullable ResourceLocation variantId) {
        XlEventVariantDefinition def = of(variantId);
        return def == null ? XlEventCondition.EMPTY : def.eventCondition;
    }

    /**
     * 变体的出厂限定 NBT：{@code eventCond} 序列化结果，供商店造货 / JEI 示例栈写入物品。
     *
     * <p>没写 {@code eventCond} 的变体返回空 compound（= 不限定）。</p>
     */
    public static net.minecraft.nbt.CompoundTag factoryCondNbt(@Nullable ResourceLocation variantId) {
        return eventConditionOf(variantId).toNbt();
    }

    /**
     * 变体的计数方式说明键（数据包 {@code eventDesc} 字段）。
     *
     * <p>只影响 tooltip 里「方式：xxx」那一行，不参与任何计数或匹配逻辑。</p>
     *
     * @return 未写该字段时返回 {@code null}
     */
    @Nullable
    public static String eventDescOf(@Nullable ResourceLocation variantId) {
        XlEventVariantDefinition def = of(variantId);
        return def == null ? null : def.eventDesc;
    }

    /**
     * 取（必要时解析并缓存）某个变体的字段快照。
     *
     * @return 定义不存在时返回 {@code null}
     */
    @Nullable
    public static XlEventVariantDefinition of(@Nullable ResourceLocation variantId) {
        JsonObject json = raw(variantId);
        if (json == null) {
            // 数据包被删掉/整条解析失败：清掉旧值，避免继续读到上一版的字段。
            if (variantId != null) {
                CACHE.remove(variantId);
            }
            return null;
        }
        XlEventVariantDefinition cached = CACHE.get(variantId);
        if (cached != null && cached.source == json) {
            return cached;
        }
        XlEventVariantDefinition parsed = parse(variantId, json);
        CACHE.put(variantId, parsed);
        return parsed;
    }

    /**
     * 清空缓存。数据包重载时调用即可；即使不调用，{@link #of} 也会因原文对象身份变化自动重读。
     */
    public static void clearCache() {
        CACHE.clear();
    }

    private static XlEventVariantDefinition parse(ResourceLocation variantId, JsonObject json) {
        String type = null;
        JsonElement typeElement = json.get(EVENT_TYPE_KEY);
        if (typeElement != null && typeElement.isJsonPrimitive()) {
            JsonPrimitive primitive = typeElement.getAsJsonPrimitive();
            if (primitive.isString()) {
                String candidate = primitive.getAsString().trim();
                if (!candidate.isEmpty()) {
                    type = candidate;
                }
            }
        }
        if (type == null) {
            warnOnce("eventType:" + variantId,
                    "变体 " + variantId + " 的 " + EVENT_TYPE_KEY + " 字段缺失或非法（读到：" + typeElement
                            + "），该变体不会响应任何事件；合法写法：非空字符串，如 \"kill\"、\"kill_undead\"");
        }

        String target = null;
        JsonElement targetElement = json.get(EVENT_TARGET_KEY);
        if (targetElement != null && targetElement.isJsonPrimitive()) {
            JsonPrimitive primitive = targetElement.getAsJsonPrimitive();
            if (primitive.isString()) {
                String candidate = primitive.getAsString().trim();
                if (!candidate.isEmpty()) {
                    target = candidate;
                }
            }
        }

        int price = parseNonNegativeInt(json.get(SHOP_PRICE_KEY));
        if (price < 0) {
            warnOnce("shopPrice:" + variantId,
                    "变体 " + variantId + " 的 " + SHOP_PRICE_KEY + " 字段缺失或非法（读到："
                            + json.get(SHOP_PRICE_KEY) + "），该变体不会上架；合法写法：≥0 的整数，0 表示不上架");
            price = 0;
        }
        // 彩蛋文本：可选，写了就在 tooltip 里多显示一行。接受纯文本，也接受翻译键
        // （含 '.' 的串按翻译键处理，由调用方 withStyle 后原样显示）。
        String flavor = null;
        JsonElement flavorElement = json.get(FLAVOR_KEY);
        if (flavorElement instanceof JsonPrimitive flavorPrimitive && flavorPrimitive.isString()) {
            String candidate = flavorPrimitive.getAsString().trim();
            if (!candidate.isEmpty()) {
                flavor = candidate;
            }
        }

        String eventDesc = null;
        JsonElement descElement = json.get(DESC_KEY);
        if (descElement instanceof JsonPrimitive descPrimitive && descPrimitive.isString()) {
            String candidate = descPrimitive.getAsString().trim();
            if (!candidate.isEmpty()) {
                eventDesc = candidate;
            }
        }

        XlEventCondition cond = XlEventCondition.fromJson(json.get(EVENT_COND_KEY));
        return new XlEventVariantDefinition(json, type, price, target, flavor, eventDesc, cond);
    }

    /**
     * 严格按类型解析一个正整数字段。
     *
     * <p>没用 {@link JsonPrimitive#getAsInt()} 直接取值：它会把 {@code "64"} 这种字符串
     * 也悄悄转成 64，数据写错就查不出来。</p>
     */
    static int parsePositiveInt(@Nullable JsonElement element) {
        int value = parseNonNegativeInt(element);
        return value >= 1 ? value : 0;
    }

    /** 严格解析一个非负整数字段；非法返回 -1（0 是合法值，不能拿来当哨兵）。 */
    private static int parseNonNegativeInt(@Nullable JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return -1;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (!primitive.isNumber()) {
            return -1;
        }
        double raw = primitive.getAsDouble();
        if (raw != Math.rint(raw) || raw < 0 || raw > Integer.MAX_VALUE) {
            return -1;
        }
        return (int) raw;
    }

    /** 对同一 (字段, 变体) 只 warn 一次。 */
    static void warnOnce(String key, String message) {
        if (WARNED.add(key)) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][event] {}", message);
        }
    }

    /** 供子类/调用方复用：拿到变体原文，避免每处都写一遍 null 判断。 */
    @Nullable
    static JsonObject raw(@Nullable ResourceLocation variantId) {
        return variantId == null ? null : com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().rawJson(variantId);
    }
}
