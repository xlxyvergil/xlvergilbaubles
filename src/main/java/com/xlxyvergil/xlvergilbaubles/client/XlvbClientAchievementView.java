package com.xlxyvergil.xlvergilbaubles.client;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.network.SyncAchievementDefinitionsS2CPacket;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 成就 / 进化定义的客户端<b>只读快照</b>（服务端权威）。
 *
 * <p>服务端下发 {@code config/xlvergilbaubles/achievement_definitions.json} 的原文
 * （{@link SyncAchievementDefinitionsS2CPacket}），客户端只把「进化路径」抽出来供 JEI 展示 ——
 * 触发条件、奖励发放全在服务端，客户端不参与判定，也不写任何文件。</p>
 *
 * <p>三条硬约束（与 {@link XlvbClientLinks} 同一套降级策略）：</p>
 * <ul>
 *   <li><b>解析失败保留旧快照</b>：一份畸形包不该把 JEI 的进化路径清空；</li>
 *   <li><b>版本不符直接丢</b>：混搭版本时显示过期路径好于显示错位字段；</li>
 *   <li><b>绝不抛</b>：这个类在渲染/JEI 线程被读，任何异常都会崩客户端。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class XlvbClientAchievementView {

    /**
     * 一条进化路径（主链或联动链）。
     *
     * @param achievement 解锁这条路径的成就 id；联动链没有独立成就，为 null
     * @param from        源变体 id
     * @param to          目标变体 id
     */
    public record EvolutionEdge(@Nullable String achievement, String from, String to) {
    }

    /** 当前快照（不可变，保持服务端文件顺序：36 条主链 + 12 条联动）。 */
    private static volatile List<EvolutionEdge> edges = List.of();

    /** 是否收到过任意一份合法快照。 */
    private static volatile boolean synced;

    /** 同一类错误只 warn 一次，避免断线重连刷屏。 */
    private static volatile boolean warned;

    private XlvbClientAchievementView() {
    }

    /** 网络线程调用：解析文本并替换快照。 */
    public static void applySynced(String json, int formatVersion) {
        if (formatVersion != SyncAchievementDefinitionsS2CPacket.FORMAT_VERSION) {
            warnOnce("achievement definition sync ignored: format version " + formatVersion + " (expected "
                    + SyncAchievementDefinitionsS2CPacket.FORMAT_VERSION + ")");
            return;
        }
        // tooltip 需要完整的 trigger/conditions（本类只抽进化边），同一份文本喂给
        // XlvbClientAchievements 解析成定义表；两条消费路径互不影响，失败各自兜底。
        XlvbClientAchievements.applySynced(json, formatVersion);
        List<EvolutionEdge> parsed = parseEdges(json);
        if (parsed == null) {
            warnOnce("malformed achievement definition snapshot ignored");
            return;
        }
        edges = List.copyOf(parsed);
        synced = true;
    }

    /** 当前进化路径（未同步时为空表，调用方可回落到 jar 内种子）。 */
    public static List<EvolutionEdge> edges() {
        return edges;
    }

    /** 是否已收到过合法快照（用来区分「服务端说没有进化链」与「还没同步」）。 */
    public static boolean isSynced() {
        return synced;
    }

    /** 退出世界 / 断线时清空，避免把上一个服务端的定义带进下一个世界。 */
    public static void clear() {
        edges = List.of();
        synced = false;
        warned = false;
        XlvbClientAchievements.clear();
    }

    /**
     * 从一整份定义 JSON 里抽出进化路径；JSON 坏 / 根不是对象时返回 {@code null}。
     *
     * <p>同时供 JEI 读 jar 内种子使用 —— 那条路径上的文本与网络载荷同构。</p>
     *
     * <p>兼容两种根形态：带 {@code achievements} 外层（旧版单文件形态），或根就是扁平 map。</p>
     */
    @Nullable
    public static List<EvolutionEdge> parseEdges(String json) {
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (parsed == null || !parsed.isJsonObject()) {
                return null;
            }
            root = parsed.getAsJsonObject();
        } catch (RuntimeException exception) {
            return null;
        }
        JsonObject achievements = asObject(root.get("achievements"));
        if (achievements == null) {
            achievements = root;
        }
        List<EvolutionEdge> out = new ArrayList<>();
        for (var entry : achievements.entrySet()) {
            JsonObject definition = asObject(entry.getValue());
            if (definition == null) {
                continue;
            }
            JsonObject reward = asObject(definition.get("reward"));
            if (reward == null || !"evolve".equals(string(reward, "type"))) {
                continue;
            }
            String from = string(reward, "item");
            String to = string(reward, "to");
            if (from == null || from.isBlank() || to == null || to.isBlank()) {
                continue;
            }
            out.add(new EvolutionEdge(entry.getKey(), from, to));
            // 联动链：来源是 linkedEvolves[].item，没有独立成就
            JsonArray linked = asArray(reward.get("linkedEvolves"));
            if (linked == null) {
                continue;
            }
            for (JsonElement linkElement : linked) {
                JsonObject link = asObject(linkElement);
                if (link == null) {
                    continue;
                }
                String linkFrom = string(link, "item");
                String linkTo = string(link, "to");
                if (linkFrom == null || linkTo == null) {
                    continue;
                }
                out.add(new EvolutionEdge(null, linkFrom, linkTo));
            }
        }
        return out;
    }

    private static void warnOnce(String message) {
        if (!warned) {
            warned = true;
            Xlvergilbaubles.LOGGER.warn("[achievements] {}", message);
        }
    }

    // ------------------------------------------------------------------ JSON 小工具

    @Nullable
    private static JsonObject asObject(@Nullable JsonElement element) {
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    @Nullable
    private static JsonArray asArray(@Nullable JsonElement element) {
        return element != null && element.isJsonArray() ? element.getAsJsonArray() : null;
    }

    @Nullable
    private static String string(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        return element.getAsString();
    }
}
