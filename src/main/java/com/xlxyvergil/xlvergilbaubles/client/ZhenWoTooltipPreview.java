package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 兼容旧版客户端预览入口，返回本地玩家当前主手已装配真我时、此刻开界将记录的每秒生命削减量。
 *
 * <p>不再读取任何改装件 NBT 快照：与开界事件同源，直接读本地玩家当前同步到的 {@code MAX_HEALTH} 属性；
 * 未在主手已安装改装件中找到真我时返回 0。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ZhenWoTooltipPreview {

    private ZhenWoTooltipPreview() {
    }

    @Deprecated
    public static double imaginaryDamage() {
        Player local = Minecraft.getInstance().player;
        if (local == null || !ZhenWo.isEquipped(local)) {
            return 0.0D;
        }
        return ZhenWo.domainHealthLoss(local);
    }
}
