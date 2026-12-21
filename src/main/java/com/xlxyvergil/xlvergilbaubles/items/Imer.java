package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryInfectionHelper;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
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
 *   <li><b>T2 支配之键</b>：{@code ATTACK_DAMAGE += 虚数抗性 × 系数}；近战命中额外造成一次
 *       「虚数抗性」点虚数伤害。</li>
 *   <li><b>T3 元形态</b>：{@code ATTACK_DAMAGE += 虚数抗性}、
 *       {@code LIFE_STEAL += 虚数抗性 × 系数}；近战命中额外造成
 *       {@code (虚数抗性 ÷ 100) × 攻伤 × 倍率} 点虚数伤害，并对目标施加虚数侵染。</li>
 * </ul>
 *
 * <p><b>关于「投射物 / 箭矢」</b>：旧工程这三个类<b>完全不涉及</b>
 * {@code ProjectileImpactEvent} / {@code EntityJoinLevelEvent}，也没有任何箭矢增益或转化逻辑，
 * 只有上面这些近战数值，所以本类不涉及任何投射物逻辑。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}）：同一 (变体, 属性) 永远算出同一个
 * UUID，否则卸下时装不上、重装会叠加修饰符。</p>
 *
 * <p><b>条件性属性全档兜底</b>：{@code ATTACK_DAMAGE} 与 {@code LIFE_STEAL} 每档都声明
 * （T1 的攻伤在非近战状态写 {@code 0.0}，T1/T2 的生命偷取恒写 {@code 0.0}）。
 * 父类声明引擎只增改、从不删除未声明的 UUID，漏声明会把上一档的加成永久留在实体身上。</p>
 */
