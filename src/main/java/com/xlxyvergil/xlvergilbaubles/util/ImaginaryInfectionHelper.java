package com.xlxyvergil.xlvergilbaubles.util;

import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvergilbaubles.util.XlvbVariantNbt;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.registry.KeyTier;
import com.xlxyvergil.xlvergilbaubles.variant.XlBoundVariantDefinition;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 虚数侵染上限映射：按神之键档位返回目标可堆叠到的最大层数。
 *
 * <p><b>档位来源</b>：由 {@link KeyTier} 现读每份变体 JSON 的 {@code tier} 字段
 * （变体 id → T1/T2/T3/SPECIAL，终章写 {@code "special"}），<b>不再</b>读变体 JSON 的
 * {@code special} 键——那个键已从 {@code xlvlib} 的变体定义里移除。</p>
 *
 * <ul>
 *   <li>{@code T1 / T2 / T3} → 对应段的上限；</li>
 *   <li>{@code SPECIAL}（四件：天堂之火·无烬、神恩结界、黑渊白花、真我）→ {@code specialMaxLevel}，
 *       整体排在 T3 之前；</li>
 *   <li>本模组变体但 {@code tier} 缺失或非法（{@code NONE}）→ 沿用旧版「无档位 = 特殊阶」语义，
 *       同样取 {@code specialMaxLevel}；</li>
 *   <li>栈上没有合法变体 NBT，或变体命名空间不是本模组（别的模组的改装件，如 {@code xlcc:*} 枪械改装件）
 *       → 不参与档位判定，也不告警。共用变体表跨命名空间扫描，别的命名空间本来就没有 {@code tier} 字段。</li>
 * </ul>
 * 一个合法变体都未装配的攻击者按一档处理。
 */
public final class ImaginaryInfectionHelper {

    private ImaginaryInfectionHelper() {
    }

    /** 根据攻击者主手武器所装神之键的最高档位，确定对目标施加的虚数侵染允许堆叠到的最大层数。 */
    public static int resolveMaxLevel(LivingEntity attacker) {
        // 空手不扫描安装件；其余生物按实际安装件判档。
        if (attacker == null || attacker.getMainHandItem().isEmpty()) {
            return XlvbConfig.TIER1_MAX_LEVEL.get();
        }
        KeyTier[] bestTier = { null };
        int[] bestRank = { -1 };
        XlvbModLookup.forEachEquippedStack(attacker, stack -> {
            // 只有带本模组变体 NBT 的栈才参与判定：普通改装件不是「未登记的变体」，
            // 别的命名空间（xlcc 枪械改装件）的变体也不是本模组的神之键，既不判档也不告警
            XlvbVariantNbt variant = variantOf(stack);
            if (variant == null || !XlBoundVariantDefinition.isOwnVariant(variant.variantId())) {
                return;
            }
            KeyTier tier = KeyTier.tierOf(stack);
            int rank = rankOf(tier);
            if (rank > bestRank[0]) {
                bestRank[0] = rank;
                bestTier[0] = tier;
            }
        });
        if (bestTier[0] == null) {
            // 未装配任何合法变体改装件：按一档处理，避免「空手套白狼」拿到特殊阶上限
            return XlvbConfig.TIER1_MAX_LEVEL.get();
        }
        return switch (bestTier[0]) {
            case SPECIAL -> XlvbConfig.SPECIAL_MAX_LEVEL.get();
            case T3 -> XlvbConfig.TIER3_MAX_LEVEL.get();
            case T2 -> XlvbConfig.TIER2_MAX_LEVEL.get();
            case T1 -> XlvbConfig.TIER1_MAX_LEVEL.get();
            // 有合法变体但 tier 缺失或非法：沿用旧版 NONE → 特殊阶 的语义
            case NONE -> XlvbConfig.SPECIAL_MAX_LEVEL.get();
        };
    }

    /**
     * 档位排序权重：SPECIAL 必须整体高于 T3（只有 tier 字段能区分两者）；
     * 未登记（NONE）与 SPECIAL 落到同一个上限，故同权。
     */
    private static int rankOf(KeyTier tier) {
        return switch (tier) {
            case T1 -> 1;
            case T2 -> 2;
            case T3 -> 3;
            case SPECIAL, NONE -> 4;
        };
    }

    /** 该物品栈的变体 NBT；不是合法变体改装件返回 {@code null}。 */
    @Nullable
    private static XlvbVariantNbt variantOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return XlvbVariantNbt.read(stack);
    }
}
