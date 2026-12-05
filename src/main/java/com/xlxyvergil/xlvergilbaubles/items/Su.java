package com.xlxyvergil.xlvergilbaubles.items;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.ai.attributes.Attribute;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import top.theillusivec4.curios.api.SlotContext;

/**
 * 神之键「苏」系列（第三个系列，{@link #SERIES} = {@code su_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Su} / {@code Juezhe} / {@code Tianhui}），
 * 三者的差异只有「配置前缀 + 两条修饰符 UUID + 减伤算法 + 是否给最大生命值加武器门槛」，
 * 所以折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：
 * <b>一个物品 id {@code su} + 变体 NBT 才是档位</b>（{@code su} / {@code juezhe} /
 * {@code tianhui}，分别对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@code XlBoundCurioItem.uuidFor}，RFC 4122 v3）：
 * 本工程不兼容旧存档，唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」。
 * 同一栏位只可能戴一个变体，三个变体的 UUID 互不重叠，卸载时按系列整体回收。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻（{@code 1.0 + 成长进度}）；T1/T2 的最大生命值惩罚常驻，
 * T3 只在手持步枪时生效；抗性提升每 200 tick 续期一次，三档都<b>不受</b>武器门槛限制；
 * 减伤由 S5 的 mitigation 分派器调用 {@link #retainFactor} 现算（本类不加任何静态监听器）。</p>
 */