public class Imer extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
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

    /** 取佩戴者的档位档案；未佩戴本物品返回 {@code null}。 */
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

    /** 实体当前的虚数抗性（默认 20，可为负；旧实现就是直接读属性，不做 clamp）。 */
    private static double resistanceOf(@Nullable LivingEntity entity) {
        if (entity == null) {
            return 0.0D;
        }
        return entity.getAttributeValue(XlAttributes.imaginaryDamageResistance());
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
     * 三档的属性差异全部在这里落地（旧 {@code Imer.declareModifiers} /
     * {@code DominanceKey.declareModifiers} / {@code MetaMorph.declareModifiers}）。
     *
     * <p>T1 的攻伤是「手持近战武器」条件性加成，非近战状态必须写 {@code 0.0}；
     * T2/T3 的攻伤与 T3 的生命偷取在旧实现里<b>不看武器</b>（由实体虚数抗性换算），此处忠实保留。</p>
     */
        @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        // T1 固定配置；T2/T3 读取安装时按绑定玩家抗性换算并固化的快照，输出仍由原生通道按近战门控。
        if (profile.meleeAttackBonus() != null) {
            sink.add(Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                    profile.meleeAttackBonus().getAsDouble(), "attack_damage");
        } else {
            sink.add(Attributes.ATTACK_DAMAGE, AttributeModifier.Operation.ADD_VALUE,
                    storedBoundAttack(self), "attack_damage");
            sink.add(AttributeHelper.LIFE_STEAL, AttributeModifier.Operation.ADD_VALUE,
                    storedBoundLifeSteal(self), "life_steal");
        }
    }

    /** 安装派生公式：只读绑定玩家当前虚数抗性，换算 T2/T3 攻伤与生命偷取并固化到根 NBT。 */
    public static void captureBoundModifiers(ItemStack boundMod, @Nullable LivingEntity boundOwner) {
        if (boundMod == null || boundMod.isEmpty() || boundOwner == null) {
            return;
        }
        Profile profile = xlProfileOf(boundMod);
        if (profile == null || profile.meleeAttackBonus() != null) {
            return;
        }
        double resistance = resistanceOf(boundOwner);
        XlvbBoundAttributeSnapshots.putDouble(boundMod, XlvbBoundAttributeSnapshots.TAG_ATTACK_DAMAGE,
                attackValueFor(profile, resistance));
        XlvbBoundAttributeSnapshots.putDouble(boundMod, XlvbBoundAttributeSnapshots.TAG_LIFE_STEAL,
                lifeStealFor(profile, resistance));
    }

    public static double storedBoundAttack(ItemStack stack) {
        return XlvbBoundAttributeSnapshots.getDouble(stack, XlvbBoundAttributeSnapshots.TAG_ATTACK_DAMAGE);
    }

    public static double storedBoundLifeSteal(ItemStack stack) {
        return XlvbBoundAttributeSnapshots.getDouble(stack, XlvbBoundAttributeSnapshots.TAG_LIFE_STEAL);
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

    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 判断某个伤害源是不是本工程自己发起的虚数伤害（旧
     * {@code event.getSource().is(TccDamageSources.IMAGINARY_DAMAGE_TAG)}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingIncomingDamageEvent}（{@code EventPriority.LOWEST}）
     * 的第一道过滤 —— 是虚数伤害就整个跳过，避免「虚数伤害再触发虚数伤害」的自激循环。
     * 调用方还应确认这是一次真实的主动攻击（能解析出佩戴者），本方法不做这个判断。</p>
     */
    public static boolean isOwnImaginarySource(@Nullable DamageSource source) {
        return source != null && source.is(XlDamageSources.IMAGINARY_DAMAGE_TAG);
    }

    /**
     * 本次近战命中的追加虚数伤害数值（纯数值，不派发）。
     *
     * <ul>
     *   <li>T1：{@code 0.0}（旧 {@code Imer} 没有追加伤害）。</li>
     *   <li>T2：虚数抗性本身，四舍五入到 4 位。</li>
     *   <li>T3：{@code (虚数抗性 ÷ 100) × 攻击伤害 × 配置倍率}（不取整，与旧实现一致）。</li>
     * </ul>
     *
     * <p>数值可以因为负抗性/负攻伤变成负数，调用方应按 {@code <= 0} 跳过。</p>
     */
    public static double imaginaryDamageBonus(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null || !profile.scalesWithResistance()) {
            return 0.0D;
        }
        double resistance = resistanceOf(attacker);
        if (profile.lifeStealPerResistance() == null) {
            // T2：加成值 = 虚数抗性
            return Math.round(resistance * 10000.0D) / 10000.0D;
        }
        // T3：抗性比例 × 当前攻伤 × 配置倍率
        double attackDamage = attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
        return (resistance / 100.0D) * attackDamage
                * XlvbConfig.META_MORPH_IMAGINARY_DAMAGE_SCALE.get();
    }

    /**
     * 近战命中的虚数追加伤害 + 侵染派发 —— 旧 {@code DominanceKey.onLivingHurt} /
     * {@code MetaMorph.onLivingHurt}（都是 {@code EventPriority.LOWEST}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingIncomingDamageEvent}（{@code EventPriority.LOWEST}）
     * —— 先过 {@link #isOwnImaginarySource}、服务端、攻击者是本次伤害的主动来源、
     * 佩戴 {@code dominance_key} 或 {@code meta_morph} 档、手持近战武器、目标未濒死且不是自己。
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
        if (!GunTypeChecker.isHoldingMeleeWeapon(attacker)) {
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
     * 效果文案逐行对齐 TCC 1.5.7 的 {@code Imer} / {@code DominanceKey} / {@code MetaMorph}：
     * T1（金）攻击伤害百分比 + 「效果受到最大生命值影响」；T2（白）按虚数抗性折算的攻击伤害 +
     * 附加虚数伤害 + 抗性提示；T3（红）攻击伤害、生命偷取、抗性提示、附加虚数伤害。
     * T2/T3 的动态数值只读佩戴者当前属性，未佩戴时按上游口径显示 0。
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
                // T2 支配之键（白）：攻伤 = 虚数抗性 × 每点系数（默认 0.5），附加虚数伤害 = 虚数抗性本身。
                double attackFromResistance = 0.0D;
                double imaginaryDamage = 0.0D;
                if (level != null && level.isClientSide()) {
                    LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                    if (wearer != null) {
                        double resistance = resistanceOf(wearer);
                        imaginaryDamage = resistance;
                    }
                }
                attackFromResistance = storedBoundAttack(stack);
                builder.blank();
                builder.modifier(attackFromResistance, "%.1f",
                        AttributeHelper.ATTACK_DAMAGE.value().getDescriptionId(), ChatFormatting.WHITE);
                builder.line(Component.translatable("item.xlvergilbaubles.dominance_key.special_damage",
                        String.format("%.2f", imaginaryDamage)).withStyle(ChatFormatting.WHITE));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.blank();
            } else if (profile == META_MORPH) {
                // T3 Meta-Morph（红）：攻伤 1:1 抗性、生命偷取 = 抗性 × 系数、附加虚数伤害 = 抗性% × 当前攻伤 × 倍率。
                double attackFromResistance = 0.0D;
                double lifeStealFromResistance = 0.0D;
                double imaginaryDamage = 0.0D;
                if (level != null && level.isClientSide()) {
                    LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                    if (wearer != null) {
                        double resistance = resistanceOf(wearer);
                        double attackDamage = wearer.getAttributeValue(Attributes.ATTACK_DAMAGE);
                        imaginaryDamage = (resistance / 100.0D) * attackDamage
                                * XlvbConfig.META_MORPH_IMAGINARY_DAMAGE_SCALE.get();
                    }
                }
                attackFromResistance = storedBoundAttack(stack);
                lifeStealFromResistance = storedBoundLifeSteal(stack);
                builder.blank();
                builder.modifier(attackFromResistance, "%.1f",
                        AttributeHelper.ATTACK_DAMAGE.value().getDescriptionId(), ChatFormatting.RED);
                builder.modifier(lifeStealFromResistance, "%.2f",
                        AttributeHelper.LIFE_STEAL.value().getDescriptionId(), ChatFormatting.RED);
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.line(Component.translatable("item.xlvergilbaubles.meta_morph.special_damage",
                        String.format("%.2f", imaginaryDamage)).withStyle(ChatFormatting.RED));
                builder.blank();
            }
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
