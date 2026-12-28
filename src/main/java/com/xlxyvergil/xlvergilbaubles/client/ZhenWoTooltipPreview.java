package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.items.XlvbBoundAttributeSnapshots;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** 兼容旧版客户端预览入口，返回已装配真我的每秒生命削减量。 */
@OnlyIn(Dist.CLIENT)
public final class ZhenWoTooltipPreview {

    private ZhenWoTooltipPreview() {
    }

    @Deprecated
    public static double imaginaryDamage() {
        Player local = Minecraft.getInstance().player;
        return local == null ? 0.0D : ZhenWo.domainHealthLoss(
                XlvbBoundAttributeSnapshots.findEquippedBoundStack(local, ZhenWo.class));
    }
}
