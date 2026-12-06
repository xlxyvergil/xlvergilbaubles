package com.xlxyvergil.xlvergilbaubles.util;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.KeyTier;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 崩坏结晶的判定，以及「哪些饰品可被纠缠之缘复制」。
 *
 * <p>旧机制（12 种素材各记一次、集满换终章）已整体删除 —— 终章现在走祭坛配方，
 * 结晶只作为祭坛目标槽里的引子。这里只保留两件事：</p>
 * <ol>
 *   <li>{@link #isCrystal(ItemStack)}：是不是结晶本体；</li>
 *   <li>{@link #isReplicable(ItemStack)}：是不是「可复制饰品」——
 *       纠缠之缘复制配方用它做判定，两个 tag 覆盖逐火之蛾 12 种与神之键 12 种。</li>
 * </ol>
 *
 * <p><b>为什么 tag 只看宿主物品 id：</b>1.20.1 的 {@code ItemStack#is(TagKey)} 只比对物品 id，
 * tag 无法表达「同一宿主的第 3 档变体」。新工程把旧 74 个 id 收拢成 26 个宿主，所以两个 tag 里写的是
 * <strong>宿主物品 id</strong>：任何一个档位的该宿主物品都算。</p>
 */
public final class CollapseCrystalData {

    /** 逐火之蛾 tcc_3rd 系列对应的 12 个宿主物品。 */
    public static final TagKey<Item> TRUE_SELF_MATERIALS =
            TagKey.create(Registries.ITEM, Xlvergilbaubles.id("true_self_materials"));
    /** 神之键 tcc_tdk 系列对应的 12 个宿主物品。 */
    public static final TagKey<Item> HEIYUAN_BAIHUA_MATERIALS =
            TagKey.create(Registries.ITEM, Xlvergilbaubles.id("heiyuan_baihua_materials"));

    private CollapseCrystalData() {
    }

    /** 是不是崩坏结晶本体。 */
    public static boolean isCrystal(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == XlItems.COLLAPSE_CRYSTAL.get();
    }

    /**
     * 是不是「可复制饰品」。
     *
     * <p>两道判定：</p>
     * <ol>
     *   <li>物品在两组 tag 里（逐火之蛾 12 宿主 / 神之键 12 宿主）；</li>
     *   <li>变体档位是 <b>3 阶</b>（含 {@code special}）。</li>
     * </ol>
     *
     * <p><b>为什么要判档位：</b>{@code ItemStack#is(TagKey)} 只比对物品 id、看不见 NBT，
     * 而新工程把 74 个旧 id 收拢成 26 个宿主，T1/T2/T3 是同一个物品。不判档位的话
     * T1 也能被纠缠之缘复制 —— 旧机制里只有终阶可复制，这个语义不能丢。</p>
     *
     * <p>终章本体 {@code zhen_wo} / {@code heiyuan_baihua} 不在任何 tag 里，因此天然不可复制 ——
     * 不是特判排除，而是 tag 决定的。</p>
     */
    public static boolean isReplicable(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (!stack.is(TRUE_SELF_MATERIALS) && !stack.is(HEIYUAN_BAIHUA_MATERIALS)) {
            return false;
        }
        KeyTier tier = KeyTier.tierOf(stack);
        return tier == KeyTier.T3 || tier == KeyTier.SPECIAL;
    }
}
