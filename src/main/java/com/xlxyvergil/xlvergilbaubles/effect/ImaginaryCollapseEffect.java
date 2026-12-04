package com.xlxyvergil.xlvergilbaubles.effect;

import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.registry.XlMobEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 虚数崩解：每秒造成 目标最大血量 × percentPerLevel 的虚数伤害；
 * 侵染等级仅用于判定是否触发崩解，不参与伤害放大。抗性结算统一由虚数伤害通用入口
 * （{@code XlvbImaginaryHandler} 的 {@code LivingHurtEvent} LOW 档）处理。
 *
 * <p><b>本类不得订阅事件</b>（理由同 {@link ImaginaryInfectionEffect}）。</p>
 */
public class ImaginaryCollapseEffect extends MobEffect {

    public ImaginaryCollapseEffect() {
        super(MobEffectCategory.NEUTRAL, 0x4B0082);
    }

    @Override
    public List<ItemStack> getCurativeItems() {
        return new ArrayList<>();
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide) return;

        int infectionLevel = 0;
        MobEffectInstance infection = entity.getEffect(XlMobEffects.IMAGINARY_INFECTION.get());
        if (infection != null) {
            infectionLevel = infection.getAmplifier() + 1;
        }
        if (infectionLevel <= 0) return;

        double percentPerLevel = XlvbConfig.COLLAPSE_PERCENT_PER_LEVEL.get();

        float finalDamage = (float) ((float) Math.round(entity.getMaxHealth() * percentPerLevel * 10000.0) / 10000.0);

        if (finalDamage > 0) {
            // 从 NBT 读取侵染来源 attacker（由 XlvbImaginaryHandler.applyInfection 写入）
            LivingEntity attacker = resolveInfectionAttacker(entity);
            XlvbImaginaryHandler.applyCollapseDamage(
                    entity,
                    XlDamageSources.imaginaryDamage(entity.level(), attacker),
                    finalDamage);
        }
    }

    /**
     * 从目标 NBT 读取虚数侵染来源，使击杀结算时 {@code DamageSource.getEntity()} 能返回正确玩家。
     */
    private static LivingEntity resolveInfectionAttacker(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel sl)) return null;
        String uuidStr = entity.getPersistentData().getString(XlvbImaginaryHandler.INFECTION_ATTACKER_KEY);
        if (uuidStr.isEmpty()) return null;
        try {
            UUID uuid = UUID.fromString(uuidStr);
            ServerPlayer player = sl.getServer().getPlayerList().getPlayer(uuid);
            return player;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }
}
