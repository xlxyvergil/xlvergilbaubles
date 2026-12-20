package com.xlxyvergil.xlvergilbaubles.link;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * 「空白之键」的一条属性联动规则（数据包 {@code data/<ns>/xlvb_links/*.json} 的单个条目）。
 *
 * <p>字段与旧工程 {@code AttributeLinkData} 完全一致，只把旧版的 {@code uuid} 字段换成
 * {@code id}：1.20.1 的修饰符身份由 {@link #modifierUuid()} 从「规则 id + 目标属性」派生，
 * 同一个 {@link ResourceLocation} 永远得到同一个 UUID，所以存档、重登、重载都不会出现
 * 同一条规则挂出两份修饰符，也不需要再在物品 NBT 里快照旧 UUID 列表。</p>
 *
 * <p>语义：某件物品（{@link #curio()}，字段名为兼容旧规则保留）位于来源
 * {@link #sourceType()} 的 {@link #slot()} 槽位时，把
 * {@link #source()} 属性的<b>当前值</b> × {@link #ratio()} 施加到 {@link #target()} 属性上，
 * 运算方式由 {@link #operation()} 决定。</p>
 *
 * <p>{@code sourceType}: {@code equipment} 指玩家原版装备槽（{@code mainhand/offhand/head/chest/legs/feet}）；
 * {@code curio} 指 Curios 饰品槽（{@code slot} 沿用 Curios identifier，如 {@code ring}）。
 * 旧规则省略 {@code sourceType} 时按 {@code curio} 兼容。</p>
 */
public record CurioLinkData(String sourceType, String slot, String curio, String source, String target,
                            double ratio, AttributeModifier.Operation operation, String id) {

    public static final String SOURCE_EQUIPMENT = "equipment";
    public static final String SOURCE_CURIO = "curio";
    /** 原版玩家装备槽的规则名（与 Curios identifier 命名空间分开，由 sourceType 明确选择）。 */
    public static final java.util.Set<String> EQUIPMENT_SLOTS = java.util.Set.of(
            "mainhand", "offhand", "head", "chest", "legs", "feet");

    /** 本模组全部联动修饰符统一的名称前缀；卸下/重载时的清理按此前缀扫描。 */
    public static final String NAME_PREFIX = Xlvergilbaubles.MODID + ".link.";

    /** 数据包目录名（{@code data/<ns>/xlvb_links/*.json}）。 */
    public static final String DIRECTORY = "xlvb_links";

    /** {@code operation} 缺省值：与旧版 {@code parseOperation} 的兜底一致。 */
    private static final String DEFAULT_OPERATION = "multiply_base";

    /** 规则 JSON 的根键。 */
    private static final String ROOT_KEY = "links";

    public CurioLinkData {
        sourceType = sourceType == null || sourceType.isBlank() ? SOURCE_CURIO : sourceType.trim().toLowerCase(Locale.ROOT);
        slot = trimToEmpty(slot);
        curio = trimToEmpty(curio);
        source = trimToEmpty(source);
        target = trimToEmpty(target);
        if (!Double.isFinite(ratio)) {
            ratio = 0.0D;
        }
        if (operation == null) {
            operation = AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
        }
        if (id == null || id.isBlank()) {
            // 旧 schema 允许省略 id（旧版用随机 UUID）。缺省时用四元组派生，仍然恒定。
            // 旧 curio 规则保持原派生盐；equipment 加类型前缀，避免与同名 Curios 槽位撞 UUID。
            id = derivedId(SOURCE_CURIO.equals(sourceType) ? slot : sourceType + ":" + slot, curio, source, target);
        } else {
            id = id.trim();
        }
    }

    /** 旧构造签名（省略 sourceType 的调用方）：按历史语义视为 Curios 饰品规则。 */
    public CurioLinkData(String slot, String curio, String source, String target,
                         double ratio, AttributeModifier.Operation operation, String id) {
        this(SOURCE_CURIO, slot, curio, source, target, ratio, operation, id);
    }

    // ================================================================== 派生身份

    /**
     * 规则对应的资源定位符：{@code xlvergilbaubles:link/<规则 id>/<目标属性路径>}。
     *
     * <p>照 {@code XlBoundCurioItem.uuidFor} 的思路：把「规则标识 + 属性」压成一个稳定的
     * {@link ResourceLocation}，再由它派生 UUID。规则 id 是派生盐，改 id 等于换一条规则。</p>
     */
    public ResourceLocation modifierKey() {
        return ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID,
                "link/" + sanitize(this.id) + "/" + sanitize(this.target));
    }

    /** 修饰符 UUID：由 {@link #modifierKey()} 的完整字符串做 name-based UUID，恒定。 */
    public UUID modifierUuid() {
        return UUID.nameUUIDFromBytes(modifierKey().toString().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 修饰符名称：{@value #NAME_PREFIX} + 规则 id + 目标属性。
     *
     * <p>清理必须按名称前缀扫（收集模式下 {@code removeModifier} 在部分路径上是空操作，
     * 按 UUID 精确删不可靠）；名称里带规则 id 与属性，便于日志排查。</p>
     */
    public String modifierName() {
        return NAME_PREFIX + this.id + "." + this.target;
    }

    // ================================================================== 解析

    /**
     * 解析一份完整的规则 JSON 文本，<b>严格要求</b>。
     *
     * <p><b>绝不抛异常</b>：但「文档本身坏了」（非 JSON、根不是对象、缺 {@code links} 数组、
     * 空串）与「文档合法但没有规则」（{@code {"links":[]}}）必须区分开 —— 前者返回 {@code null}，
     * 好让客户端快照能据此保留旧值而不是被一条坏包清空。单条规则写错仍然只丢那一条。</p>
     */
    @Nullable
    public static List<CurioLinkData> tryReadDocument(@Nullable String json, String origin) {
        if (json == null || json.isBlank()) {
            warn(origin, "empty document");
            return null;
        }
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            warn(origin, "malformed JSON: " + e.getMessage());
            return null;
        }
        if (root == null || !root.isJsonObject()) {
            warn(origin, "root is not an object");
            return null;
        }
        JsonElement links = root.getAsJsonObject().get(ROOT_KEY);
        if (links == null || !links.isJsonArray()) {
            warn(origin, "missing \"" + ROOT_KEY + "\" array");
            return null;
        }
        JsonArray array = links.getAsJsonArray();
        List<CurioLinkData> parsed = new ArrayList<>(array.size());
        int index = 0;
        for (JsonElement element : array) {
            index++;
            CurioLinkData data = parseEntry(element, origin + "#" + index);
            if (data != null) {
                parsed.add(data);
            }
        }
        return List.copyOf(parsed);
    }

    /**
     * 宽松版本：坏文档返回空表。给「坏了就当没有」的调用方用（数据包监听器逐文件解析）。
     */
    public static List<CurioLinkData> readDocument(@Nullable String json, String origin) {
        List<CurioLinkData> parsed = tryReadDocument(json, origin);
        return parsed == null ? List.of() : parsed;
    }

    /** 解析已展开的根元素（数据包监听器手里就是这个）。 */
    public static List<CurioLinkData> readRoot(@Nullable JsonElement root, String origin) {
        if (root == null || !root.isJsonObject()) {
            warn(origin, "root is not an object");
            return List.of();
        }
        JsonElement links = root.getAsJsonObject().get(ROOT_KEY);
        if (links == null || !links.isJsonArray()) {
            warn(origin, "missing \"" + ROOT_KEY + "\" array");
            return List.of();
        }
        JsonArray array = links.getAsJsonArray();
        List<CurioLinkData> parsed = new ArrayList<>(array.size());
        int index = 0;
        for (JsonElement element : array) {
            index++;
            CurioLinkData data = parseEntry(element, origin + "#" + index);
            if (data != null) {
                parsed.add(data);
            }
        }
        return List.copyOf(parsed);
    }

    @Nullable
    private static CurioLinkData parseEntry(@Nullable JsonElement element, String origin) {
        if (element == null || !element.isJsonObject()) {
            warn(origin, "entry is not an object");
            return null;
        }
        JsonObject object = element.getAsJsonObject();
        String sourceType = string(object, "sourceType");
        if (sourceType == null) {
            sourceType = SOURCE_CURIO;
        }
        sourceType = sourceType.toLowerCase(Locale.ROOT);
        if (!SOURCE_EQUIPMENT.equals(sourceType) && !SOURCE_CURIO.equals(sourceType)) {
            warn(origin, "sourceType must be \"equipment\" or \"curio\": " + sourceType);
            return null;
        }
        String slot = string(object, "slot");
        String curio = string(object, "curio");
        String source = string(object, "source");
        String target = string(object, "target");
        if (slot == null || curio == null || target == null) {
            warn(origin, "entry needs slot / curio / target");
            return null;
        }
        slot = slot.toLowerCase(Locale.ROOT);
        if (SOURCE_EQUIPMENT.equals(sourceType) && !EQUIPMENT_SLOTS.contains(slot)) {
            warn(origin, "equipment slot must be one of " + EQUIPMENT_SLOTS + ": " + slot);
            return null;
        }
        if (source == null) {
            // 旧 schema 里 source 可以缺省：这样一条规则只做「清理自己」，不产生数值（见 applyValue）。
            source = "";
        }
        double ratio = 1.0D;
        JsonElement ratioElement = object.get("ratio");
        if (ratioElement != null) {
            try {
                ratio = ratioElement.getAsDouble();
            } catch (RuntimeException e) {
                warn(origin, "ratio is not a number: " + ratioElement);
                return null;
            }
        }
        if (ratio == 0.0D) {
            // 与旧版 AttributeLinkRegistry 一致：倍率为 0 的规则没有意义，直接丢弃（不警告）。
            return null;
        }
        AttributeModifier.Operation operation = parseOperation(string(object, "operation"), origin);
        String id = string(object, "id");
        try {
            return new CurioLinkData(sourceType, slot, curio, source, target, ratio, operation, id);
        } catch (RuntimeException e) {
            warn(origin, "invalid entry: " + e.getMessage());
            return null;
        }
    }

    /**
     * 运算方式解析：接受 {@code addition / multiply_base / multiply_total} 的小写写法
     * （旧 schema 与数据包作者的写法），也接受 {@link AttributeModifier.Operation} 的枚举名。
     * 无法识别时回退 {@code MULTIPLY_BASE}（旧版兜底）。
     */
    public static AttributeModifier.Operation parseOperation(@Nullable String raw, String origin) {
        String text = raw == null || raw.isBlank() ? DEFAULT_OPERATION : raw.trim();
        try {
            return AttributeModifier.Operation.valueOf(text.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            warn(origin, "unknown operation \"" + text + "\", falling back to " + DEFAULT_OPERATION);
            return AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
        }
    }

    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return null;
        }
        String value = element.getAsString();
        return value == null || value.isBlank() ? null : value.trim();
    }

    // ================================================================== 序列化

    /** 单条规则 → JSON 对象（同步包与调试输出共用，字段名与 schema 一致）。 */
    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("sourceType", this.sourceType);
        object.addProperty("slot", this.slot);
        object.addProperty("curio", this.curio);
        object.addProperty("source", this.source);
        object.addProperty("target", this.target);
        object.addProperty("ratio", this.ratio);
        object.addProperty("operation", this.operation.name().toLowerCase(Locale.ROOT));
        object.addProperty("id", this.id);
        return object;
    }

    /** 整表 → {@code {"links":[...]}} 文本（服务端 → 客户端同步载荷）。 */
    public static String toDocument(List<CurioLinkData> links) {
        JsonObject root = new JsonObject();
        JsonArray array = new JsonArray();
        for (CurioLinkData link : links) {
            array.add(link.toJson());
        }
        root.add(ROOT_KEY, array);
        return root.toString();
    }

    // ================================================================== 展示

    /** 倍率展示：整数百分比省掉小数位（旧版 {@code formatRatio} 的等价实现）。 */
    public static String formatRatio(double ratio) {
        double percent = ratio * 100.0D;
        if (Math.abs(percent - Math.rint(percent)) < 1.0E-6D) {
            return String.format(Locale.ROOT, "%.0f%%", percent);
        }
        return String.format(Locale.ROOT, "%.1f%%", percent);
    }

    // ================================================================== 内部工具

    private static String trimToEmpty(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    /** 资源路径合法化：小写，非 {@code [a-z0-9_./-]} 一律换成 {@code _}。 */
    private static String sanitize(String raw) {
        String lower = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            boolean legal = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '.' || c == '/' || c == '-';
            builder.append(legal ? c : '_');
        }
        return builder.length() == 0 ? "_" : builder.toString();
    }

    private static String derivedId(String slot, String curio, String source, String target) {
        return slot + "/" + curio + "/" + source + "/" + target;
    }

    private static void warn(String origin, String message) {
        Xlvergilbaubles.LOGGER.warn("Invalid curio link rule in {}: {}", origin, message);
    }
}
