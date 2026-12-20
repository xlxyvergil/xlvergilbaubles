package com.xlxyvergil.xlvergilbaubles.util;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.variant.plain.ItemVariantNbt;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * 旧 tcclib {@code XlvbVariantNbt} record 的兼容包装：读 {@code tcc_variant}/{@code tcc_series}。
 * 底层直接委托 tcclib 0.3.0 的普通变体 NBT 助手。
 */
public record XlvbVariantNbt(ResourceLocation variantId, @Nullable String series) {

    public static final String KEY_SERIES = "tcc_series";
    public static final String KEY_VARIANT = "tcc_variant";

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
