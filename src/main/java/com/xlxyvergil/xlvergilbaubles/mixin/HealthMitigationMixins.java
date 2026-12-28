package com.xlxyvergil.xlvergilbaubles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.xlxyvergil.xlvergilbaubles.defense.DamageMitigation;
import com.xlxyvergil.xlvergilbaubles.defense.HealthWriteScope;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SyncedDataHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

public final class HealthMitigationMixins {
    private HealthMitigationMixins() { }

    @Mixin(LivingEntity.class)
    public interface HealthId {
        @Accessor("DATA_HEALTH_ID")
        static EntityDataAccessor<Float> xlvb$healthId() {
            throw new AssertionError();
        }
    }

    @Mixin(LivingEntity.class)
    public abstract static class Living {
        @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"))
        private void xlvb$normalWrite(LivingEntity self, float value, Operation<Void> original) {
            DamageMitigation.normalWrite(self, value, original);
        }

        @WrapOperation(method = "readAdditionalSaveData", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"))
        private void xlvb$loadWrite(LivingEntity self, float value, Operation<Void> original) {
            DamageMitigation.markedWrite(self, value, original);
        }
    }

    @Mixin(Player.class)
    public abstract static class PlayerDamage {
        @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/player/Player;setHealth(F)V"))
        private void xlvb$normalWrite(Player self, float value, Operation<Void> original) {
            DamageMitigation.normalWrite(self, value, original);
        }
    }

    @Mixin(SynchedEntityData.class)
    public abstract static class Data {
        @Shadow @Final private SyncedDataHolder entity;

        @ModifyVariable(method = "set(Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;Z)V",
                at = @At("HEAD"), argsOnly = true, index = 2)
        private Object xlvb$mitigateHealth(Object value, @Local(argsOnly = true) EntityDataAccessor<?> key) {
            if (!(entity instanceof LivingEntity living) || key != HealthId.xlvb$healthId()
                    || !(value instanceof Float next)) return value;
            if (HealthWriteScope.consume(living, next)) return value;
            if (!living.isAddedToLevel() || living.isRemoved() || living.isDeadOrDying()
                    || living.level().isClientSide || living.getServer() == null
                    || !living.getServer().isSameThread()) return value;
            float current = living.getHealth();
            float max = living.getMaxHealth();
            if (!Float.isFinite(current) || !Float.isFinite(next) || !Float.isFinite(max)
                    || current > max || next >= current) return value;
            return DamageMitigation.directHealth(living, current, next);
        }
    }
}
