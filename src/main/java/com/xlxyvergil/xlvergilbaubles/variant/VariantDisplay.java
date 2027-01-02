package com.xlxyvergil.xlvergilbaubles.variant;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbVariantNbt;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 变体宿主的「预览栈」工具。
 *
 * <p><b>为什么需要</b>：祭坛配方为了「任意变体通吃」，{@code target} / {@code result} 只写
 * {@code item} + {@code eventCond}，不带 {@code xlvlib_variant}。这类裸栈在游戏里
 * 会被变体系统判成「数据缺失，此物品无效」（{@code tooltip.xlvlib.invalid_variant}），
 * JEI 预览、祭坛界面的虚影都长这样。真实合成不受影响（产物会继承祭坛槽里那件改装件的
 * 变体），只有「拿给人看」的栈需要补一个合法变体。</p>
 *
 * <p>补的变体固定取基础击杀变体 {@code event_kill}：它没有出厂限定、图标是通用的计数
 * 素材，最贴近「任意变体」的语义。数据包把它删掉时退回原栈，不做任何猜测。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code ItemStack#hasTag/getTag/setTag} 已删除 ——
 * 「栈上有没有变体」改问 {@link XlvbVariantNbt#read}（读 {@code minecraft:custom_data}），
 * 写额外 NBT 一律走 {@link ItemNbtHelper#updateTag}。</p>
 */
public final class VariantDisplay {

    /** 预览用的兜底变体 id；必须是「无出厂限定」的基础变体。 */
    private static final String DEFAULT_VARIANT_PATH = "event_kill";

    private VariantDisplay() {
    }

    /**
     * 给缺 {@code xlvlib_variant} 的变体宿主补一个有效变体，再把 {@code extra} 合上去。
     *
     * <p>不是变体宿主、或者原栈已经带变体时，行为等同 {@code new ItemStack(item) + extra}。</p>
     *
     * @param item  宿主物品
     * @param extra 要写进栈的额外 NBT；可为 {@code null}
     * @return 供展示用的栈（永不返回空栈，除非 {@code item} 为空）
     */
    public static ItemStack displayStack(Item item, @Nullable CompoundTag extra) {
        if (item == null) {
            return ItemStack.EMPTY;
        }
        ItemStack plain = new ItemStack(item);
        if (!(item instanceof com.xlxyvergil.xlvlib.weapon.api.WeaponModItem)) {
            mergeInto(plain, extra);
            return plain;
        }
        // 已经带变体的栈原样合并：补变体只会覆盖掉数据包里真正写的那一份。
        if (XlvbVariantNbt.read(plain) != null) {
            mergeInto(plain, extra);
            return plain;
        }
        ItemStack withVariant = ItemVariantStacks.of(item, Xlvergilbaubles.id(DEFAULT_VARIANT_PATH));
        if (withVariant.isEmpty()) {
            mergeInto(plain, extra);
            return plain;
        }
        mergeInto(withVariant, extra);
        return withVariant;
    }

    /** 把 {@code extra} 合进栈；{@code extra} 为空时什么也不做（不改动栈本身）。 */
    private static void mergeInto(ItemStack stack, @Nullable CompoundTag extra) {
        if (stack.isEmpty() || extra == null || extra.isEmpty()) {
            return;
        }
        CompoundTag written = extra.copy();
        if (written.contains(XlvbVariantNbt.KEY_VARIANT) && !written.contains(XlvbVariantNbt.KEY_SERIES)) {
            net.minecraft.resources.ResourceLocation variant = net.minecraft.resources.ResourceLocation.tryParse(
                    written.getString(XlvbVariantNbt.KEY_VARIANT));
            var header = com.xlxyvergil.xlvlib.weapon.api.WeaponModHosts.header(variant);
            if (header != null) {
                written.putString(XlvbVariantNbt.KEY_SERIES, header.groupKey().getPath());
            }
        }
        ItemNbtHelper.updateTag(stack, custom -> custom.merge(written));
    }
}
