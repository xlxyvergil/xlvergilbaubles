package com.xlxyvergil.xlvergilbaubles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xlxyvergil.xlvergilbaubles.defense.BarrierRemovalGuard;
import com.xlxyvergil.xlvergilbaubles.defense.PlayerRemovalScope;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

public final class BarrierDeathRemovalMixins {
    private BarrierDeathRemovalMixins() {}

    @Mixin(ServerPlayer.class)
    public abstract static class Death {
        @Inject(method = "die", at = @At("HEAD"), cancellable = true)
        private void xlvb$preventDeath(DamageSource source, CallbackInfo ci) {
            if (ZhenWo.isBarrierActiveWearer((ServerPlayer) (Object) this)) ci.cancel();
        }
    }

    @Mixin(Player.class)
    public abstract static class PlayerRemoval {
        @Inject(method = "remove", at = @At("HEAD"), cancellable = true)
        private void xlvb$preventKilledRemoval(Entity.RemovalReason reason, CallbackInfo ci) {
            if (BarrierRemovalGuard.blockKilled(this, reason)) ci.cancel();
        }
    }

    @Mixin(Entity.class)
    public abstract static class EntityRemoval {
        @Inject(method = "setRemoved", at = @At("HEAD"), cancellable = true)
        private void xlvb$preventKilledSetRemoved(Entity.RemovalReason reason, CallbackInfo ci) {
            if (BarrierRemovalGuard.blockKilled(this, reason)) ci.cancel();
        }

        @Inject(method = "discard", at = @At("HEAD"), cancellable = true)
        private void xlvb$preventOnlineDiscard(CallbackInfo ci) {
            if (BarrierRemovalGuard.blockDirectDiscard(this)) ci.cancel();
        }
    }

    @Mixin(ServerLevel.class)
    public abstract static class NormalPlayerRemoval {
        @WrapOperation(method = "removePlayerImmediately", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/server/level/ServerPlayer;remove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V"))
        private void xlvb$allowLifecycleRemoval(ServerPlayer player, Entity.RemovalReason reason,
                                                Operation<Void> original) {
            PlayerRemovalScope.run(player, () -> original.call(player, reason));
        }
    }
}
