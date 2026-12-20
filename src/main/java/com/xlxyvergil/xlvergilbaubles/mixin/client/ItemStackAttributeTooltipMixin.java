package com.xlxyvergil.xlvergilbaubles.mixin.client;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xlxyvergil.xlvergilbaubles.attribute.XlvbHiddenFullAttributeTooltips;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 仅在原版生成物品 tooltip（含属性修饰符行）期间打开过滤窗口；不影响任何真实属性查询。 */
@Mixin(ItemStack.class)
public abstract class ItemStackAttributeTooltipMixin {

    @Inject(method = "getTooltipLines", at = @At("HEAD"))
    private void xlvb$beginAttributeTooltipFilter(Player player, TooltipFlag flag,
                                                   CallbackInfoReturnable<List<Component>> cir) {
        XlvbHiddenFullAttributeTooltips.beginTooltip();
    }

    @Inject(method = "getTooltipLines", at = @At("RETURN"))
    private void xlvb$endAttributeTooltipFilter(Player player, TooltipFlag flag,
                                                 CallbackInfoReturnable<List<Component>> cir) {
        XlvbHiddenFullAttributeTooltips.endTooltip();
    }
}
