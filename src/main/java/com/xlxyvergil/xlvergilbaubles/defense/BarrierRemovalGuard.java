package com.xlxyvergil.xlvergilbaubles.defense;

import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class BarrierRemovalGuard {
    private BarrierRemovalGuard() {}

    public static boolean blockKilled(Object entity, Entity.RemovalReason reason) {
        if (!(entity instanceof ServerPlayer player)) return false;
        return PlayerRemovalScope.blocks(player, ZhenWo.isBarrierActiveWearer(player),
                reason == Entity.RemovalReason.KILLED);
    }

    public static boolean blockDirectDiscard(Object entity) {
        if (!(entity instanceof ServerPlayer player)) return false;
        MinecraftServer server = player.getServer();
        boolean registered = server != null && server.isSameThread() && player.isAddedToLevel()
                && !player.hasDisconnected() && !player.isChangingDimension()
                && server.getPlayerList().getPlayer(player.getUUID()) == player;
        return PlayerRemovalScope.blocks(player, ZhenWo.isBarrierActiveWearer(player), registered);
    }
}
