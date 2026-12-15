package com.xlxyvergil.xlvergilbaubles.fragment;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventCondition;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AddReloadListenerEvent;

/**
 * 记录残片表：{@code data/<命名空间>/record_fragments/<id>.json}。
 *
 * <p>一片残片 = 一段 {@code eventCond}，与变体 JSON 里的 {@code eventCond} 同构，
 * 因此增减残片只要动数据包，不用改代码 —— 加点「最大生命 ≤ 8」这种自定义条件也一样。</p>
 *
 * <p><b>schema</b></p>
 * <pre>{@code
 * {
 *   "eventCond": { "attacker": { "healthMax": 8.0 } },   // 必填，同变体的 eventCond
 *   "translationKey": "fragment.xlvergilbaubles.hp_max_8" // 可选，省略时按 id 推导
 * }
 * }</pre>
 *
 * <p><b>与 /reload 的关系</b>：走 {@link SimpleJsonResourceReloadListener}，每次重载整体替换，
 * 不做增量合并 —— 删掉的残片必须立刻失效。已铭刻在饰品上的 {@code eventCond} 是物品数据，
 * 不受残片表变动影响（条件已经写死在 NBT 里）。</p>
 *
 * <p><b>必须挂 game bus</b>：{@link AddReloadListenerEvent} 不是 {@code IModBusEvent}。</p>
 */
public class RecordFragmentRegistry extends SimpleJsonResourceReloadListener {

    /** 数据包目录名。 */
    public static final String DIRECTORY = "record_fragments";

    private static final Gson GSON = new Gson();

    /** 当前表：按 id 字典序，创造页与 tooltip 都吃这个顺序。整体替换，读侧无锁。 */
    private static volatile Map<String, Fragment> table = Map.of();

    /**
     * 一片残片。
     *
     * @param id             残片 id（= 数据包文件名，写进栈 NBT 的 {@code xlvb_fragment}）
     * @param condition      这一片会写进饰品的条件
     * @param translationKey 可选的显示名键；为 {@code null} 时用 {@code fragment.xlvergilbaubles.<id>}
     * @param shopPrice      泰辛商店售价（下界合金碎片）；{@code 0} 表示不上架，与变体的口径一致
     */
    public record Fragment(String id, XlEventCondition condition, @Nullable String translationKey,
                           int shopPrice) {
        /** 实际使用的显示名键。 */
        public String nameKey() {
            return translationKey != null ? translationKey : "fragment.xlvergilbaubles." + id;
        }

        /** 是否上架售卖。 */
        public boolean forSale() {
            return shopPrice > 0;
        }
    }

    public RecordFragmentRegistry() {
        super(GSON, DIRECTORY);
    }

