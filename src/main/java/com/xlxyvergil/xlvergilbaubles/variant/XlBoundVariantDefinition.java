package com.xlxyvergil.xlvergilbaubles.variant;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.KeyTier;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 神之键的变体定义：在共用库的 {@link VariantDefinition} 之上，加上本模组私有的 {@link KeyTier 档位}。
 *
 * <p><b>为什么是子类而不是让库记住这个字段</b>：档位是 xlvb 独有的语义，tcc 的裂罅没有"阶"这回事。
 * 共用库若替我们保存 {@code tier}（例如做一个通用字段袋），等于把内容模组的私有概念写进公共类型；
 * 而 {@code tcc} 只要看到公共类型上有这个入口，就得靠约定不去碰它。所以私有字段留在本子类，
 * 由 {@link VariantDatapackSource#registerDefinitionFactory} 挂进装载流程 —— 库既不懂它，也不为它留位。</p>
 *
 * <p><b>校验策略（内置数据包，从严）</b>：{@code tier} 缺失或非法 → <b>整条拒绝</b>
 * （返回 {@code null}，该变体不生效、物品装不上），并 warn。不做"缺省按 T1 处理"这类兜底 ——
 * 数据错就该立刻暴露，而不是带错数值继续跑。</p>
 *
 * <p>进化目标的一致性（T1/T2 必须有、T3/special 必须没有）由 {@link KeyTier} 在读取时校验：
 * 那里能拿到档位，而档位是解析完之后才知道的，放在本类里会变成两段式校验。</p>
 */
public final class XlBoundVariantDefinition extends VariantDefinition {

    /** 变体 JSON 里本模组私有的档位字段名。 */
    public static final String TIER_KEY = "tier";

    /** 已 warn 过的变体 id，避免每次重载都刷同一条。 */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private final KeyTier tier;

    private XlBoundVariantDefinition(VariantDefinition base, KeyTier tier) {
        super(base);
        this.tier = tier;
    }

    /** 本变体所属档位；不会返回 {@code null}（{@link KeyTier#NONE} 表示解析失败，此时本对象不会被构造出来）。 */
    public KeyTier tier() {
        return this.tier;
    }

    /**
     * 装载入口：先按共用库规则解析基类字段，再解析私有档位。
     *
     * @return 解析成功返回本类实例；基类字段非法或档位缺失/非法时返回 {@code null}（调用方跳过该条）
     */
    @Nullable
    public static VariantDefinition parse(ResourceLocation id, JsonObject json) {
        VariantDefinition base = VariantDefinition.fromJson(id, json);
        if (base == null) {
            return null;
        }
        JsonElement element = json.get(TIER_KEY);
        KeyTier tier = parseTier(element);
        if (tier == KeyTier.NONE) {
            if (WARNED.add(id.toString())) {
                Xlvergilbaubles.LOGGER.warn("变体 {} 的 {} 字段缺失或非法（读到：{}），已整条拒绝；"
                        + "合法写法：数字 1/2/3，或用字符串 \"special\" 表示终章", id, TIER_KEY, element);
            }
            return null;
        }
        return new XlBoundVariantDefinition(base, tier);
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
