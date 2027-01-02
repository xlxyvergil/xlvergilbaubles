package com.xlxyvergil.xlvergilbaubles.util;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvlib.variant.plain.ItemVariantNbt;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 的通用变体 NBT 兼容包装：读 {@code xlvlib_variant}/{@code xlvlib_series}（键与 {@code WeaponModNbt} 一致）。
 * 底层直接委托 xlvlib 的普通变体 NBT 助手 {@link ItemVariantNbt}。
 */
public record XlvbVariantNbt(ResourceLocation variantId, @Nullable String series) {

    public static final String KEY_SERIES = "xlvlib_series";
    public static final String KEY_VARIANT = "xlvlib_variant";

    @Nullable
    public static XlvbVariantNbt read(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = ItemVariantNbt.readVariantId(stack);
        if (id == null) {
            return null;
        }
        return new XlvbVariantNbt(id, ItemVariantNbt.readSeries(stack));
    }

    public void write(ItemStack stack) {
        ItemVariantNbt.write(stack, variantId, series);
    }

    public static void clear(ItemStack stack) {
        ItemVariantNbt.clear(stack);
    }
}
