package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantNbt;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.variant.XlBoundVariantDefinition;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 神之键档位：从变体定义里现读，无静态表、无 reload listener、不建索引。
 *
 * <p>档位字段 {@code tier} 由 {@link XlBoundVariantDefinition} 从变体 JSON 原文里读，本枚举只做三件事：
 * 取档位、校验进化目标、限频告警。共用库不认识「档位」这个概念，也不为它保留任何字段位。</p>
 *
 * <p>缺失/类型错的 {@code tier} 由 {@link XlBoundVariantDefinition#tierOf(ResourceLocation)} 记一次 warn
 * 并返回 {@link #NONE}，此时依赖档位的效果全部不生效；{@link #NONE} 也用于「定义未装载」的情形。
 * 非本模组命名空间的变体（如 {@code xlcc:*} 枪械改装件，共用变体表跨命名空间扫描）同样返回
 * {@link #NONE}，但静默不告警 —— 它们本来就没有 {@code tier} 字段。</p>
 */
public enum KeyTier {
    T1, T2, T3, SPECIAL, NONE;

    /** 已 warn 过的键（{@code tier:<id>} / {@code evolution:<id>}），避免只读 tick 路径刷屏。 */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    /** 物品栈 → 档位；栈上没有合法变体 NBT（或定义未装载）返回 {@link #NONE}。 */
    public static KeyTier tierOf(@Nullable ItemStack stack) {
        return resolve(definitionOf(stack));
    }

    /** 该物品栈的变体是否为特殊阶。 */
    public static boolean isSpecial(@Nullable ItemStack stack) {
        return tierOf(stack) == KeyTier.SPECIAL;
    }

    /** 对查不到档位的变体只 warn 一次。非本模组命名空间的变体不告警（那不是本模组的数据）。 */
    public static void warnUnknownVariant(@Nullable ItemStack stack) {
        ItemVariantDefinition definition = definitionOf(stack);
        if (definition != null && !XlBoundVariantDefinition.isOwnVariant(definition.id())) {
            return;
        }
        warnOnce("tier:" + (definition == null ? "<no-variant>" : definition.id()),
                "定义缺失或未装载，该武器改装件无任何效果且可自由卸下（按环境事故处理）");
    }

    private static KeyTier resolve(@Nullable ItemVariantDefinition definition) {
        if (definition == null) {
            return KeyTier.NONE;
        }
        // 共用变体表跨命名空间（xlcc 的枪械改装件与本模组神之键同表），别的命名空间没有 tier 概念：
        // 不是本模组的变体直接按 NONE 处理，既不参与档位判定也不告警。
        if (!XlBoundVariantDefinition.isOwnVariant(definition.id())) {
            return KeyTier.NONE;
        }
        KeyTier tier = XlBoundVariantDefinition.tierOf(definition.id());
        if (tier == KeyTier.NONE) {
            // tierOf 自己已经对「字段缺失/非法」warn 过一次，这里只补一句后果
            warnOnce("tier:" + definition.id(), "变体没有可用档位，依赖档位的效果全部不生效");
            return KeyTier.NONE;
        }
        validateEvolution(definition, tier);
        return tier;
    }

    /** T1/T2 必须有 evolutionTarget，T3/SPECIAL 必须没有；违反只 warn 一次，不改变返回值。 */
    private static void validateEvolution(ItemVariantDefinition definition, KeyTier tier) {
        boolean expected = tier == KeyTier.T1 || tier == KeyTier.T2;
        JsonObject json = com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().rawJson(definition.id());
        String target = json != null && json.has("evolutionTarget") && !json.get("evolutionTarget").isJsonNull() ? json.get("evolutionTarget").getAsString() : null;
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
    private static ItemVariantDefinition definitionOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().find(ItemVariantNbt.readVariantId(stack));
    }
}
