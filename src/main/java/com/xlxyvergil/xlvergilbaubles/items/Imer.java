package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.OptionalDouble;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryInfectionHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「伊默」系列（{@link #SERIES} = {@code imer_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档三个类：{@code Imer}（T1）、{@code DominanceKey}（T2）、{@code MetaMorph}（T3）。
 * 三档都是<b>近战</b>限制，差别在「攻伤怎么算 + 有没有生命偷取 + 有没有虚数追加伤害」：</p>
 * <ul>
 *   <li><b>T1 伊默</b>：手持近战武器时 {@code ATTACK_DAMAGE × (1 + 配置比例)}（{@code MULTIPLY_BASE}）。</li>
 *   <li><b>T2 支配之键</b>：主手切换后的刷新时刻按使用者当时虚数抗性声明
 *       {@code ATTACK_DAMAGE += 虚数抗性 × 系数}；近战命中时按攻击者此刻的总虚数抗性额外造成同等点数虚数伤害。</li>
 *   <li><b>T3 元形态</b>：主手切换后的刷新时刻按使用者当时虚数抗性声明 {@code ATTACK_DAMAGE += 虚数抗性}、
 *       {@code LIFE_STEAL += 虚数抗性 × 系数}；近战命中时，仅当主手武器实际安装了同组逐火之蛾「千劫」时，
 *       取其自身声明的虚数抗性 R，额外造成 {@code 攻伤 × (R ÷ 100) × 配置倍率} 点虚数伤害，并对目标施加虚数侵染。</li>
 * </ul>
 *
 * <p><b>关于「投射物 / 箭矢」</b>：旧工程这三个类<b>完全不涉及</b>
 * {@code ProjectileImpactEvent} / {@code EntityJoinLevelEvent}，也没有任何箭矢增益或转化逻辑，
 * 只有上面这些近战数值，所以本类不涉及任何投射物逻辑。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}）：同一 (变体, 属性) 永远算出同一个
 * UUID，否则卸下时装不上、重装会叠加修饰符。</p>
 *
 * <p><b>静态与动态分工</b>：T1 的配置攻伤比例交给原生物品属性通道；T2/T3 的攻伤与生命偷取依赖使用者
 * 虚数抗性，由 {@link #declareVariantModifiers} 在主手切换后的刷新时刻读取当前实体属性并声明固定 UUID 的
 * transient 修饰符（T3 另有生命偷取），切手/卸载由 {@link #removeVariantModifiers} 按全档 UUID 统一摘除，
 * 持有期间不随属性变化重算。命中追加伤害等触发效果在事件当下直接读取当前主手安装件与使用者此刻的属性，
 * 不使用任何 NBT 快照或缓存。</p>
 */
public class Imer extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "imer_tdk";

    private static final String VARIANT_IMER = "imer";
    private static final String VARIANT_DOMINANCE_KEY = "dominance_key";
    private static final String VARIANT_META_MORPH = "meta_morph";

    /** T3 的攻伤加成系数：旧实现就是 1:1（{@code ATTACK_DAMAGE += 虚数抗性}），没有配置键。 */
    private static final double META_MORPH_ATTACK_PER_RESISTANCE = 1.0D;

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。两套攻伤口径互斥：
     * {@code meleeAttackBonus}（T1，比例，{@code MULTIPLY_BASE}）与
     * {@code attackPerResistance}（T2/T3，抗性系数，{@code ADDITION}）。
     *
     * @param meleeAttackBonus      T1：手持近战武器时的攻伤比例加成（无则 {@code null}）
     * @param attackPerResistance   T2/T3：每点虚数抗性换算的攻伤点数（无则 {@code null}）
     * @param lifeStealPerResistance T3：每点虚数抗性换算的生命偷取点数（无则 {@code null}）
     */
    private record Profile(String variantId,
                           @Nullable DoubleSupplier meleeAttackBonus,
                           @Nullable DoubleSupplier attackPerResistance,
                           @Nullable DoubleSupplier lifeStealPerResistance,
                           ChatFormatting tooltipStyle) {

        /** T2/T3：攻伤与追加虚数伤害都由虚数抗性换算（T1 不是）。 */
        boolean scalesWithResistance() {
            return attackPerResistance != null;
        }

        /** T3：命中后还要施加虚数侵染。 */
        boolean infectsOnHit() {
            return lifeStealPerResistance != null;
        }
    }

    private static final Profile IMER = new Profile(VARIANT_IMER,
            () -> XlvbConfig.IMER_ATTACK_DAMAGE_BONUS.get(),
            null,
            null,
            ChatFormatting.GOLD);

    private static final Profile DOMINANCE_KEY = new Profile(VARIANT_DOMINANCE_KEY,
            null,
            () -> XlvbConfig.DOMINANCE_KEY_ATTACK_DAMAGE_PER_RESISTANCE.get(),
            null,
            ChatFormatting.AQUA);

    private static final Profile META_MORPH = new Profile(VARIANT_META_MORPH,
            null,
            () -> META_MORPH_ATTACK_PER_RESISTANCE,
            () -> XlvbConfig.META_MORPH_LIFE_STEAL_PER_RESISTANCE.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(IMER, DOMINANCE_KEY, META_MORPH);

    public Imer(Properties properties) {
        super(properties, "dominance_key", "imer", "meta_morph");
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

    /** 取持有者的档位档案；未装配本物品返回 {@code null}。 */
    @Nullable
    private static Profile profileOfWearer(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof Imer);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    /** 某一档要写的攻伤值（不含「是否近战」的门控）。 */
    private static double attackValueFor(Profile profile, double resistance) {
        if (profile.meleeAttackBonus() != null) {
            return profile.meleeAttackBonus().getAsDouble();
        }
        if (profile.attackPerResistance() != null) {
            return resistance * profile.attackPerResistance().getAsDouble();
        }
        return 0.0D;
    }

    /** 某一档要写的生命偷取值（T1/T2 恒 0.0，四舍五入到 4 位与旧实现一致）。 */
    private static double lifeStealFor(Profile profile, double resistance) {
        if (profile.lifeStealPerResistance() == null) {
            return 0.0D;
        }
        return Math.round(resistance * profile.lifeStealPerResistance().getAsDouble() * 10000.0D) / 10000.0D;
    }

    // ================================================================== 属性（声明通道）

    /**
     * 原生通道只输出不依赖使用者属性的常驻部分：T1 的配置攻伤比例（近战限制由库对物品属性统一门控）。
     * T2/T3 的攻伤与生命偷取依赖当前使用者虚数抗性，改由 {@link #declareVariantModifiers} 声明 transient。
     */
    @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        if (profile.meleeAttackBonus() != null) {
            sink.add(Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                    profile.meleeAttackBonus().getAsDouble(), "attack_damage");
        }
    }

    /**
     * T2/T3 的动态攻伤与生命偷取：只在主手切换后的刷新时刻，读取使用者当时的虚数抗性原值（基础默认 0，可为负，
     * 由主手实际安装的同组逐火之蛾「千劫」自身声明现读（权威物品读取，不读玩家总属性，不做 clamp），
     * 按原公式换算并声明为固定 UUID 的 transient 修饰符。
     * T2：攻伤 += 抗性 × 系数；T3：攻伤 += 抗性 × 1，生命偷取 += 抗性 × 系数（四舍五入 4 位）。
     * 切手/卸载时由 {@link #removeVariantModifiers} 摘除；主手不变期间不追踪后续属性变化。
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile == null || profile.meleeAttackBonus() != null) {
            return;
        }
        double resistance = XlvbFlameMothResonance.installedHostResistance(entity, Imer.class, Kalpas.class)
                .orElse(0.0D);
        AttributeHelper.applyModifier(entity, Attributes.ATTACK_DAMAGE, attackValueFor(profile, resistance),
                uuidFor(profile.variantId(), Attributes.ATTACK_DAMAGE), nameOf(profile, "attack_damage"),
                AttributeModifier.Operation.ADD_VALUE);
        if (profile.lifeStealPerResistance() != null) {
            AttributeHelper.applyModifier(entity, AttributeHelper.LIFE_STEAL, lifeStealFor(profile, resistance),
                    uuidFor(profile.variantId(), AttributeHelper.LIFE_STEAL), nameOf(profile, "life_steal"),
                    AttributeModifier.Operation.ADD_VALUE);
        }
    }

    /** 卸载钩子：摘掉本系列全部档位的两个 UUID（旧三档各自的 {@code removeModifiers}）。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, Attributes.ATTACK_DAMAGE,
                    uuidFor(profile.variantId(), Attributes.ATTACK_DAMAGE));
            AttributeHelper.removeModifier(entity, AttributeHelper.LIFE_STEAL,
                    uuidFor(profile.variantId(), AttributeHelper.LIFE_STEAL));
        }
    }

    /** 修饰符 name 段：{@code xlvergilbaubles.<变体>.<属性>}。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("melee");
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 判断某个伤害源是不是本工程自己发起的虚数伤害（旧
     * {@code event.getSource().is(TccDamageSources.IMAGINARY_DAMAGE_TAG)}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingIncomingDamageEvent}（{@code EventPriority.LOWEST}）
     * 的第一道过滤 —— 是虚数伤害就整个跳过，避免「虚数伤害再触发虚数伤害」的自激循环。
     * 调用方还应确认这是一次真实的主动攻击（能解析出持有者），本方法不做这个判断。</p>
     */
    public static boolean isOwnImaginarySource(@Nullable DamageSource source) {
        return source != null && source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG);
    }

    /**
     * 本次近战命中的追加虚数伤害数值（纯数值，不派发）。
     *
     * <ul>
     *   <li>T1：{@code 0.0}（不追加伤害）。</li>
     *   <li>T2：主手武器上实际安装的同组千劫件自身声明的虚数抗性本身，四舍五入到 4 位；未安装该件时为 0。</li>
     *   <li>T3：{@code 攻击伤害 × (R ÷ 100) × 配置倍率}（不取整）；R 只取主手武器上实际安装的同组千劫件
     *       自身声明的虚数抗性，未安装该件时为 0。</li>
     * </ul>
     *
     * <p>T2 支配之键：平添虚数伤害按主手武器上实际安装的同组逐火之蛾「千劫」自身声明的虚数抗性实时结算，
     * 不读玩家总属性、不读配置默认值、不缓存。
     * T3 元形态：攻击伤害基数取事件当下攻击者的实际 {@code ATTACK_DAMAGE}；虚数抗性 R 通过 TCCLib
     * 属性收集接口从主手武器上实际安装的同组逐火之蛾「千劫」ItemStack 现场读取其自身声明的数值，
     * 不直接读配置、不读玩家自身抗性，也不缓存；没有安装千劫时返回 0。负数/零由调用方跳过。</p>
     */
    public static double imaginaryDamageBonus(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null || attacker == null || !profile.scalesWithResistance()) {
            return 0.0D;
        }
        if (profile.lifeStealPerResistance() == null) {
            // T2 支配之键：事件当下现读主手实际安装的同组千劫自身声明抗性，平添等同其点数的虚数伤害。
            OptionalDouble hostResistance = XlvbFlameMothResonance.installedHostResistance(
                    attacker, Imer.class, Kalpas.class);
            if (!hostResistance.isPresent()) {
                return 0.0D;
            }
            double resistance = hostResistance.getAsDouble();
            return Math.round(resistance * 10000.0D) / 10000.0D;
        }
        // T3 元形态：仅主手武器实际安装同组逐火之蛾「千劫」时生效；R 取该实际安装件现场声明的抗性，
        // 实际伤害 = 本次实际攻击伤害 × (R ÷ 100) × 神之键配置倍率 = 本次实际攻击伤害 × 百分比点数 ÷ 100。
        double coefficient = XlvbConfig.META_MORPH_IMAGINARY_DAMAGE_SCALE.get();
        OptionalDouble fixedPercent = XlvbFlameMothResonance.installedHostDamagePercent(
                attacker, Imer.class, Kalpas.class, coefficient);
        if (!fixedPercent.isPresent()) {
            return 0.0D;
        }
        double attackDamage = attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
        return attackDamage * fixedPercent.getAsDouble() / 100.0D;
    }

    /**
     * 近战命中的虚数追加伤害 + 侵染派发 —— 旧 {@code DominanceKey.onLivingHurt} /
     * {@code MetaMorph.onLivingHurt}（都是 {@code EventPriority.LOWEST}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingIncomingDamageEvent}（{@code EventPriority.LOWEST}）
     * —— 先过 {@link #isOwnImaginarySource}、服务端、攻击者是本次伤害的主动来源、
     * 装配 {@code dominance_key} 或 {@code meta_morph} 档、目标未濒死且不是自己。
     * T3 在追加伤害之后还会施加虚数侵染（{@link ImaginaryInfectionHelper#resolveMaxLevel}）。</p>
     *
     * <p>旧实现自己 new 了一次 {@code TccDamageSources.imaginaryDamageMelee} 并调
     * {@code applyImaginaryDamage}；本工程统一走 {@link XlvbImaginaryHandler#applyImaginaryDamage}
     * （唯一带重入保护与 {@code bypasses_cooldown} 的入口），口径一致。</p>
     */
    public static void onMeleeHurt(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        if (attacker == null || target == null || target == attacker) {
            return;
        }
        if (attacker.level().isClientSide() || target.level().isClientSide()) {
            return;
        }
        if (target.isDeadOrDying()) {
            return;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null || !profile.scalesWithResistance()) {
            return;
        }
        double imaginary = imaginaryDamageBonus(attacker);
        if (imaginary <= 0.0D) {
            return;
        }
        XlvbImaginaryHandler.applyImaginaryDamage(target,
                XlDamageSources.imaginaryDamageMelee(target.level(), attacker), (float) imaginary);
        if (profile.infectsOnHit()) {
            XlvbImaginaryHandler.applyInfection(target, attacker, ImaginaryInfectionHelper.resolveMaxLevel(attacker));
        }
    }

    // ================================================================== tooltip

    /**
     * T3 元形态的 tooltip 数值：只有客户端当前持有者主手武器确实安装了同组逐火之蛾「千劫」实际配对件时，
     * 才从该安装件自身声明现读抗性 R（权威物品读取，支持未来单件成长），再乘以本神之键配置倍率得到
     * 占本次攻击伤害的百分比点数；独立物品栏/无实际配对件返回 empty，绝不拿配置默认值猜数。
     */
    private static OptionalDouble metaMorphImaginaryPercentForTooltip(ItemStack stack) {
        OptionalDouble resistance = XlvbFlameMothResonance.tooltipInstalledHostResistance(stack, Kalpas.class);
        if (!resistance.isPresent()) {
            return OptionalDouble.empty();
        }
        double scale = Math.max(0.0D, XlvbConfig.META_MORPH_IMAGINARY_DAMAGE_SCALE.get());
        return OptionalDouble.of(Math.max(0.0D, resistance.getAsDouble()) * scale);
    }

    /**
     * T2 支配之键的 tooltip 数值：只有客户端当前持有者主手武器确实安装了同组逐火之蛾「千劫」实际配对件时，
     * 才返回从该安装件自身声明现读的虚数抗性点数（实际追加虚数伤害即该点数，四舍五入 4 位后展示）；
     * 独立物品栏/无实际配对件返回 empty，只显示通用功能与条件文案。
     */
    private static OptionalDouble dominanceImaginaryDamageForTooltip(ItemStack stack) {
        OptionalDouble resistance = XlvbFlameMothResonance.tooltipInstalledHostResistance(stack, Kalpas.class);
        if (!resistance.isPresent()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(Math.round(resistance.getAsDouble() * 10000.0D) / 10000.0D);
    }

    /**
     * 效果文案逐行对齐 TCC 1.5.7 的 {@code Imer} / {@code DominanceKey} / {@code MetaMorph}：
     * T1（金）攻击伤害百分比 + 「效果受到最大生命值影响」；T2（白）按虚数抗性折算的攻击伤害 +
     * 附加虚数伤害 + 抗性提示；T3（红）攻击伤害、生命偷取、抗性提示、附加虚数伤害。
     * T2/T3 的攻伤（以及 T3 生命偷取）用自然语句说明「每点虚数抗性」提高多少：攻伤为点数（配置原值），
     * 生命偷取为比例值 ×100 转成的显示百分比（0.01 → 1.0%）；它们随当前使用者的总虚数抗性在切换主手时刷新。
     * T3 的附加虚数伤害取决于同武器实际安装的同组「千劫」自身抗性：仅当 tooltip 能解析到当前持有者武器里的
     * 实际配对件时才展示由该件算出的准确百分比，否则只展示功能与正面条件文案，不用配置默认值虚报数值。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            if (profile == IMER) {
                // T1 伊默尔（金）：配置比例折算为百分比，句式与上游 formatModifierTooltip 一致。
                builder.blank();
                builder.modifier(profile.meleeAttackBonus().getAsDouble() * 100.0D, "%.0f%%",
                        AttributeHelper.ATTACK_DAMAGE.value().getDescriptionId(), ChatFormatting.GOLD);
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_max_health")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.blank();
            } else if (profile == DOMINANCE_KEY) {
                // T2 支配之键（白）：每点千劫抗性提高配置点数攻伤；附加虚数伤害仅实际解析到已安装的同组千劫时显示准确点数。
                builder.blank();
                builder.line(Component.translatable("item.xlvergilbaubles.dominance_key.attack_per_resistance",
                        String.format("%.2f", profile.attackPerResistance().getAsDouble()))
                        .withStyle(ChatFormatting.WHITE));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                OptionalDouble pairedDamage = dominanceImaginaryDamageForTooltip(stack);
                if (pairedDamage.isPresent()) {
                    builder.line(Component.translatable("item.xlvergilbaubles.dominance_key.special_damage",
                            String.format("%.1f", pairedDamage.getAsDouble()))
                            .withStyle(ChatFormatting.WHITE));
                } else {
                    builder.line(Component.translatable("item.xlvergilbaubles.dominance_key.special_damage.generic")
                            .withStyle(ChatFormatting.WHITE));
                }
                builder.line(Component.translatable("tooltip.xlvergilbaubles.flame_moth_required",
                        Component.translatable("item.xlvergilbaubles.kalpas")).withStyle(ChatFormatting.GRAY));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.hand_switch_note")
                        .withStyle(ChatFormatting.GRAY));
                builder.blank();
            } else if (profile == META_MORPH) {
                // T3 Meta-Morph（红）：每点抗性提高 1.00 点攻伤；生命偷取比例 ×100 转显示百分比；附加虚数伤害为条件数值。
                builder.blank();
                builder.line(Component.translatable("item.xlvergilbaubles.meta_morph.attack_per_resistance",
                        String.format("%.2f", META_MORPH_ATTACK_PER_RESISTANCE))
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("item.xlvergilbaubles.meta_morph.life_steal_per_resistance",
                        String.format("%.1f", profile.lifeStealPerResistance().getAsDouble() * 100.0D))
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                OptionalDouble pairedDamage = metaMorphImaginaryPercentForTooltip(stack);
                if (pairedDamage.isPresent()) {
                    builder.line(Component.translatable("item.xlvergilbaubles.meta_morph.special_damage",
                            String.format("%.1f", pairedDamage.getAsDouble()))
                            .withStyle(ChatFormatting.RED));
                } else {
                    builder.line(Component.translatable("item.xlvergilbaubles.meta_morph.special_damage.generic")
                            .withStyle(ChatFormatting.RED));
                }
                builder.line(Component.translatable("tooltip.xlvergilbaubles.flame_moth_required",
                        Component.translatable("item.xlvergilbaubles.kalpas")).withStyle(ChatFormatting.GRAY));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.hand_switch_note")
                        .withStyle(ChatFormatting.GRAY));
                builder.blank();
            }
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
