package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.tcclib.variant.CurioVariantItem;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.variant.XlBoundVariantDefinition;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 神之键档位：从变体定义里现读，无静态表、无 reload listener、不建索引。
 *
 * <p>档位本身住在 {@link XlBoundVariantDefinition}（本模组私有的变体定义子类），
 * 本枚举只做三件事：取档位、校验进化目标、限频告警。共用库不认识"档位"这个概念，
 * 也不为它保留任何字段位。</p>
 *
 * <p>缺失/越界/类型错的 {@code tier} 在解析阶段就整条拒绝（变体不生效、物品装不上），
 * 所以正常情况下这里只会取到四个合法值；{@link #NONE} 只在"定义未装载"或
 * "有人绕开本模组注册的工厂、塞了基类定义"时出现。</p>
 */
public enum KeyTier {
    T1, T2, T3, SPECIAL, NONE;

    /** 已 warn 过的键（{@code tier:<id>} / {@code evolution:<id>}），避免只读 tick 路径刷屏。 */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    /** 变体 id（带不带命名空间均可）→ 档位；查不到定义返回 {@link #NONE}。 */
    public static KeyTier tierOf(@Nullable String variantId) {
        String id = normalizeId(variantId);
        return id == null ? KeyTier.NONE : resolve(VariantDatapackSource.get(id));
    }

    /** 物品栈 → 档位；栈上没有合法变体 NBT（或定义未装载）返回 {@link #NONE}。 */
    public static KeyTier tierOf(@Nullable ItemStack stack) {
        return resolve(definitionOf(stack));
    }

    /** 该物品栈的变体是否为特殊阶。 */
    public static boolean isSpecial(@Nullable ItemStack stack) {
        return tierOf(stack) == KeyTier.SPECIAL;
    }

    /** 等价旧实现的「档位表整体没装载」：一个变体定义都没有（数据包缺失或全部解析失败）。 */
    public static boolean isTableEmpty() {
        return VariantDatapackSource.all().isEmpty();
    }

    /** 对查不到档位的变体只 warn 一次。 */
    public static void warnUnknownVariant(@Nullable ItemStack stack) {
        VariantDefinition definition = definitionOf(stack);
        warnOnce("tier:" + (definition == null ? "<no-variant>" : definition.id()),
                "定义缺失或未装载，该饰品按「不可直接卸下」处理");
    }

    private static KeyTier resolve(@Nullable VariantDefinition definition) {
        if (definition == null) {
            return KeyTier.NONE;
        }
        if (!(definition instanceof XlBoundVariantDefinition bound)) {
            // 只有本模组注册的工厂会构造变体定义；走到这里说明工厂没换上，或有人绕开了它
            warnOnce("tier:" + definition.id(), "定义不是 XlBoundVariantDefinition（工厂未注册？）");
            return KeyTier.NONE;
        }
        KeyTier tier = bound.tier();
        validateEvolution(bound, tier);
        return tier;
    }

    /** T1/T2 必须有 evolutionTarget，T3/SPECIAL 必须没有；违反只 warn 一次，不改变返回值。 */
    private static void validateEvolution(XlBoundVariantDefinition definition, KeyTier tier) {
        boolean expected = tier == KeyTier.T1 || tier == KeyTier.T2;
        String target = definition.evolutionTarget();
        boolean present = target != null && !target.isBlank();
        if (expected == present) {
            return;
        }
        if (expected) {
            warnOnce("evolution:" + definition.id(),
                    "档位为 " + tier + "，缺少 evolutionTarget（T1/T2 必须指向同系列下一档）");
        } else {
            warnOnce("evolution:" + definition.id(),
                    "档位为 " + tier + "，却有 evolutionTarget=" + target + "（T3/special 不该有进化目标）");
        }
    }

    private static void warnOnce(String key, String detail) {
        if (WARNED.add(key)) {
            Xlvergilbaubles.LOGGER.warn("变体 {}：{}；本条只提示一次", key, detail);
        }
    }

    @Nullable
    private static VariantDefinition definitionOf(@Nullable ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : CurioVariantItem.definitionOf(stack);
    }

    /** 去掉命名空间：{@code xlvergilbaubles:zhen_wo} 与 {@code zhen_wo} 等价；空白返回 {@code null}。 */
    @Nullable
    private static String normalizeId(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String id = raw.trim();
        int colon = id.indexOf(':');
        id = (colon >= 0 ? id.substring(colon + 1) : id).trim();
        return id.isEmpty() ? null : id;
    }
}
