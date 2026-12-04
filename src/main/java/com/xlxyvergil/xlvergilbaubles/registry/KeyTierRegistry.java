package com.xlxyvergil.xlvergilbaubles.registry;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.tcclib.variant.CurioVariantItem;
import com.xlxyvergil.tcclib.variant.VariantNbt;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AddReloadListenerEvent;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 神之键档位表：变体 id（不带命名空间）→ 1/2/3/特殊 阶。
 *
 * <p><b>归属：</b>档位（{@code key_tiers}）是本模组独有的游戏规则，属于 xlvergilbaubles，
 * 不进共享库 {@code tcclib}——{@code tcclib} 的变体定义只描述一个变体本身，
 * 不知道「键的档位」这个概念，也不读 {@code key_tiers.json}。</p>
 *
 * <p><b>数据：</b>扫描 {@code data/<任意 namespace>/key_tiers/<任意名>.json}，合并各命名空间的
 * {@code tiers} 对象；结构为
 * {@code {"tiers": {"1": [...], "2": [...], "3": [...], "special": [...]}}}，
 * 条目值是<b>变体 id</b>（与 {@link VariantNbt#variantId()} 同源，写成带命名空间的形态
 * {@code xlvergilbaubles:zhen_wo} 也能识别，解析时统一去掉命名空间）。</p>
 *
 * <p><b>注册：</b>{@link AddReloadListenerEvent} <b>不是</b> {@code IModBusEvent}，必须挂在
 * game bus（{@code MinecraftForge.EVENT_BUS}）上；挂 mod bus 会永远收不到且不报错。
 * 按约束由 {@link Xlvergilbaubles} 构造器统一订阅，本类不写 {@code @Mod.EventBusSubscriber}。</p>
 *
 * <p><b>容错：</b>文件缺失、JSON 坏、结构不对一律只 warn，并把表清空——此时所有
 * {@link #tierOf} 返回 {@link KeyTier#NONE}，绝不把异常抛进数据包重载链路
 * （{@link SimpleJsonResourceReloadListener} 在主线程 apply，抛异常会让整个重载失败）。</p>
 */
public final class KeyTierRegistry extends SimpleJsonResourceReloadListener {

    /** 数据包内目录名（数据文件即 {@code data/<ns>/key_tiers/<任意名>.json}）。 */
    public static final String DIRECTORY = "key_tiers";

    /** 唯一的加载源；由 {@link #onAddReloadListener(AddReloadListenerEvent)} 挂到 game bus。 */
    public static final KeyTierRegistry INSTANCE = new KeyTierRegistry();

    /** 变体 id（已去命名空间）→ 档位；未装载时为空表。 */
    private static volatile Map<String, KeyTier> tiers = Collections.emptyMap();

    private KeyTierRegistry() {
        super(new Gson(), DIRECTORY);
    }

    /** {@link AddReloadListenerEvent} 回调；<b>必须由 game bus 触发</b>（见类注释）。 */
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(INSTANCE);
    }

    // ------------------------------------------------------------------ 加载

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<String, KeyTier> merged = new LinkedHashMap<>();
        try {
            // TreeMap 保证多文件合并顺序在多次重载间稳定（冲突时先读到的生效）
            for (Map.Entry<ResourceLocation, JsonElement> entry : new TreeMap<>(objects).entrySet()) {
                mergeFile(entry.getKey(), entry.getValue(), merged);
            }
        } catch (RuntimeException exception) {
            // 兜底：Gson 异常、栈溢出之类都别让重载崩掉，本表按空表处理
            Xlvergilbaubles.LOGGER.warn("key_tiers 解析时发生异常，本次按空表处理：{}", exception.toString());
            merged = new LinkedHashMap<>();
        }
        tiers = Collections.unmodifiableMap(merged);

        if (merged.isEmpty()) {
            Xlvergilbaubles.LOGGER.warn(
                    "未装载任何档位条目（data/<ns>/key_tiers/<任意名>.json 缺失或为空），所有档位查询返回 NONE");
            return;
        }
        Xlvergilbaubles.LOGGER.info("档位表已装载：{} 条（T1={} / T2={} / T3={} / SPECIAL={}）",
                merged.size(),
                count(merged, KeyTier.T1), count(merged, KeyTier.T2),
                count(merged, KeyTier.T3), count(merged, KeyTier.SPECIAL));
    }

    private static void mergeFile(ResourceLocation fileId, @Nullable JsonElement element,
                                  Map<String, KeyTier> out) {
        if (element == null || !element.isJsonObject()) {
            Xlvergilbaubles.LOGGER.warn("档位文件 {} 不是 JSON 对象，已跳过", fileId);
            return;
        }
        JsonElement tiersElement = element.getAsJsonObject().get("tiers");
        if (tiersElement == null || !tiersElement.isJsonObject()) {
            Xlvergilbaubles.LOGGER.warn("档位文件 {} 缺少 tiers 对象，已跳过", fileId);
            return;
        }
        JsonObject groups = tiersElement.getAsJsonObject();
        for (Map.Entry<String, JsonElement> group : groups.entrySet()) {
            KeyTier tier = parseTier(group.getKey());
            if (tier == KeyTier.NONE) {
                Xlvergilbaubles.LOGGER.warn("档位文件 {} 里有未知档位键 '{}'，已跳过该组",
                        fileId, group.getKey());
                continue;
            }
            JsonElement value = group.getValue();
            if (value == null || !value.isJsonArray()) {
                Xlvergilbaubles.LOGGER.warn("档位文件 {} 的 '{}' 组不是数组，已跳过该组",
                        fileId, group.getKey());
                continue;
            }
            for (JsonElement element0 : value.getAsJsonArray()) {
                if (element0 == null || !element0.isJsonPrimitive()
                        || !element0.getAsJsonPrimitive().isString()) {
                    Xlvergilbaubles.LOGGER.warn("档位文件 {} 的 '{}' 组里有非字符串条目，已跳过该条",
                            fileId, group.getKey());
                    continue;
                }
                String variantId = normalizeId(element0.getAsString());
                if (variantId == null) {
                    continue;
                }
                KeyTier previous = out.putIfAbsent(variantId, tier);
                if (previous != null && previous != tier) {
                    Xlvergilbaubles.LOGGER.warn("变体 {} 的档位在多处登记冲突（{} 与 {}），保留先读到的",
                            variantId, previous, tier);
                }
            }
        }
    }

    private static int count(Map<String, KeyTier> source, KeyTier tier) {
        int total = 0;
        for (KeyTier value : source.values()) {
            if (value == tier) {
                total++;
            }
        }
        return total;
    }

    // ------------------------------------------------------------------ 查询

    /** 变体 id → 档位；未登记/参数非法返回 {@link KeyTier#NONE}。 */
    public static KeyTier tierOf(@Nullable String variantId) {
        String normalized = normalizeId(variantId);
        if (normalized == null) {
            return KeyTier.NONE;
        }
        return tiers.getOrDefault(normalized, KeyTier.NONE);
    }

    /**
     * 物品栈 → 档位：先经 {@link CurioVariantItem#variantOf(ItemStack)} 取变体 NBT，
     * 再按变体 id 查表。不是本模组的变体饰品（或 NBT 损坏）返回 {@link KeyTier#NONE}。
     */
    public static KeyTier tierOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return KeyTier.NONE;
        }
        VariantNbt variant = CurioVariantItem.variantOf(stack);
        return variant == null ? KeyTier.NONE : tierOf(variant.variantId());
    }

    /** 档位表是否为空（数据包缺失、JSON 坏、结构不对时为 true）。 */
    public static boolean isTableEmpty() {
        return tiers.isEmpty();
    }

    /** 已经 warn 过的未知变体 id；避免只读 tick 路径上每次查询都刷一条日志。 */
    private static final Set<String> ALREADY_WARNED = ConcurrentHashMap.newKeySet();

    /**
     * 对一个查不到档位的变体只 warn 一次，避免只读 tick 路径上刷屏。
     *
     * <p>用于区分「表整体没装载」与「表正常但这个变体 id 没登记」两种 {@link KeyTier#NONE}：
     * 前者是环境事故（应放行），后者是数据缺口（应保守锁住），后者必须被看见——但也只看见一次。</p>
     */
    public static void warnUnknownVariant(@Nullable ItemStack stack) {
        VariantNbt variant = stack == null || stack.isEmpty() ? null : CurioVariantItem.variantOf(stack);
        String variantId = variant == null ? null : variant.variantId();
        String key = variantId == null || variantId.isBlank() ? "<no-variant>" : variantId;
        if (ALREADY_WARNED.add(key)) {
            Xlvergilbaubles.LOGGER.warn(
                    "变体 {} 未在 key_tiers 档位表中登记（data/<ns>/key_tiers/<任意名>.json），"
                            + "该饰品按「不可直接卸下」处理；本条只提示一次",
                    key);
        }
    }

    /** 该变体 id 是否为特殊阶（{@code key_tiers} 的 {@code special} 组）。 */
    public static boolean isSpecial(@Nullable String variantId) {
        return tierOf(variantId) == KeyTier.SPECIAL;
    }

    /** 该物品栈的变体是否为特殊阶。 */
    public static boolean isSpecial(@Nullable ItemStack stack) {
        return tierOf(stack) == KeyTier.SPECIAL;
    }

    // ------------------------------------------------------------------ 小工具

    /**
     * 变体 id 去掉命名空间后的小写无关比对键：{@code xlvergilbaubles:zhen_wo} 与 {@code zhen_wo}
     * 都归一为 {@code zhen_wo}；空白或空串返回 {@code null}。
     */
    @Nullable
    private static String normalizeId(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        int colon = trimmed.indexOf(':');
        if (colon >= 0) {
            trimmed = trimmed.substring(colon + 1).trim();
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static KeyTier parseTier(@Nullable String key) {
        if (key == null) {
            return KeyTier.NONE;
        }
        return switch (key.trim().toLowerCase(Locale.ROOT)) {
            case "1" -> KeyTier.T1;
            case "2" -> KeyTier.T2;
            case "3" -> KeyTier.T3;
            case "special" -> KeyTier.SPECIAL;
            default -> KeyTier.NONE;
        };
    }

    /** 档位枚举：{@code T1}/{@code T2}/{@code T3} 为常规三档，{@code SPECIAL} 为特殊阶，{@code NONE} 为未登记。 */
    public enum KeyTier {
        T1,
        T2,
        T3,
        SPECIAL,
        NONE
    }
}