public class Su extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "su_3rd";

    private static final String VARIANT_SU = "su";
    private static final String VARIANT_JUEZHE = "juezhe";
    private static final String VARIANT_TIANHUI = "tianhui";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundCurioItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * <p>用 {@link DoubleSupplier}/{@link IntSupplier} 而不是直接取值：配置值可以在
     * {@code ModConfigEvent} 重载后变化，档案只持有取用入口，每次用到时现读。</p>
     *
     * @param conditionalMaxHealth T3（天慧）的最大生命值惩罚只在手持步枪时生效；
     *                             T1/T2 常驻。条件不成立时仍声明 0.0，见 {@link #declareVariantModifiers}。
     * @param scaledMitigation     T3 的减伤按「当前虚数抗性 × resistanceScale」现算并受 minDamageFactor 兜底；
     *                             T1/T2 是固定比例。
     */
    private record Profile(String variantId,
                           DoubleSupplier maxHealthReduction,
                           IntSupplier resistanceLevel,
                           DoubleSupplier damageTakenFactor,
                           DoubleSupplier resistanceScale,
                           DoubleSupplier minDamageFactor,
                           boolean conditionalMaxHealth,
                           boolean scaledMitigation,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile SU = new Profile(VARIANT_SU,
            () -> XlvbConfig.SU_MAX_HEALTH_REDUCTION.get(),
            () -> XlvbConfig.SU_RESISTANCE_LEVEL.get(),
            () -> XlvbConfig.SU_DAMAGE_TAKEN_FACTOR.get(),
            () -> 0.0D,
            () -> 0.0D,
            false,
            false,
            ChatFormatting.GOLD);

    private static final Profile JUEZHE = new Profile(VARIANT_JUEZHE,
            () -> XlvbConfig.JUEZHE_MAX_HEALTH_REDUCTION.get(),
            () -> XlvbConfig.JUEZHE_RESISTANCE_LEVEL.get(),
            () -> XlvbConfig.JUEZHE_DAMAGE_TAKEN_FACTOR.get(),
            () -> 0.0D,
            () -> 0.0D,
            false,
            false,
            ChatFormatting.WHITE);

    private static final Profile TIANHUI = new Profile(VARIANT_TIANHUI,
            () -> XlvbConfig.TIANHUI_MAX_HEALTH_REDUCTION.get(),
            () -> XlvbConfig.TIANHUI_RESISTANCE_LEVEL.get(),
            () -> 0.0D,
            () -> XlvbConfig.TIANHUI_RESISTANCE_SCALE.get(),
            () -> XlvbConfig.TIANHUI_MIN_DAMAGE_FACTOR.get(),
            true,
            true,
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(SU, JUEZHE, TIANHUI);

    public Su(Properties properties) {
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
     * 声明虚数抗性与最大生命值乘数。真正写入由父类 {@code applyDeclaredEffects} 统一完成。
     *
     * <p>T3 的最大生命值惩罚在「没拿步枪」时声明成 <b>0.0</b> 而不是干脆不声明：
     * {@code applyDeclaredEffects} 只做「按 UUID 加/改」，从不删除本次没声明的 UUID，
     * 若切换武器后直接少声明一条，旧惩罚会永远留在玩家身上。0.0 对
     * {@code MULTIPLY_BASE} 是中性元，效果等于「移除」。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile == null || entity == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        // 旧实现：基础 1 点 + 成长计数（Progress_tcc_imaginary_damage_resistance）
        double resistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
        AttributeHelper.applyModifier(entity, XlAttributes.imaginaryDamageResistance(), resistance,
                uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()),
                nameOf(profile, "imaginary_resistance"),
                AttributeModifier.Operation.ADD_VALUE);

        boolean active = !profile.conditionalMaxHealth() || matchesRestriction(entity);
        AttributeHelper.applyModifier(entity, Attributes.MAX_HEALTH,
                active ? profile.maxHealthReduction().getAsDouble() : 0.0D,
                uuidFor(profile.variantId(), Attributes.MAX_HEALTH), nameOf(profile, "max_health"),
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    /**
     * 卸载：把本系列三个变体的 UUID 全部摘掉。
     *
     * <p>父类只给 {@code LivingEntity}、拿不到物品栈，按系列整体回收是唯一安全的做法
     * （玩家身上同时只可能有一个变体，多摘的 UUID 本来就不存在）。</p>
     */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
            AttributeHelper.removeModifier(entity, Attributes.MAX_HEALTH,
                    uuidFor(profile.variantId(), Attributes.MAX_HEALTH));
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 周期性效果（tick 通道）

    /**
     * 抗性提升：装备即生效、不受武器门槛限制，每 200 tick 续期一次（时长 2400 tick = 2 分钟）。
     *
     * <p>与旧 {@code curioTick} 逐条一致：先判非客户端，卸下时不主动移除 buff，让其自然到期。</p>
     */
    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
        LivingEntity entity = slotContext.entity();
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        Profile profile = profileOf(stack);
        if (profile == null) {
            return;
        }
        if (entity.tickCount % 200 == 0) {
            entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2 * 60 * 20,
                    profile.resistanceLevel().getAsInt(), false, false, true));
        }
    }

    // ================================================================== 减伤（S5 分派用）

    /**
     * 手持步枪时的伤害保留比例（{@code 1.0} = 不减伤，{@code 0.0} = 完全免伤）。
     *
     * <p>旧的 {@code IDamageMitigation} 接口在 xlvb 与 tcclib 里都不存在，折叠后由 S5 的
     * mitigation 分派器统一调用本方法 —— 所以这里是静态纯函数，不实现任何接口。
     * 旧 T1/T2 返回固定 {@code 1 - damageTakenFactor}；旧 T3 按当前虚数抗性现算：
     * {@code round((1 - 抗性 × resistanceScale) × 10000) / 10000}，再以
     * {@code minDamageFactor} 兜底。武器门槛三档都是 {@code rifle}。</p>
     */
    @Nullable
    public static Float retainFactor(LivingEntity wearer, DamageSource source, float amount) {
        if (wearer == null || !matchesRestrictionStatic(wearer)) {
            return null;
        }
        ItemStack stack = CurioSearchHelper.findFirstEquippedStack(wearer,
                s -> s.getItem() instanceof Su);
        if (stack.isEmpty()) {
            return null;
        }
        Profile profile = profileOf(stack);
        if (profile == null) {
            return null;
        }
        if (!profile.scaledMitigation()) {
            return (float) (1.0D - profile.damageTakenFactor().getAsDouble());
        }
        double totalResistance = wearer.getAttributeValue(XlAttributes.imaginaryDamageResistance());
        double baseFactor = 1.0D;
        double factor = Math.round((baseFactor
                - totalResistance * profile.resistanceScale().getAsDouble()) * 10000.0D) / 10000.0D;
        double minFactor = profile.minDamageFactor().getAsDouble();
        if (factor < minFactor) {
            factor = minFactor;
        }
        return (float) factor;
    }

    /** 静态上下文无法调用实例方法 {@code matchesRestriction}，这里复刻旧限制（rifle）。 */
    private static boolean matchesRestrictionStatic(LivingEntity entity) {
        return com.xlxyvergil.tcclib.util.GunTypeChecker.isHoldingConfiguredGunTypes(entity, List.of("rifle"));
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("rifle");
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 最大生命值 →（T1/T2 减伤% / T3 最低伤害）→ 抗性提升 →
     * （T3 受虚数抗性影响）→ 弹射物免疫 → 绑定提示。
     *
     * <p>全部走 {@code TooltipBuilder}：百分比行的 {@code attributeslib.modifier.plus/take} 前缀
     * 由库统一格式化，不会出现手写 {@code Component.literal} 的负号符号问题。</p>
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
            builder.modifierPercent(profile.maxHealthReduction().getAsDouble(), "%.0f%%",
                    Attributes.MAX_HEALTH.value().getDescriptionId(), style);
            if (profile.scaledMitigation()) {
                int minDamagePercent = (int) (profile.minDamageFactor().getAsDouble() * 100.0D);
                builder.line(Component.translatable("item.xlvergilbaubles.tianhui.special_damage_limit",
                        minDamagePercent).withStyle(style));
            } else {
                double damageTakenPercent = profile.damageTakenFactor().getAsDouble() * 100.0D;
                builder.line(Component.translatable("tooltip.xlvergilbaubles.damage_reduction",
                        String.format("%.0f", damageTakenPercent)).withStyle(style));
            }
            builder.line(effectLine(MobEffects.DAMAGE_RESISTANCE,
                    profile.resistanceLevel().getAsInt()).withStyle(style));
            if (profile.scaledMitigation()) {
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            builder.line(Component.translatable("tooltip.xlvergilbaubles.projectile_immunity")
                    .withStyle(style));
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
