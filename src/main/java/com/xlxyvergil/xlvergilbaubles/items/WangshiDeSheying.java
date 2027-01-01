package com.xlxyvergil.xlvergilbaubles.items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「往事·蛇影」系列（{@link #SERIES} = {@code sheying_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档三个类：{@code WangshiDeSheying}（T1）、{@code SiZhiYi}（T2）、
 * {@code Shesha}（T3）。三档<b>都没有持有者属性</b>，全部是狙击枪命中驱动的两个效果：</p>
 * <ul>
 *   <li><b>掠夺增益</b>：狙击命中后按概率从目标身上的「有益效果」里随机移除一个（三档都有）。</li>
 *   <li><b>蛇影溅射</b>：以命中目标为中心的范围溅射（旧工程住在 {@code SerpentSplashHandler}，
 *       按优先级取装配档位）；本批只暴露数值与半径，派发交给 S5 的 {@code SplashMagic}。</li>
 * </ul>
 *
 * <p>档位差异：</p>
 * <ul>
 *   <li>T1 {@code wangshi_de_sheying}：移除概率 = 配置常数 {@code removeChance}（默认 1%）。</li>
 *   <li>T2 {@code si_zhi_yi}：同构，概率 5%，溅射百分比 20%。</li>
 *   <li>T3 {@code shesha}：移除概率 = <b>虚数抗性概率 × 配置系数</b>；枪伤整体转虚数（转伤门）；
 *       命中<b>无条件</b>施加虚数崩解。</li>
 * </ul>
 *
 * <p><b>属性声明全档兜底</b>：本系列三档在旧工程里不声明任何属性，因此
 * {@link #declareVariantModifiers} 留空即可 —— 没有属性就不存在「未声明的 UUID 残留」问题。
 * 将来若加属性，必须三档都声明（不生效写 0.0），不能靠 {@code removeModifier}。</p>
 */
public class WangshiDeSheying extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "sheying_tdk";

    private static final String VARIANT_WANGSHI_DE_SHEYING = "wangshi_de_sheying";
    private static final String VARIANT_SI_ZHI_YI = "si_zhi_yi";
    private static final String VARIANT_SHESHA = "shesha";

    static {
        // 旧 Shesha.onGunHurtPre：手持狙击枪时把这一发枪伤转成虚数
        ImaginaryConversionHelper.registerConversionGate(WangshiDeSheying::shouldConvert);
    }

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param resistanceBasedChance 移除概率是否由「虚数抗性 × 系数」换算（仅 T3）
     * @param removeChance          固定移除概率（T1/T2）；T3 为 {@code null}
     * @param collapsesOnHit        命中后是否无条件施加崩解（仅 T3）
     * @param convertsGunDamage     枪伤是否转虚数（仅 T3）
     */
    private record Profile(String variantId,
                           boolean resistanceBasedChance,
                           @Nullable DoubleSupplier removeChance,
                           boolean collapsesOnHit,
                           boolean convertsGunDamage,
                           DoubleSupplier splashRadius,
                           DoubleSupplier splashPercent,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile WANGSHI_DE_SHEYING = new Profile(VARIANT_WANGSHI_DE_SHEYING,
            false,
            () -> XlvbConfig.WANGSHI_DE_SHEYING_REMOVE_CHANCE.get(),
            false,
            false,
            () -> XlvbConfig.WANGSHI_DE_SHEYING_SPLASH_RADIUS.get(),
            () -> XlvbConfig.WANGSHI_DE_SHEYING_SPLASH_PERCENT.get(),
            ChatFormatting.GOLD);

    private static final Profile SI_ZHI_YI = new Profile(VARIANT_SI_ZHI_YI,
            false,
            () -> XlvbConfig.SI_ZHI_YI_REMOVE_CHANCE.get(),
            false,
            false,
            () -> XlvbConfig.SI_ZHI_YI_SPLASH_RADIUS.get(),
            () -> XlvbConfig.SI_ZHI_YI_SPLASH_PERCENT.get(),
            ChatFormatting.AQUA);

    private static final Profile SHESHA = new Profile(VARIANT_SHESHA,
            true,
            null,
            true,
            true,
            () -> XlvbConfig.SHESHA_SPLASH_RADIUS.get(),
            () -> XlvbConfig.SHESHA_SPLASH_PERCENT.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(WANGSHI_DE_SHEYING, SI_ZHI_YI, SHESHA);

    public WangshiDeSheying() {
        super("shesha", "si_zhi_yi", "wangshi_de_sheying");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "shesha", "si_zhi_yi", "wangshi_de_sheying");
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
                stack -> WangshiDeSheying.is(stack));
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    // ================================================================== 属性（声明通道）

    /**
     * 本系列三档在旧工程里都不带持有者属性（旧 {@code declareModifiers} 全空），
     * 因此这里什么都不声明。保持覆写是为了让「本类确实没有属性」这件事显式可见，
     * 也方便将来加属性时按全档兜底规则补上。
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 无属性：三档都不声明任何修饰符
    }

    /**
     * 卸载钩子。没有声明过任何属性，故无 UUID 可摘；保留覆写以防将来加属性时漏掉清理
     * （届时必须遍历 {@link #PROFILES} 摘掉全部档位的全部 UUID）。
     */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        // 无属性：三档都没有声明过修饰符
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("sniper");
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * T3 的枪伤转虚数判定 —— 旧 {@code Shesha.onGunHurtPre}（第 60–72 行）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}（HIGH，由
     * {@link ImaginaryConversionHelper} 转伤门统一调用）—— 服务端、攻击者装配 {@code shesha} 档。</p>
     *
     * <p><b>不判枪种</b>：旧 {@code Shesha.onGunHurtPre} 只判「装配」，本实现一致 ——
     * 本方法里<b>没有</b>任何武器判定（{@code getWeaponTypeRestriction()} 只约束属性声明通道，
     * 不参与转伤门）。</p>
     */
    public static boolean shouldConvert(EntityHurtByGunEvent.Pre event) {
        if (event == null) {
            return false;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide()) {
            return false;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null || !profile.convertsGunDamage()) {
            return false;
        }
        return true;
    }

    /**
     * 本档「掠夺增益」的实际触发概率（不再掷骰，纯数值）。
     *
     * <ul>
     *   <li>T1 / T2：配置常数 {@code removeChance}，clamp 到 0..1。</li>
     *   <li>T3：攻击者主手实际安装的同组逐火之蛾「梅比乌斯」自身声明的虚数抗性 × {@code sheshaBuffRemovalFactor}
     *       （默认 1%），clamp 到 0..1；未实际安装该件时为 0。</li>
     * </ul>
     */
    public static double buffRemovalChance(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return 0.0D;
        }
        if (profile.resistanceBasedChance()) {
            // 神之键效果：命中事件当下现读攻击者主手实际安装的同组逐火之蛾「梅比乌斯」自身声明的虚数抗性
            // （权威物品读取，负值按 0），不读玩家总属性 / NBT 快照 / 缓存；未实际安装该件时按 0。
            return Math.max(0.0D, Math.min(1.0D,
                    XlvbFlameMothResonance.installedHostResistance(
                            attacker, WangshiDeSheying.class, Mebius.class).orElse(0.0D)
                            * XlvbConfig.SHESHA_BUFF_REMOVAL_FACTOR.get()));
        }
        if (profile.removeChance() == null) {
            return 0.0D;
        }
        return Math.max(0.0D, Math.min(1.0D, profile.removeChance().getAsDouble()));
    }

    /**
     * 掠夺增益：按 {@link #buffRemovalChance} 掷骰，命中则从目标的有益效果里随机移除一个。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} 与
     * {@code EntityKillByGunEvent}（{@code EventPriority.LOWEST}）—— 服务端、攻击者装配本系列、
     * 主手安装件有效、目标存活。可用 {@link #onGunHurtPost} 一次完成本方法与崩解。</p>
     *
     * @return 是否真的移除了一个效果
     */
    public static boolean tryRemoveBeneficialEffect(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        if (attacker == null || target == null) {
            return false;
        }
        if (attacker.level().isClientSide() || target.level().isClientSide()) {
            return false;
        }
        if (target.isDeadOrDying()) {
            return false;
        }
        double chance = buffRemovalChance(attacker);
        if (chance <= 0.0D || attacker.getRandom().nextDouble() >= chance) {
            return false;
        }
        List<MobEffectInstance> removable = new ArrayList<>();
        for (MobEffectInstance instance : target.getActiveEffects()) {
            if (instance.getEffect().value().isBeneficial()) {
                removable.add(instance);
            }
        }
        if (removable.isEmpty()) {
            return false;
        }
        MobEffectInstance chosen = removable.get(attacker.getRandom().nextInt(removable.size()));
        return target.removeEffect(chosen.getEffect());
    }

    /**
     * 命中后的单目标结算：T3 无条件崩解 + 三档的掠夺增益。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} /
     * {@code EntityKillByGunEvent}（LOWEST）—— 服务端、攻击者装配本系列、
     * 目标为存活的 {@link LivingEntity} 且不是攻击者自己。致死命中只发 Kill 事件，所以 S5 必须两个
     * 事件都调本方法。</p>
     */
    public static void onGunHurtPost(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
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
        if (profile == null) {
            return;
        }
        if (profile.collapsesOnHit()) {
            XlvbImaginaryHandler.applyCollapse(target, attacker);
        }
        tryRemoveBeneficialEffect(attacker, target);
    }

    /**
     * 蛇影溅射的伤害数值：{@code 主手狙击枪面板伤害 × splashPercent}。
     *
     * <p>旧 {@code SerpentSplashHandler} 用同一口径（面板伤害乘百分比），并把溅射伤害以
     * 魔法伤害类型派发；<b>本方法不做范围查询、不派发伤害</b>，S5 拿它交给
     * {@code SplashMagic.apply(attacker, hurtEntity, radius, amount)}。</p>
     */
    public static float computeSplashAmount(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null || attacker == null) {
            return 0.0F;
        }
        double percent = Math.max(0.0D, Math.min(1.0D, profile.splashPercent().getAsDouble()));
        if (percent <= 0.0D) {
            return 0.0F;
        }
        double panel = GunTypeChecker.getMainHandGunDamage(attacker, GunTypeChecker.ALL_GUN_TYPES);
        double splash = panel * percent;
        return (float) (Math.round(splash * 10000.0D) / 10000.0D);
    }

    /** 本档的溅射半径（格）；未装配返回 0。 */
    public static double splashRadius(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return 0.0D;
        }
        return Math.max(0.0D, profile.splashRadius().getAsDouble());
    }

    // ================================================================== tooltip

    /**
     * 效果文案逐行对齐 TCC 1.5.7 的 {@code WangshiDeSheying} / {@code SiZhiYi} / {@code Shesha}：
     * 紧跟头部、不加前导空行。T1 / T2 均为金色：概率移除正面效果一行 + 蛇影溅射四行（半径与
     * 枪械面板百分比取各自配置），没有转虚数或崩解行；T3 舍沙为金色「造成伤害时移除目标1个正面buff」、
     * 金色「伤害转化为虚数伤害」、亮紫色抗性提示、金色溅射四行，最后红色「攻击必定触发虚数崩解」。
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            if (profile.resistanceBasedChance()) {
                // T3 舍沙：移除概率由实际安装的同组逐火之蛾「梅比乌斯」自身抗性驱动，文案不带数字；灰行标明安装条件。
                builder.line(Component.translatable("item.xlvergilbaubles.infinite.key_effect_resistance")
                        .withStyle(ChatFormatting.GOLD));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.flame_moth_required",
                        Component.translatable("item.xlvergilbaubles.mebius")).withStyle(ChatFormatting.GRAY));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                        .withStyle(ChatFormatting.GOLD));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                appendSerpentSplash(builder, profile, ChatFormatting.GOLD);
                builder.line(Component.translatable("tooltip.xlvergilbaubles.always_imaginary_collapse")
                        .withStyle(ChatFormatting.RED));
            } else {
                // T1 / T2：固定概率移除一个正面效果 + 蛇影溅射，全部金色。
                String chance = String.format("%.0f", profile.removeChance().getAsDouble() * 100.0D);
                builder.line(Component.translatable("item.xlvergilbaubles.infinite.key_effect", chance)
                        .withStyle(ChatFormatting.GOLD));
                appendSerpentSplash(builder, profile, ChatFormatting.GOLD);
            }
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }

    /** 蛇影溅射四行（上游 {@code tcc.tooltip.serpent_splash.line1..4}）。 */
    private static void appendSerpentSplash(TooltipBuilder builder, Profile profile, ChatFormatting style) {
        String radius = String.format("%.0f", profile.splashRadius().getAsDouble());
        String percent = String.format("%.0f", profile.splashPercent().getAsDouble() * 100.0D);
        builder.line(Component.translatable("tooltip.xlvergilbaubles.serpent_splash.line1", radius, percent)
                .withStyle(style));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.serpent_splash.line2", radius, percent)
                .withStyle(style));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.serpent_splash.line3", radius, percent)
                .withStyle(style));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.serpent_splash.line4", radius, percent)
                .withStyle(style));
    }
}