    /** game bus 入口：由主类在 {@code AddReloadListenerEvent} 上注册一次。 */
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new RecordFragmentRegistry());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<String, Fragment> parsed = new LinkedHashMap<>();
        objects.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    String id = entry.getKey().getPath();
                    JsonElement root = entry.getValue();
                    if (!root.isJsonObject()) {
                        Xlvergilbaubles.LOGGER.warn("记录残片 {} 不是 JSON 对象，已跳过", entry.getKey());
                        return;
                    }
                    JsonObject json = root.getAsJsonObject();
                    if (!json.has("eventCond")) {
                        Xlvergilbaubles.LOGGER.warn("记录残片 {} 缺少 eventCond，已跳过", entry.getKey());
                        return;
                    }
                    XlEventCondition condition = XlEventCondition.fromJson(json.get("eventCond"));
                    if (condition.isEmpty()) {
                        Xlvergilbaubles.LOGGER.warn("记录残片 {} 的 eventCond 解析后为空，已跳过", entry.getKey());
                        return;
                    }
                    String translationKey = json.has("translationKey")
                            ? GsonHelper.getAsString(json, "translationKey")
                            : null;
                    // 售价：与变体同一口径，缺省 0 = 不上架。
                    int shopPrice = json.has("shopPrice") ? GsonHelper.getAsInt(json, "shopPrice", 0) : 0;
                    if (shopPrice < 0) {
                        shopPrice = 0;
                    }
                    parsed.put(id, new Fragment(id, condition, translationKey, shopPrice));
                });
        table = java.util.Collections.unmodifiableMap(parsed);
        Xlvergilbaubles.LOGGER.info("Loaded {} record fragment(s) from {} file(s)",
                parsed.size(), objects.size());
    }

    // ---------------------------------------------------------------- 读侧

    /** 全部残片（按 id 字典序）。 */
    public static Collection<Fragment> all() {
        return table.values();
    }

    /** 按 id 取；未知或数据包未加载时返回 {@code null}。 */
    @Nullable
    public static Fragment of(@Nullable String id) {
        return id == null ? null : table.get(id);
    }

    // ---------------------------------------------------------------- 服务端 → 客户端同步

    /**
     * 服务端 → 客户端的同步载荷（{@code {"fragments":[{id,nameKey,condition,shopPrice}...]}}）。
     *
     * <p>残片表来自服务端数据包，客户端不读数据包（{@code AddReloadListenerEvent} 只在服务端触发）。
     * 照 {@code CurioLinkRegistry#toDocument()} 与 tcclib 变体同步的成熟做法整表下发。
     * condition 用 SNBT 字符串承载（{@link XlEventCondition#toNbt()}），客户端 {@code fromNbt} 还原。</p>
     */
    public static String toDocument() {
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        for (Fragment f : table.values()) {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            o.addProperty("id", f.id());
            o.addProperty("nameKey", f.nameKey());
            o.addProperty("condition", f.condition().toNbt().toString());
            o.addProperty("shopPrice", f.shopPrice());
            arr.add(o);
        }
        com.google.gson.JsonObject root = new com.google.gson.JsonObject();
        root.add("fragments", arr);
        return root.toString();
    }

    /**
     * 客户端落地：用服务端下发的整表替换本地快照。
     *
     * <p>解析失败的条目跳过；整体替换不做增量合并。空表照收（覆盖成空）。</p>
     */
    public static void applySynced(String json) {
        Map<String, Fragment> parsed = new LinkedHashMap<>();
        try {
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
            com.google.gson.JsonArray arr = root.getAsJsonArray("fragments");
            if (arr != null) {
                for (com.google.gson.JsonElement el : arr) {
                    if (!el.isJsonObject()) {
                        continue;
                    }
                    com.google.gson.JsonObject o = el.getAsJsonObject();
                    String id = GsonHelper.getAsString(o, "id");
                    String nameKey = o.has("nameKey") ? GsonHelper.getAsString(o, "nameKey") : null;
                    int shopPrice = o.has("shopPrice") ? GsonHelper.getAsInt(o, "shopPrice", 0) : 0;
                    XlEventCondition condition = XlEventCondition.EMPTY;
                    if (o.has("condition")) {
                        try {
                            condition = XlEventCondition.fromNbt(
                                    net.minecraft.nbt.TagParser.parseTag(GsonHelper.getAsString(o, "condition")));
                        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                            Xlvergilbaubles.LOGGER.warn("同步残片 {} 的 condition SNBT 解析失败，已跳过", id);
                            continue;
                        }
                    }
                    parsed.put(id, new Fragment(id, condition, nameKey, Math.max(0, shopPrice)));
                }
            }
        } catch (RuntimeException e) {
            Xlvergilbaubles.LOGGER.warn("同步残片表 JSON 解析失败，保留旧快照: {}", e.getMessage());
            return;
        }
        table = java.util.Collections.unmodifiableMap(parsed);
        Xlvergilbaubles.LOGGER.info("Synced {} record fragment(s) from server", parsed.size());
    }

    /**
     * 造一片残片栈。
     *
     * @param id 残片 id；表中不存在时返回空栈
     */
    public static ItemStack stack(String id) {
        if (!table.containsKey(id)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(XlItems.RECORD_FRAGMENT.get());
        CompoundTag tag = new CompoundTag();
        tag.putString(com.xlxyvergil.xlvergilbaubles.items.RecordFragment.TAG_FRAGMENT, id);
        stack.setTag(tag);
        return stack;
    }
}
