package com.xlxyvergil.xlvergilbaubles.curio;

import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantNbt;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 残留 Curios 变体饰品（事件饰品）的自持基类。tcclib 0.3.0 删除了旧 CurioVariantItem；
 * 1.21.1 的 Item 不再有 getRarity(ItemStack)，这里只保留名称与基础 tooltip（变体数据仍走通用普通层）。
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

    /** 事件饰品不声明属性；仅满足自持 Curio 基类抽象钩子。 */
    @Override
    protected void declareModifiers(LivingEntity entity, ItemStack stack) {
    }

    @Override
    protected void removeModifiers(LivingEntity entity) {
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
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        ItemVariantDefinition def = definitionOf(stack);
        if (def == null) {
            tooltip.add(Component.translatable("tooltip.tcclib.invalid_variant").withStyle(ChatFormatting.RED));
            return;
        }
    }
}
