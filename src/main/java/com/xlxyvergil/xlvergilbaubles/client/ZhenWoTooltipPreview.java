package com.xlxyvergil.xlvergilbaubles.client;

import net.minecraft.world.entity.ai.attributes.Attribute;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 「真我」tooltip 的客户端数值预览。
 *
 * <p>单独成类的原因很硬：{@link Minecraft} 只在客户端存在，把它塞进物品类会让专用服务器
 * 在加载物品类时就触发客户端类的解析。物品侧通过物理端判定延迟引用这里，
 * 服务端分支永远不会加载本类。</p>
 *
 * <p>语义与旧 {@code TaczCuriosClientTooltip.resolveWearer} + 光柱结算公式一致：
 * {@code 虚数抗性 / 100 * 最大生命}。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ZhenWoTooltipPreview {

    private ZhenWoTooltipPreview() {
    }

    /** 本地玩家戴着真我时返回光柱一击的伤害，否则 0。 */
    public static double imaginaryDamage() {
        Player local = Minecraft.getInstance().player;
        if (local == null || !ZhenWo.isEquipped(local)) {
            return 0.0D;
        }
        double resistance = local.getAttributeValue(XlAttributes.imaginaryDamageResistance());
        double maxHealth = local.getAttributeValue(Attributes.MAX_HEALTH);
        return (resistance / 100.0D) * maxHealth;
    }
}
