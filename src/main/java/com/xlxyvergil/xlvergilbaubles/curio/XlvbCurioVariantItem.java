package com.xlxyvergil.xlvergilbaubles.curio;

import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.registry.LibRarities;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantNbt;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.LivingEntity;

/**
 * 残留 Curios 变体饰品（目前只有事件饰品）的自持基类。
 *
 * <p>tcclib 0.3.0 删除了旧 {@code CurioVariantItem}；这里只复刻事件饰品用得到的
 * 「变体定义 → 名称/稀有度/基础 tooltip」与无害的 Curios 佩戴默认行为，数据仍走
 * tcclib 通用普通变体源（与 Curios 无关）。</p>
 */
public class XlvbCurioVariantItem extends XlvbCurioItem {

    public XlvbCurioVariantItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static ItemVariantDefinition definitionOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = ItemVariantNbt.readVariantId(stack);
        return id == null ? null : ItemVariantDatapackSource.get(id);
    }

    @Nullable
    public static XlvbVariantNbtView variantOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = ItemVariantNbt.readVariantId(stack);
        return id == null ? null : new XlvbVariantNbtView(id, ItemVariantNbt.readSeries(stack));
    }

    /** 事件饰品不声明属性；仅为满足自持 Curio 基类的抽象声明钩子。 */
    @Override
    protected void declareModifiers(LivingEntity entity, ItemStack stack) {
    }

    @Override
    protected void removeModifiers(LivingEntity entity) {
    }

    /** 轻量只读视图，形状对应旧 tcclib {@code VariantNbt} record。 */
    public record XlvbVariantNbtView(ResourceLocation variantId, @Nullable String series) {
    }

    @Override
    public Component getName(ItemStack stack) {
        ItemVariantDefinition def = definitionOf(stack);
        if (def != null) {
            return Component.translatable(def.translationKey());
        }
        return super.getName(stack).copy().withStyle(ChatFormatting.RED);
    }

    @Override
    public Rarity getRarity(ItemStack stack) {
        ItemVariantDefinition def = definitionOf(stack);
        if (def == null) {
            return Rarity.COMMON;
        }
        Rarity declared = LibRarities.get(def.rarityId());
        return declared != null ? declared : super.getRarity(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        ItemVariantDefinition def = definitionOf(stack);
        if (def == null) {
            tooltip.add(Component.translatable("tooltip.tcclib.invalid_variant").withStyle(ChatFormatting.RED));
            return;
        }
        if (stack.hasCustomHoverName()) {
            tooltip.add(Component.translatable(def.translationKey()).withStyle(ChatFormatting.DARK_GRAY));
        }
        appendVariantTooltip(stack, level, tooltip, flag, def);
    }

    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
    }
}
