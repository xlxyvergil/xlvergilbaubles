package com.xlxyvergil.xlvergilbaubles.mixin;

import com.xlxyvergil.xlvergilbaubles.event.XlvbEventCurioEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.raid.Raid;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;
import java.util.UUID;

/**
 * 在 Raid.status 被写为 VICTORY 后，遍历原版维护的 heroesOfTheVillage 集合逐人派发袭击胜利。
 *
 * <p><b>为什么必须 mixin 而不是听原版事件：</b>原版「村庄英雄」成就
 * （{@code minecraft:adventure/hero_of_the_village}）每位玩家只能拿一次，而
 * {@link XlvbEventCurioEvents#onRaidVictory(net.minecraft.server.level.ServerPlayer)}
 * 计的是「每次袭击胜利各 +1」（事件饰品 {@code raid} 的计数需要多次袭击累计）。用那一次性的
 * 成就当信号源，玩家第 2 次及以后的袭击永远不会计数，所以必须在每次 {@code Raid} 胜利时直接派发。</p>
 *
 * <p>注入点与同版本已验证的 Mod 一致，仅以 {@code isVictory()} 守卫；语义为「每次袭击胜利
 * 给每个参与玩家 +1」，与旧工程 {@code RaidVictoryEventHandler} 同口径。</p>
 */
@Mixin(Raid.class)
public abstract class RaidMixin {
    @Shadow @Final private ServerLevel level;
    @Shadow @Final private Set<UUID> heroesOfTheVillage;

    @Shadow public abstract boolean isVictory();

    @Inject(
            method = {"tick"},
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/world/entity/raid/Raid;status:Lnet/minecraft/world/entity/raid/Raid$RaidStatus;",
                    opcode = 181,
                    shift = At.Shift.AFTER
            )
    )
    private void xlvb$onRaidVictory(CallbackInfo ci) {
        if (!this.isVictory()) return;
        for (UUID uuid : this.heroesOfTheVillage) {
            Entity entity = this.level.getEntity(uuid);
            if (entity instanceof ServerPlayer player && !player.isSpectator()) {
                // S3：事件饰品 raid —— 每次袭击胜利给每位参战英雄各 1 点。
                XlvbEventCurioEvents.onRaidVictory(player);
            }
        }
    }
}
