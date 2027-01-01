package com.xlxyvergil.xlvergilbaubles.variant;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.KeyTier;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 神之键变体的私有字段 {@link #TIER_KEY 档位} 的读取器。
 *
 * <p><b>为什么不在共用库里解析</b>：档位是 xlvb 独有的语义，tcc 的裂罅没有「阶」这回事。
 * 共用库只把变体 JSON 的<b>原文</b>留着（{@link ItemVariantDatapackSource#rawJson(ResourceLocation)}），
 * 由本模组自己取自己解读 —— 库既不懂它，也不为它留位，更不需要任何模组往库里登记解析钩子。</p>
 *
 * <p><b>校验策略（内置数据包，从严）</b>：{@code tier} 缺失或非法 → 返回 {@link KeyTier#NONE}
 * （该变体在本模组眼里等同于「没有档位」，依赖档位的效果全部不生效），并只 warn 一次。
 * 不做「缺省按 T1 处理」这类兜底 —— 数据错就该立刻暴露。</p>
 *
 * <p><b>归属过滤</b>：共用变体表跨命名空间扫描（{@code data/<ns>/weapon_mods/*.json}），
 * 表里同时装着本模组神之键（{@code xlvergilbaubles:*}）与别的模组（如 {@code xlcc:*}）的变体。
 * {@code tier} 是本模组私有字段，别的命名空间缺它是正常现象 —— 因此命名空间不是本模组的变体
 * 一律按「不归本模组管」处理：返回 {@link KeyTier#NONE} 且<b>不告警</b>。</p>
 *
 * <p>进化目标的一致性（T1/T2 必须有、T3/special 必须没有）由 {@link KeyTier} 在读取时校验，
 * 那里能同时拿到档位与定义本体。</p>
 */
public final class XlBoundVariantDefinition {

    /** 变体 JSON 里本模组私有的档位字段名。 */
    public static final String TIER_KEY = "tier";

    /** 已 warn 过的变体 id，避免每次重载/每次 tick 都刷同一条。 */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private XlBoundVariantDefinition() {
    }

    /**
     * 该变体 id 是否属于本模组命名空间。只有本模组的变体才受 {@code tier} 字段约束。
     *
     * @param variantId 变体 id；{@code null} 返回 {@code false}
     */
    public static boolean isOwnVariant(@Nullable ResourceLocation variantId) {
        return variantId != null && Xlvergilbaubles.MODID.equals(variantId.getNamespace());
    }

    /**
     * 读某个变体的档位。
     *
     * @param variantId 变体 id（= 数据包文件路径）；{@code null}、非本模组命名空间或定义不存在时
     *                  返回 {@link KeyTier#NONE}（非本模组变体不告警）
     * @return 解析出的档位；字段缺失/类型不对时返回 {@link KeyTier#NONE}
     */
    public static KeyTier tierOf(@Nullable ResourceLocation variantId) {
        // 别的命名空间（xlcc 枪械改装件等）没有 tier 概念，不是数据错误，静默返回 NONE
        if (!isOwnVariant(variantId)) {
            return KeyTier.NONE;
        }
        JsonObject json = com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().rawJson(variantId);
        if (json == null) {
            return KeyTier.NONE;
        }
        JsonElement element = json.get(TIER_KEY);
        KeyTier tier = parseTier(element);
        if (tier == KeyTier.NONE && WARNED.add(variantId.toString())) {
            Xlvergilbaubles.LOGGER.warn("变体 {} 的 {} 字段缺失或非法（读到：{}），依赖档位的效果不会生效；"
                    + "合法写法：数字 1/2/3，或用字符串 \"special\" 表示终章", variantId, TIER_KEY, element);
        }
        return tier;
    }

    /** 严格按类型解析：数字 1/2/3 → T1/T2/T3，字符串 {@code "special"} → SPECIAL，其余 NONE。 */
    public static KeyTier parseTier(@Nullable JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return KeyTier.NONE;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isString()) {
            return "special".equalsIgnoreCase(primitive.getAsString().trim()) ? KeyTier.SPECIAL : KeyTier.NONE;
        }
        if (!primitive.isNumber()) {
            return KeyTier.NONE;
        }
        return switch (primitive.getAsString().trim()) {
            case "1" -> KeyTier.T1;
            case "2" -> KeyTier.T2;
            case "3" -> KeyTier.T3;
            default -> KeyTier.NONE;
        };
    }
}
