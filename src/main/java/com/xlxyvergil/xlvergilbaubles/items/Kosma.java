package com.xlxyvergil.xlvergilbaubles.items;

import net.minecraft.world.entity.ai.attributes.Attribute;
import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.api.items.IFluidWalk;
import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;

/**
 * 神之键「科斯魔」系列（第三个系列，{@link #SERIES} = {@code kosma_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Kosma} / {@code LimingZhiShao} / {@code Xuguang}），
 * 三者差别只有「攻速/攻伤配置值 + T2 的暴击几率 + T3 的暴击伤害」，所以折叠成一个物品类、
 * 按 {@code definitionOf(stack).id().getPath()} 分派：<b>一个物品 id {@code kosma} + 变体 NBT
 * 才是档位</b>（{@code kosma} / {@code liming_zhi_shao} / {@code xuguang}，对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}，RFC 4122 v3）：本工程不兼容旧存档，
 * 唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」，否则卸下时装不上、重装会叠加修饰符。</p>
 *
 * <p><b>条件性属性</b>：虚数抗性常驻；攻速/攻伤（以及 T2 的暴击几率、T3 的暴击伤害）
 * 只在「手持近战武器」时生效。中性状态下必须<b>声明 0.0</b>——父类
 * {@code applyDeclaredEffects} 只增改、从不删除未声明的 UUID，漏声明会在切武器瞬间
 * 把上一次的加成永久留在实体身上。</p>
 *
 * <p>熔岩行走沿用旧实现的 {@link IFluidWalk} 契约（{@code state.is(FluidTags.LAVA)}）；
 * 契约的接线由本模组的 {@code mixin/FluidWalkMixin} 完成：它在
 * {@code LivingEntity#canStandOnFluid} 的 {@code HEAD} 处询问 {@code FluidWalkHelper},
 * 并在 {@code aiStep} 的 {@code TAIL} 处补一次托举。因此「谁走哪种流体」仍由本类这类
 * 物品决定，库侧只提供与具体饰品无关的判定与托举实现。</p>
 */
public class Kosma extends XlBoundCurioItem implements IFluidWalk {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "kosma_3rd";

