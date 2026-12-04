package com.xlxyvergil.xlvergilbaubles.util;

import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.variant.CurioVariantItem;
import com.xlxyvergil.tcclib.variant.VariantNbt;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.registry.KeyTierRegistry;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 虚数侵染上限映射：按神之键档位返回目标可堆叠到的最大层数。
 *
 * <p><b>档位来源（S6 起）</b>：档位规则属于本模组，由 {@link KeyTierRegistry} 从
 * {@code data/<ns>/key_tiers.json} 加载（变体 id → T1/T2/T3/SPECIAL），<b>不再</b>读变体 JSON 的
 * {@code special} 键——那个键已从 {@code tcclib} 的变体定义里移除。</p>
 *
 * <ul>
 *   <li>{@code T1 / T2 / T3} → 对应段的上限；</li>
 *   <li>{@code SPECIAL}（四件：天堂之火·无烬、神恩结界、黑渊白花、真我）→ {@code specialMaxLevel}，
 *       整体排在 T3 之前；</li>
 *   <li>{@code NONE}（有合法变体 NBT 但没在 key_tiers 里登记）→ 沿用旧版「无档位 = 特殊阶」语义，
 *       同样取 {@code specialMaxLevel}；</li>
 *   <li>栈上没有合法变体 NBT（不是本 mod 的变体饰品，或 NBT 损坏）→ 不参与档位判定。</li>
 * </ul>
 * 一个合法变体都没戴的攻击者按一档处理。
 */
public final class ImaginaryInfectionHelper {

    private ImaginaryInfectionHelper() {
    }

    /** 根据攻击者身上已装备神之键的最高档位，确定对目标施加的虚数侵染允许堆叠到的最大层数。 */
    public static int resolveMaxLevel(LivingEntity attacker) {
        // 神之键仅玩家/女仆可佩戴，非佩戴者直接返回默认档位，免去槽位扫描
        if (attacker == null || !MaidCompat.isPlayerOrMaid(attacker)) {
            return XlvbConfig.TIER1_MAX_LEVEL.get();
        }
        KeyTierRegistry.KeyTier[] bestTier = { null };
        int[] bestRank = { -1 };
        CurioSearchHelper.forEachEquippedStack(attacker, stack -> {
            // 只有带合法变体 NBT 的栈才参与判定：普通饰品不是「未登记的变体」
            if (variantOf(stack) == null) {
                return;
            }
            KeyTierRegistry.KeyTier tier = KeyTierRegistry.tierOf(stack);
            int rank = rankOf(tier);
            if (rank > bestRank[0]) {
                bestRank[0] = rank;
                bestTier[0] = tier;
            }
        });
        if (bestTier[0] == null) {
            // 没戴任何合法变体饰品：按一档处理，避免「空手套白狼」拿到特殊阶上限
            return XlvbConfig.TIER1_MAX_LEVEL.get();
        }
        return switch (bestTier[0]) {
            case SPECIAL -> XlvbConfig.SPECIAL_MAX_LEVEL.get();
            case T3 -> XlvbConfig.TIER3_MAX_LEVEL.get();
            case T2 -> XlvbConfig.TIER2_MAX_LEVEL.get();
            case T1 -> XlvbConfig.TIER1_MAX_LEVEL.get();
            // 有合法变体但未在 key_tiers 登记：沿用旧版 NONE → 特殊阶 的语义
            case NONE -> XlvbConfig.SPECIAL_MAX_LEVEL.get();
        };
    }

    /**
     * 档位排序权重：SPECIAL 必须整体高于 T3（只有档位表能区分两者）；
     * 未登记（NONE）与 SPECIAL 落到同一个上限，故同权。
     */
    private static int rankOf(KeyTierRegistry.KeyTier tier) {
        return switch (tier) {
            case T1 -> 1;
            case T2 -> 2;
            case T3 -> 3;
            case SPECIAL, NONE -> 4;
        };
    }

    /** 该物品栈的变体 NBT；不是合法变体饰品返回 {@code null}。 */
    @Nullable
    private static VariantNbt variantOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return CurioVariantItem.variantOf(stack);
    }
}
