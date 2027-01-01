package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.tacz.guns.entity.EntityKineticBullet;
import com.xlxyvergil.xlvlib.combat.DirectHealthDamage;
import com.xlxyvergil.xlvlib.compat.maid.MaidCompat;
import net.minecraft.world.entity.player.Player;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryInfectionHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 黑渊白花：命中后直接削减生命。削减量在每次命中结算当下读取攻击者<b>此刻</b>的最大生命值属性乘以配置倍率，
 * 不读任何 NBT 快照或缓存；主要手/副手适用条件沿用 {@link XlvbModLookup#findFirstHeldStack}（主手优先）。
 */
public class HeiyuanBaihua extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "finale_tdk";

    /** 唯一变体 id。 */
    public static final String VARIANT_ID = "heiyuan_baihua";

    public HeiyuanBaihua() {
        super("heiyuan_baihua");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "heiyuan_baihua");
    }

    // ================================================================== 属性（声明通道）

    /**
     * 本系列没有装配属性（旧 {@code declareModifiers} 全空），因此不声明任何修饰符。
     *
     * <p>将来若加属性，必须所有档位都声明（不生效写 {@code 0.0}），不能靠 {@code removeModifier}。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 无属性：不声明任何修饰符
    }

    /** 卸载钩子：没有声明过属性，无 UUID 可摘。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        // 无属性：没有声明过修饰符
    }

    public static boolean isEquipped(@Nullable LivingEntity entity) {
        return !held(entity).isEmpty();
    }

    private static ItemStack held(@Nullable LivingEntity entity) {
        return XlvbModLookup.findFirstHeldStack(entity, stack -> HeiyuanBaihua.is(stack));
    }

    /** 只认本次伤害的归属，不能用上次攻击者为环境伤害补归属。 */
    @Nullable
    private static LivingEntity attackerOf(DamageSource source) {
        Entity direct = source.getDirectEntity();
        Entity owner = source.getEntity();
        if (direct instanceof ThrownPotion || source.is(DamageTypes.THORNS)) return null;
        if (direct instanceof Projectile || direct instanceof EntityKineticBullet) {
            if (owner instanceof LivingEntity shooter) return shooter;
            if (direct instanceof Projectile projectile && projectile.getOwner() instanceof LivingEntity shooter) return shooter;
            return null;
        }
        // 不把药水云、陷阱等仅有归属的间接伤害算作持有者的直接攻击。
        if (direct instanceof LivingEntity living && (owner == null || owner == direct)) return living;
        return null;
    }

    /**
     * 服务端每段实际掉血后检查当时的双手，主手优先；附加写血不再进入 hurt。
     * 虚数伤害（含崩解等状态伤害）本身已是结算后的附加伤害，不再触发本件的写血与附加效果。
     */
    public static void afterDamage(LivingEntity target, DamageSource source) {
        if (source == null || source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG)) return;
        LivingEntity attacker = attackerOf(source);
        if (attacker == null || attacker == target || attacker.level() != target.level()
                || !attacker.isAlive() || !target.isAlive() || target.level().isClientSide()) return;
        ItemStack bound = held(attacker);
        if (bound.isEmpty()) return;

        float loss = healthLoss(attacker);
        // 枪击额外施加崩解，且附加量为零时仍保留两种状态。
        boolean gun = XlDamageSources.isTaczBulletSource(source) || source.getDirectEntity() instanceof EntityKineticBullet;
        if (loss <= 0.0F && !gun) return;
        if (loss > 0.0F && !(target instanceof Player) && !MaidCompat.isMaid(target)) {
            DirectHealthDamage.strike(attacker, target, loss);
        }
        if (!target.isAlive()) return;
        XlvbImaginaryHandler.applyInfection(target, attacker, ImaginaryInfectionHelper.resolveMaxLevel(attacker));
        if (gun) XlvbImaginaryHandler.applyCollapse(target, attacker);
    }

    /**
     * 本次命中要额外削减的生命：直接读取事件攻击者此刻的 {@code MAX_HEALTH} 属性 × 配置倍率。
     * 旧实现读安装时的绑定最大生命快照，现在改为命中当下实时读取；负值/非有限值仍由
     * {@link DirectHealthDamage#snapshot(double)} 归零。
     */
    private static float healthLoss(LivingEntity attacker) {
        return DirectHealthDamage.snapshot(attacker.getAttributeValue(Attributes.MAX_HEALTH)
                * XlvbConfig.HEIYUAN_BAIHUA_IMAGINARY_DAMAGE_SCALE.get());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
        builder.blank();
        builder.line(Component.translatable("item.xlvergilbaubles.heiyuan_baihua.effect.line1")
                .withStyle(ChatFormatting.RED));
        builder.line(Component.translatable("item.xlvergilbaubles.heiyuan_baihua.effect.line2",
                String.format("%.0f", XlvbConfig.HEIYUAN_BAIHUA_IMAGINARY_DAMAGE_SCALE.get() * 100.0D))
                .withStyle(ChatFormatting.RED));
        builder.blank();
        builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_imaginary_collapse")
                .withStyle(ChatFormatting.RED));
        builder.blank();
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