    private static final String VARIANT_KOSMA = "kosma";
    private static final String VARIANT_LIMING_ZHI_SHAO = "liming_zhi_shao";
    private static final String VARIANT_XUGUANG = "xuguang";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundCurioItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param critChancePercent T2 专属，其余档恒 0
     * @param critDamagePercent T3 专属，其余档恒 0
     */
    private record Profile(String variantId,
                           DoubleSupplier attackSpeedPercent,
                           DoubleSupplier attackDamagePercent,
                           DoubleSupplier critChancePercent,
                           DoubleSupplier critDamagePercent,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile KOSMA = new Profile(VARIANT_KOSMA,
            () -> XlvbConfig.KOSMA_ATTACK_SPEED_PERCENT.get(),
            () -> XlvbConfig.KOSMA_ATTACK_DAMAGE_PERCENT.get(),
            () -> 0.0D,
            () -> 0.0D,
            ChatFormatting.GOLD);

    private static final Profile LIMING_ZHI_SHAO = new Profile(VARIANT_LIMING_ZHI_SHAO,
            () -> XlvbConfig.LIMING_ZHI_SHAO_ATTACK_SPEED_PERCENT.get(),
            () -> XlvbConfig.LIMING_ZHI_SHAO_ATTACK_DAMAGE_PERCENT.get(),
            () -> XlvbConfig.LIMING_ZHI_SHAO_CRIT_CHANCE_PERCENT.get(),
            () -> 0.0D,
            ChatFormatting.WHITE);

    private static final Profile XUGUANG = new Profile(VARIANT_XUGUANG,
            () -> XlvbConfig.XUGUANG_ATTACK_SPEED_PERCENT.get(),
            () -> XlvbConfig.XUGUANG_ATTACK_DAMAGE_PERCENT.get(),
            () -> 0.0D,
            () -> XlvbConfig.XUGUANG_CRIT_DAMAGE_PERCENT.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(KOSMA, LIMING_ZHI_SHAO, XUGUANG);

    public Kosma(Properties properties) {
        super(properties);
    }

    /** 取栈对应的档位档案；无效变体（无 NBT / 无定义 / 别的系列）返回 {@code null}。 */
    @Nullable
    private static Profile profileOf(ItemStack stack) {
        VariantDefinition definition = definitionOf(stack);
        if (definition == null) {
            return null;
        }
        String path = definition.id().getPath();
        for (Profile profile : PROFILES) {
            if (profile.variantId().equals(path)) {
                return profile;
            }
        }
        return null;
    }

    // ================================================================== 属性（声明通道）

    /**
     * 声明虚数抗性（常驻）与攻速/攻伤/暴击（仅手持近战武器时非零）。
     *
     * <p>近战条件不成立的档位走 {@code else} 分支声明 0.0 —— 这是父类「只增改不删除」语义的
     * 硬性要求，否则切到远程武器后攻速加成会滞留在实体身上。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile == null || entity == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        double resistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
        AttributeHelper.applyModifier(entity, XlAttributes.imaginaryDamageResistance(), resistance,
                uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()),
                nameOf(profile, "imaginary_resistance"),
                AttributeModifier.Operation.ADD_VALUE);

        // 攻速/攻伤/暴击都是条件性属性：不满足近战条件时声明 0.0，不留历史值
        boolean melee = matchesRestriction(entity);
        double speedPercent = melee ? profile.attackSpeedPercent().getAsDouble() : 0.0D;
        double damagePercent = melee ? profile.attackDamagePercent().getAsDouble() : 0.0D;
        double critChance = melee ? profile.critChancePercent().getAsDouble() : 0.0D;
        double critDamage = melee ? profile.critDamagePercent().getAsDouble() : 0.0D;

        AttributeHelper.applyModifier(entity, Attributes.ATTACK_SPEED, speedPercent,
                uuidFor(profile.variantId(), Attributes.ATTACK_SPEED),
                nameOf(profile, "attack_speed"), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        AttributeHelper.applyModifier(entity, Attributes.ATTACK_DAMAGE, damagePercent,
                uuidFor(profile.variantId(), Attributes.ATTACK_DAMAGE),
                nameOf(profile, "attack_damage"), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        // 暴击两条也一律声明：T1 的配置值恒 0、T3 没有暴击几率 —— 声明 0.0 而不是省略，
        // 才能保证「先戴 T2 再换 T3」时旧暴击值被同一 UUID 覆盖掉，而不是残留
        AttributeHelper.applyModifier(entity, AttributeHelper.CRIT_CHANCE, critChance,
                uuidFor(profile.variantId(), AttributeHelper.CRIT_CHANCE),
                nameOf(profile, "crit_chance"), AttributeModifier.Operation.ADD_VALUE);
        AttributeHelper.applyModifier(entity, AttributeHelper.CRIT_DAMAGE, critDamage,
                uuidFor(profile.variantId(), AttributeHelper.CRIT_DAMAGE),
                nameOf(profile, "crit_damage"), AttributeModifier.Operation.ADD_VALUE);
    }

    /** 卸载：五条修饰符对所有变体一律摘除（不存在的 UUID 是空操作）。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
            AttributeHelper.removeModifier(entity, Attributes.ATTACK_SPEED,
                    uuidFor(profile.variantId(), Attributes.ATTACK_SPEED));
            AttributeHelper.removeModifier(entity, Attributes.ATTACK_DAMAGE,
                    uuidFor(profile.variantId(), Attributes.ATTACK_DAMAGE));
            AttributeHelper.removeModifier(entity, AttributeHelper.CRIT_CHANCE,
                    uuidFor(profile.variantId(), AttributeHelper.CRIT_CHANCE));
            AttributeHelper.removeModifier(entity, AttributeHelper.CRIT_DAMAGE,
                    uuidFor(profile.variantId(), AttributeHelper.CRIT_DAMAGE));
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    /** 攻速/攻伤随主手武器变化，必须事件驱动重算（与旧 {@code isEventDriven} 一致）。 */
    @Override
    public boolean isEventDriven() {
        return true;
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("melee");
    }

    // ================================================================== 熔岩行走

    /**
     * 熔岩表面可行走（旧 {@code Kosma.canStandOnFluid} 原样搬运）。
     *
     * <p>这里只声明「能不能站」，实体侧判定在 tcclib 的
     * {@code FluidWalkHelper.canStandOnFluid/tickFluidWalk}，由 {@code mixin/FluidWalkMixin}
     * 在流体高度计算与实体 tick 两处调用，装备后即时生效。</p>
     */
    @Override
    public boolean canStandOnFluid(LivingEntity wearer, FluidState state) {
        return state.is(FluidTags.LAVA);
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 攻速% → 攻伤% →（T2）暴击几率% →（T3）暴击伤害% →
     * 熔岩行走 → 防火防岩浆 → 绑定提示。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
            ChatFormatting style = profile.tooltipStyle();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            builder.modifierPercent(profile.attackSpeedPercent().getAsDouble(), "%.0f%%",
                    Attributes.ATTACK_SPEED.value().getDescriptionId(), style);
            builder.modifierPercent(profile.attackDamagePercent().getAsDouble(), "%.0f%%",
                    Attributes.ATTACK_DAMAGE.value().getDescriptionId(), style);
            if (profile.critChancePercent().getAsDouble() > 0.0D) {
                builder.modifierPercent(profile.critChancePercent().getAsDouble(), "%.0f%%",
                        AttributeHelper.CRIT_CHANCE.value().getDescriptionId(), style);
            }
            if (profile.critDamagePercent().getAsDouble() > 0.0D) {
                builder.modifierPercent(profile.critDamagePercent().getAsDouble(), "%.0f%%",
                        AttributeHelper.CRIT_DAMAGE.value().getDescriptionId(), style);
            }
            builder.line(Component.translatable("tooltip.xlvergilbaubles.lava_walk")
                    .withStyle(ChatFormatting.GOLD));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.fire_lava_immunity")
                    .withStyle(ChatFormatting.RED));
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
