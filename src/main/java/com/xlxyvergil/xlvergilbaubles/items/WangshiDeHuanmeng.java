package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「往事·幻梦」系列（{@link #SERIES} = {@code huanmeng_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档三个类：{@code WangshiDeHuanmeng}（T1）、{@code YeZhiTong}（T2）、
 * {@code LaZhiYan}（T3）。三档<b>都没有佩戴者属性</b>，都是<b>霰弹枪</b>命中驱动：</p>
 * <ul>
 *   <li>命中时按「虚数抗性概率」整次放大伤害（{@code amount × damageMultiplier}，
 *       旧 T1 1.5 / T2 1.8 / T3 2.0）。</li>
 *   <li>T3 额外：枪伤转虚数（转伤门）+ 命中施加虚数崩解。</li>
 * </ul>
 *
 * <p><b>关于「梦境内外的状态切换」</b>：旧工程这三档<b>并没有</b>任何梦境维度/状态机逻辑，
 * 只有上面这条抗性概率倍率，因此本类无需 {@code TODO(S5)} 占位——已在报告中说明该描述不成立。</p>
 */
public class WangshiDeHuanmeng extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "huanmeng_tdk";

    private static final String VARIANT_WANGSHI_DE_HUANMENG = "wangshi_de_huanmeng";
    private static final String VARIANT_YE_ZHI_TONG = "ye_zhi_tong";
    private static final String VARIANT_LA_ZHI_YAN = "la_zhi_yan";

    static {
        // 旧 LaZhiYan.onGunHurtPre：手持霰弹枪时把这一发枪伤转成虚数
        ImaginaryConversionHelper.registerConversionGate(WangshiDeHuanmeng::shouldConvert);
    }

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param damageMultiplier  触发时的整次伤害倍率
     * @param collapsesOnHit    命中后是否施加崩解（仅 T3）
     * @param convertsGunDamage 枪伤是否转虚数（仅 T3）
     */
    private record Profile(String variantId,
                           DoubleSupplier damageMultiplier,
                           boolean collapsesOnHit,
                           boolean convertsGunDamage,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile WANGSHI_DE_HUANMENG = new Profile(VARIANT_WANGSHI_DE_HUANMENG,
            () -> XlvbConfig.WANGSHI_DE_HUANMENG_DAMAGE_MULTIPLIER.get(),
            false,
            false,
            ChatFormatting.GOLD);

    private static final Profile YE_ZHI_TONG = new Profile(VARIANT_YE_ZHI_TONG,
            () -> XlvbConfig.YE_ZHI_TONG_DAMAGE_MULTIPLIER.get(),
            false,
            false,
            ChatFormatting.AQUA);

    private static final Profile LA_ZHI_YAN = new Profile(VARIANT_LA_ZHI_YAN,
            () -> XlvbConfig.LA_ZHI_YAN_DAMAGE_MULTIPLIER.get(),
            true,
            true,
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(WANGSHI_DE_HUANMENG, YE_ZHI_TONG, LA_ZHI_YAN);

    public WangshiDeHuanmeng(Properties properties) {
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

    /** 取佩戴者的档位档案；未佩戴本物品返回 {@code null}。 */
    @Nullable
    private static Profile profileOfWearer(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = CurioSearchHelper.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof WangshiDeHuanmeng);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return profileOf(worn);
    }

    // ================================================================== 属性（声明通道）

    /**
     * 本系列三档在旧工程里都不带佩戴者属性（旧 {@code declareModifiers} 全空），因此这里不声明任何修饰符。
     * 将来若加属性，必须三档都声明（不生效写 0.0），不能靠 {@code removeModifier}。
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
        // 无属性：三档都不声明任何修饰符
    }

    /** 卸载钩子：没有声明过属性，无 UUID 可摘。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        // 无属性：三档都没有声明过修饰符
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("shotgun");
    }

    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * T3 的枪伤转虚数判定 —— 旧 {@code LaZhiYan.onGunHurtPre}（第 82–94 行）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}（HIGH，由
     * {@link ImaginaryConversionHelper} 转伤门统一调用）—— 服务端、攻击者佩戴 {@code la_zhi_yan} 档、
     * 手持霰弹枪。</p>
     *
     * <p><b>有意偏离</b>：旧实现只判「佩戴」不看武器类型（任意枪都会转伤）；新实现要求手持霰弹枪。</p>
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
        return GunTypeChecker.isHoldingShotgun(attacker);
    }

    /**
     * 触发概率 = {@code ImaginaryResistanceHelper.getResistanceProbability(attacker)}（虚数抗性 ÷ 100，clamp 0..1）。
     * 三档共用同一概率，只差倍率。
     */
    public static double triggerChance(@Nullable LivingEntity attacker) {
        if (profileOfWearer(attacker) == null) {
            return 0.0D;
        }
        return ImaginaryResistanceHelper.getResistanceProbability(attacker);
    }

    /** 本档触发时的伤害倍率；未佩戴返回 1.0（不放大）。 */
    public static double damageMultiplier(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return 1.0D;
        }
        return Math.max(0.0D, profile.damageMultiplier().getAsDouble());
    }

    /**
     * 整次伤害放大：按 {@link #triggerChance} 掷骰，命中则返回 {@code amount × 倍率}，否则原样返回。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingHurtEvent}（{@code EventPriority.LOWEST}）
     * —— 服务端、攻击者是主动攻击的真实实体、佩戴本系列且手持霰弹枪。
     * 调用点应把返回值写回 {@code event.setAmount(...)}（旧实现就是直接 setAmount）。</p>
     *
     * <p>注意：本方法<b>含一次随机掷骰</b>，一次命中只应调用一次。</p>
     */
    public static float amplifyDamage(@Nullable LivingEntity attacker, float amount) {
        if (attacker == null || amount <= 0.0F) {
            return amount;
        }
        if (attacker.level().isClientSide() || !GunTypeChecker.isHoldingShotgun(attacker)) {
            return amount;
        }
        double chance = triggerChance(attacker);
        if (chance <= 0.0D || attacker.getRandom().nextDouble() >= chance) {
            return amount;
        }
        double multiplier = damageMultiplier(attacker);
        if (multiplier <= 0.0D) {
            return amount;
        }
        return (float) (amount * multiplier);
    }

    /**
     * T3 命中后的崩解 —— 旧 {@code LaZhiYan.onGunHurtPost}（第 96–107 行）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} /
     * {@code EntityKillByGunEvent}（LOWEST）—— 服务端、攻击者佩戴 {@code la_zhi_yan} 档、
     * 手持霰弹枪、目标是存活的 {@link LivingEntity} 且不是攻击者自己。</p>
     *
     * <p>旧实现用 {@code event.getLogicalSide().isClient()} 过滤，这里统一用
     * {@code level().isClientSide()}（服务端判定口径一致，且对 {@code EntityKillByGunEvent} 同样适用）。</p>
     */
    public static void onGunHurtPost(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        if (attacker == null || target == null || target == attacker) {
            return;
        }
        if (attacker.level().isClientSide() || target.level().isClientSide()) {
            return;
        }
        if (target.isDeadOrDying() || !GunTypeChecker.isHoldingShotgun(attacker)) {
            return;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null || !profile.collapsesOnHit()) {
            return;
        }
        XlvbImaginaryHandler.applyCollapse(target, attacker);
    }

    // ================================================================== tooltip

    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile != null) {
            ChatFormatting style = profile.tooltipStyle();
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();

            builder.line(Component.translatable(
                    "item.xlvergilbaubles." + profile.variantId() + ".damage_multiplier",
                    String.format("%.1f", profile.damageMultiplier().getAsDouble())).withStyle(style));
            builder.line(Component.translatable(
                    "item.xlvergilbaubles." + profile.variantId() + ".resistance_trigger").withStyle(style));
            if (profile.convertsGunDamage()) {
                builder.line(Component.translatable(
                        "item.xlvergilbaubles." + profile.variantId() + ".gun_to_imaginary").withStyle(style));
            }
            if (profile.collapsesOnHit()) {
                builder.line(Component.translatable(
                        "item.xlvergilbaubles." + profile.variantId() + ".collapse").withStyle(style));
            }
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
