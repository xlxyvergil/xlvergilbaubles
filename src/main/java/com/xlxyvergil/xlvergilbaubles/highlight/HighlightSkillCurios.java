package com.xlxyvergil.xlvergilbaubles.highlight;

import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvergilbaubles.util.ItemVariantKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 「探索高亮」的佩戴判定：<b>按变体 id</b>，不按物品 id。
 *
 * <p>本工程是「26 个宿主物品 + NBT 变体」模型，Pado 系列三档
 * （{@code pado_philipis} → {@code lueji_zhi_shou} → {@code kongmeng}）共用宿主物品
 * {@code xlvergilbaubles:pado_philipis}。因此 {@code ForgeRegistries.ITEMS.getKey(...)}
 * 在三档上返回同一个 id，拿它判「戴没戴」等于把三档混成一件 —— 旧工程按物品类判定
 * （三个独立类）之所以成立，是因为那边三档是三个注册物品。这里改用变体 id 判定。</p>
 *
 * <p>取值链：{@link ItemVariantKey#of(ItemStack)}（带命名空间）→
 * {@link #hasEquipped(Player, String)}（逐个比对已佩戴 stack 的变体 id）。
 * 两者都是双端安全的，不带任何 {@code @OnlyIn(Dist.CLIENT)} 类型。</p>
 *
 * <p><b>为什么自带 {@code hasEquipped}</b>：它原来在已删除的
 * {@code evolution.XlAchievementMatcher} 里，而本类是成就链之外唯一的调用方（调试命令里的
 * 同名调用随成就一起删了），所以就近落在本类，不再为一个判定新开 util 类。</p>
 */
public final class HighlightSkillCurios {

    /** 三档变体 id（数据包 {@code data/xlvergilbaubles/curio_variants/} 里的文件名即 id）。 */
    public static final List<String> VARIANT_IDS = List.of(
            "xlvergilbaubles:pado_philipis",
            "xlvergilbaubles:lueji_zhi_shou",
            "xlvergilbaubles:kongmeng");

    private HighlightSkillCurios() {
    }

    /** 该变体 id 是否属于 Pado 高亮系列（容忍裸路径 / 大小写命名空间写法差异）。 */
    public static boolean matchesVariantId(@Nullable String variantId) {
        if (variantId == null || variantId.isBlank()) {
            return false;
        }
        String bare = ItemVariantKey.normalize(variantId);
        for (String id : VARIANT_IDS) {
            if (ItemVariantKey.normalize(id).equalsIgnoreCase(bare)) {
                return true;
            }
        }
        return false;
    }

    /** 该 stack 是否属于 Pado 高亮系列（按变体 id，无变体 NBT 时按物品 id 回落）。 */
    public static boolean matches(@Nullable ItemStack stack) {
        return matchesVariantId(ItemVariantKey.of(stack));
    }

    /** 玩家当前是否佩戴着 Pado 系列三档之一。 */
    public static boolean isWorn(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        for (String variantId : VARIANT_IDS) {
            if (hasEquipped(player, variantId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 玩家是否佩戴了指定变体（逐字搬自已删除的 {@code XlAchievementMatcher#hasEquipped}）。
     *
     * <p>只比变体 NBT，<b>不走物品 id 回落</b>：没有变体 NBT 的 stack 返回 {@code null}，
     * 不能因为「宿主物品恰好同 id」就算命中（否则三档又会混成一件）。</p>
     */
    private static boolean hasEquipped(Player player, String variantId) {
        String expected = ItemVariantKey.normalize(variantId);
        for (ItemStack stack : XlvbModLookup.equippedStacks(player)) {
            if (!ItemVariantKey.hasVariant(stack)) {
                continue;
            }
            String actual = ItemVariantKey.of(stack);
            if (actual != null && (actual.equals(expected) || ItemVariantKey.normalize(actual).equals(expected))) {
                return true;
            }
        }
        return false;
    }
}
