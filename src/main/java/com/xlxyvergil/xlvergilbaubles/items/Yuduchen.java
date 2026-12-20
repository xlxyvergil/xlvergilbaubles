package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.UUID;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryInfectionHelper;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「羽渡尘」系列（{@link #SERIES} = {@code yuduchen_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档三个类：{@code Yuduchen}（T1）、{@code FanchenNandu}（T2）、
 * {@code BushiShiwu}（T3）。三档<b>都没有佩戴者属性</b>，全部是<b>近战命中</b>驱动的两个效果：</p>
 * <ul>
 *   <li><b>定身</b>：按概率把目标钉在原地。T1/T2 用配置常数概率；T3 用「虚数抗性概率」。</li>
 *   <li><b>护甲转虚数</b>：把攻击者护甲值按 {@code armorImaginaryScale} 折算成一次额外虚数伤害
 *       （伤害类型 {@code imaginaryDamageMelee}）。T3 额外乘「虚数抗性 ÷ 100」，并施加侵染。</li>
 * </ul>
 *
 * <p>旧实现里定身走 {@code SpeedZeroHelper.apply(target)}：硬编码 UUID + 永久
 * {@code MOVEMENT_SPEED × -1} 修饰符，没有移除路径（战斗结束目标永久不能动）。
 * 本实现的 {@code applyStop} 与旧版逐条一致 —— 同样是永久
 * {@code MULTIPLY_TOTAL × -1.0} 的 {@code addPermanentModifier}，重复命中不叠加；
 * 配置里的限时缓速两项（{@code *_stop_slowness_*}）已不再读取。</p>
 */
public class Yuduchen extends XlBoundCurioItem {

    /** 系列 id：对应 data/xlvergilbaubles/curio_variants/*.json 里的 series 字段。 */
    public static final String SERIES = "yuduchen_tdk";

    /** 旧 {@code SpeedZeroHelper} 的固定 UUID：羽渡尘/凡尘难渡/不识时务共用，重复命中不叠加。 */
    private static final UUID SPEED_ZERO_UUID = UUID.fromString("8f4c1d2a-6b73-4e59-9a10-3c5e7d2b9f41");

    private static final String VARIANT_YUDUCHEN = "yuduchen";
    private static final String VARIANT_FANCHEN_NANDU = "fanchen_nandu";
    private static final String VARIANT_BUSHI_SHIWU = "bushi_shiwu";

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param stopChance           定身概率（T1/T2 固定值）；T3 为 {@code null}，概率取虚数抗性
     * @param resistanceBasedStop  T3 专用：定身概率改用虚数抗性概率
     * @param armorImaginaryScale  护甲折算虚数伤害的系数
     * @param scalesWithResistance T3 专用：虚数伤害再乘「虚数抗性 ÷ 100」
     * @param appliesInfection     T3 专用：命中后施加侵染
     */
    private record Profile(String variantId,
                           @Nullable DoubleSupplier stopChance,
                           boolean resistanceBasedStop,
                           DoubleSupplier armorImaginaryScale,
                           boolean scalesWithResistance,
                           boolean appliesInfection,
                           DoubleSupplier slownessAmplifier,
                           DoubleSupplier slownessDurationTicks,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile YUDUCHEN = new Profile(VARIANT_YUDUCHEN,
            () -> XlvbConfig.YUDUCHEN_STOP_CHANCE.get(),
            false,
            () -> XlvbConfig.YUDUCHEN_ARMOR_IMAGINARY_SCALE.get(),
            false,
            false,
            () -> XlvbConfig.YUDUCHEN_STOP_SLOWNESS_AMPLIFIER.get(),
            () -> XlvbConfig.YUDUCHEN_STOP_SLOWNESS_DURATION_TICKS.get(),
            ChatFormatting.GOLD);

    private static final Profile FANCHEN_NANDU = new Profile(VARIANT_FANCHEN_NANDU,
            () -> XlvbConfig.FANCHEN_NANDU_STOP_CHANCE.get(),
            false,
            () -> XlvbConfig.FANCHEN_NANDU_ARMOR_IMAGINARY_SCALE.get(),
            false,
            false,
            () -> XlvbConfig.FANCHEN_NANDU_STOP_SLOWNESS_AMPLIFIER.get(),
            () -> XlvbConfig.FANCHEN_NANDU_STOP_SLOWNESS_DURATION_TICKS.get(),
            ChatFormatting.AQUA);

    private static final Profile BUSHI_SHIWU = new Profile(VARIANT_BUSHI_SHIWU,
            null,
            true,
            () -> XlvbConfig.BUSHI_SHIWU_ARMOR_IMAGINARY_SCALE.get(),
            true,
            true,
            () -> XlvbConfig.BUSHI_SHIWU_STOP_SLOWNESS_AMPLIFIER.get(),
            () -> XlvbConfig.BUSHI_SHIWU_STOP_SLOWNESS_DURATION_TICKS.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(YUDUCHEN, FANCHEN_NANDU, BUSHI_SHIWU);

    public Yuduchen(Properties properties) {
        super(properties, "bushi_shiwu", "fanchen_nandu", "yuduchen");
    }

    /** 取栈对应的档位档案；无效变体（无 NBT / 无定义 / 别的系列）返回 {@code null}。 */
    @Nullable
    private static Profile xlProfileOf(ItemStack stack) {
        ItemVariantDefinition definition = definitionOf(stack);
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

    /** 取佩戴者的档位档案；未佩戴本物品返回 {@code null}。 */
    @Nullable
    private static Profile profileOfWearer(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof Yuduchen);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    // ================================================================== 属性（声明通道）

    /**
     * 本系列三档在旧工程里都不带佩戴者属性（旧 {@code declareModifiers} 全空），因此这里不声明任何修饰符。
     * 将来若加属性，必须三档都声明（不生效写 0.0），不能靠 {@code removeModifier}。
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 无属性：三档都不声明任何修饰符
    }

    /** 卸载钩子：没有声明过属性，无 UUID 可摘。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        // 无属性：三档都没有声明过修饰符
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("melee");
    }

    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 判断某个伤害源是不是本工程自己发起的虚数伤害（旧 {@code event.getSource().is(IMAGINARY_DAMAGE_TAG)}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingHurtEvent}（LOWEST）第一道过滤 ——
     * 是虚数伤害就整个跳过，避免「虚数伤害再触发虚数伤害」的自激循环。
     * 调用方还应确认这是一次真实的主动攻击（{@code source.getEntity()} / {@code getDirectEntity()}
     * 能解析出佩戴者），本方法不做这个判断。</p>
     */
    public static boolean isOwnImaginarySource(@Nullable DamageSource source) {
        return source != null && source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG);
    }

    /**
     * 本档「定身」的触发概率（不再掷骰，纯数值）。
     *
     * <ul>
     *   <li>T1 / T2：配置常数 {@code stopChance}，clamp 到 0..1。</li>
     *   <li>T3：{@code ImaginaryResistanceHelper.getResistanceProbability(attacker)}
     *       —— 抗性 ÷ 100，内部已 clamp。</li>
     * </ul>
     */
    public static double stopChance(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return 0.0D;
        }
        if (profile.resistanceBasedStop()) {
            return ImaginaryResistanceHelper.getResistanceProbability(attacker);
        }
        if (profile.stopChance() == null) {
            return 0.0D;
        }
        return Math.max(0.0D, Math.min(1.0D, profile.stopChance().getAsDouble()));
    }

    /**
     * 本档的护甲折算虚数伤害数值。
     *
     * <p>取<b>攻击者</b>护甲（不是目标的），乘 {@code armorImaginaryScale}；
     * T3 再乘「虚数抗性 ÷ 100」。
     * <b>本方法不派发伤害</b>。</p>
     */
    public static float computeImaginaryDamage(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null || attacker == null) {
            return 0.0F;
        }
        double armor = Math.max(0.0D, attacker.getAttributeValue(Attributes.ARMOR));
        double scale = Math.max(0.0D, profile.armorImaginaryScale().getAsDouble());
        if (armor <= 0.0D || scale <= 0.0D) {
            return 0.0F;
        }
        double damage = armor * scale;
        if (profile.scalesWithResistance()) {
            double resistance = Math.max(0.0D, attacker.getAttributeValue(XlAttributes.imaginaryDamageResistance()));
            damage *= resistance / 100.0D;
        }
        return (float) (Math.round(damage * 10000.0D) / 10000.0D);
    }

    /**
     * 近战命中结算：定身 → 护甲转虚数伤害 →（T3）侵染。对应旧
     * {@code Yuduchen.onLivingHurt}（第 66–97 行）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingHurtEvent}（{@code EventPriority.LOWEST}）
     * —— 服务端、攻击者是主动攻击的真实实体（{@code getEntity()} 优先、其次 {@code getDirectEntity()}，
     * 为 null 或等于目标则返回）、攻击者佩戴本系列且手持近战武器、目标未濒死。
     * S5 分派器需要在调用前用 {@link #isOwnImaginarySource} 过滤自伤。</p>
     */
    public static void onMeleeHurt(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        if (attacker == null || target == null || attacker == target) {
            return;
        }
        if (attacker.level().isClientSide() || target.level().isClientSide()) {
            return;
        }
        if (target.isDeadOrDying()) {
            return;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return;
        }
        // 旧三档（Yuduchen/FanchenNandu/BushiShiwu）的命中链都先过「手持近战武器」门，
        // 漏了这条会让空手/持枪近战也触发定身与追加伤害。
        if (!GunTypeChecker.isHoldingMeleeWeapon(attacker)) {
            return;
        }

        double chance = stopChance(attacker);
        if (chance > 0.0D && attacker.getRandom().nextDouble() < chance) {
            applyStop(target, profile);
        }

        float imaginary = computeImaginaryDamage(attacker);
        if (imaginary > 0.0F) {
            XlvbImaginaryHandler.applyImaginaryDamage(target,
                    XlDamageSources.imaginaryDamageMelee(target.level(), attacker), imaginary);
        }

        if (profile.appliesInfection()) {
            XlvbImaginaryHandler.applyInfection(target, attacker,
                    ImaginaryInfectionHelper.resolveMaxLevel(attacker));
        }
    }

    /**
     * 施加定身效果。
     *
     * <p>按旧实现恢复：{@code SpeedZeroHelper.apply} 用硬编码 UUID 给目标挂<b>永久</b>
     * {@code MOVEMENT_SPEED × -1.0}（MULTIPLY_TOTAL，写入实体属性 NBT），没有移除路径 ——
     * 目标永久不能移动（含玩家）。羽渡尘/凡尘难渡/不识时务共用同一 UUID，重复命中不叠加。</p>
     *
     * <p>旧的限时缓速（{@code slownessAmplifier}/{@code slownessDurationTicks}）不再读取，
     * 配置键保留但已无作用。</p>
     */
    private static void applyStop(LivingEntity target, Profile profile) {
        if (target == null || target.level().isClientSide()) {
            return;
        }
        AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null || speed.getModifier(SPEED_ZERO_UUID) != null) {
            return;
        }
        speed.addPermanentModifier(new AttributeModifier(SPEED_ZERO_UUID,
                "xlvergilbaubles.yuduchen.speed_zero", -1.0D,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    // ================================================================== tooltip

    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            if (!profile.resistanceBasedStop()) {
                // T1 羽渡尘 / T2 凡尘难渡：固定概率定身 + 护甲折算的附加虚数伤害，金色。
                String stopChance = String.format("%.0f", profile.stopChance().getAsDouble() * 100.0D);
                builder.line(Component.translatable("item.xlvergilbaubles.transient.key_effect", stopChance)
                        .withStyle(ChatFormatting.GOLD));
                double imaginaryDamage = 0.0D;
                if (level != null && level.isClientSide()) {
                    LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                    if (wearer != null) {
                        double armor = wearer.getAttributeValue(Attributes.ARMOR);
                        imaginaryDamage = armor * profile.armorImaginaryScale().getAsDouble();
                    }
                }
                builder.line(Component.translatable(
                        "item.xlvergilbaubles.transient.key_effect_armor_imaginary_damage",
                        String.format("%.2f", imaginaryDamage)).withStyle(ChatFormatting.GOLD));
            } else {
                // T3 不识时务：概率由虚数抗性驱动（文案不带数字），附加伤害再乘「抗性 ÷ 100」。
                builder.line(Component.translatable("item.xlvergilbaubles.transient.key_effect_resistance")
                        .withStyle(ChatFormatting.GOLD));
                double imaginaryDamage = 0.0D;
                if (level != null && level.isClientSide()) {
                    LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                    if (wearer != null) {
                        double armor = wearer.getAttributeValue(Attributes.ARMOR);
                        double resistance = ImaginaryResistanceHelper.getResistanceValue(wearer);
                        imaginaryDamage = armor * (resistance / 100.0D)
                                * profile.armorImaginaryScale().getAsDouble();
                    }
                }
                builder.line(Component.translatable(
                        "item.xlvergilbaubles.transient.key_effect_armor_imaginary_resistance",
                        String.format("%.2f", imaginaryDamage)).withStyle(ChatFormatting.GOLD));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }

    /** 比例 → 百分比文本，只用于 tooltip 占位符（0.3 → "30"）。 */
    private static String fmtPercent(double ratio) {
        return String.format("%.0f", ratio * 100.0D);
    }
}
