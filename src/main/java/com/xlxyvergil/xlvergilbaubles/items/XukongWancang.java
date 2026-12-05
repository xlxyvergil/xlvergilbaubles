package com.xlxyvergil.xlvergilbaubles.items;

import net.minecraft.world.entity.ai.attributes.Attribute;
import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AmmoRegenHelper;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import top.theillusivec4.curios.api.SlotContext;

/**
 * 神之键「虚空万藏」系列（{@link #SERIES} = {@code xukong_tdk}）的三档合一物品类。
 *
 * <p>旧工程三个独立类：{@code XukongWancang}（T1）、{@code QishiZhijian}（T2）、
 * {@code XukongWancangYZTH}（T3，物品仍属本系列，<b>变体 id 带 {@code _yzth} 后缀</b>）。三档共用：</p>
 * <ul>
 *     <li><b>热量</b>：{@code HEAT_MAX} / {@code HEAT_COOLING} 两条 {@code MULTIPLY_BASE}，
 *         手持重武器（火箭筒 / 机枪）时生效，三档分别 0.5/0.2、0.9/0.4、1.5/0.8。</li>
 *     <li><b>周期补弹</b>：每 20 tick 一次，三档 0.05 / 0.1 / 0.2。</li>
 *     <li><b>命中追加虚数伤害</b>：T1/T2 是固定值（10 / 20），T3 改成
 *         「枪械基础伤害 × 抗性 ÷ 100 × 倍数」，并且把枪械伤害本身转成虚数。</li>
 * </ul>
 *
 * <p><b>全档兜底声明</b>：{@code HEAT_MAX} 与 {@code HEAT_COOLING} 在三档都声明，
 * 不持重武器时声明 {@code 0.0}（旧实现走 {@code removeModifier} 的 else 分支，在声明收集模式下是
 * 空操作，会让上一档的数值残留 —— 本批统一改成 0.0 声明）。</p>
 *
 * <p><b>事件折叠</b>：T3 旧实现的 {@code EntityHurtByGunEvent.Pre}（重武器伤害转虚数）折叠成
 * {@link #shouldConvert(EntityHurtByGunEvent.Pre)} 并登记为转伤门；{@code Post}
 * （追加虚数伤害）折叠成 {@link #onGunHurtPost(LivingEntity, LivingEntity)} 交给 S5 分派器。</p>
 */
public class XukongWancang extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "xukong_tdk";

    private static final String VARIANT_XUKONG_WANCANG = "xukong_wancang";
    private static final String VARIANT_QISHI_ZHIJIAN = "qishi_zhijian";
    /** T3 变体 id 带后缀，注意与宿主物品 id 不同。 */
    private static final String VARIANT_XUKONG_WANCANG_YZTH = "xukong_wancang_yzth";

    /** 补弹周期：旧三档都是 {@code tickCount % 20 == 0}。 */
    private static final int AMMO_REGEN_INTERVAL_TICKS = 20;

    static {
        // 旧 XukongWancangYZTH.onGunHurtPre：手持重武器时把这一发枪伤转成虚数伤害
        ImaginaryConversionHelper.registerConversionGate(XukongWancang::shouldConvert);
    }

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param heatMax            热量上限乘数（MULTIPLY_BASE，0.5 = +50%）
     * @param heatCooling        散热速度乘数（MULTIPLY_BASE，0.2 = +20%）
     * @param ammoRegenPercent   每次补弹的比例（比例值）
     * @param flatImaginaryDamage 命中追加的固定虚数伤害（T1/T2）；{@code null} = 走倍数公式
     * @param imaginaryScale     命中追加虚数伤害的倍数（T3）；{@code null} = 走固定值
     * @param convertsGunDamage  是否把枪械伤害转成虚数伤害（旧 T3 独有）
     * @param tooltipStyle       tooltip 文本颜色，沿用旧三档的金 / 白 / 红
     */
    private record Profile(String variantId,
                           DoubleSupplier heatMax,
                           DoubleSupplier heatCooling,
                           DoubleSupplier ammoRegenPercent,
                           @Nullable DoubleSupplier flatImaginaryDamage,
                           @Nullable DoubleSupplier imaginaryScale,
                           boolean convertsGunDamage,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile XUKONG_WANCANG_PROFILE = new Profile(VARIANT_XUKONG_WANCANG,
            () -> XlvbConfig.XUKONG_WANCANG_HEAT_MAX.get(),
            () -> XlvbConfig.XUKONG_WANCANG_HEAT_COOLING.get(),
            () -> XlvbConfig.XUKONG_WANCANG_AMMO_REGEN_PERCENT.get(),
            () -> XlvbConfig.XUKONG_WANCANG_IMAGINARY_DAMAGE.get(),
            null,
            false,
            ChatFormatting.GOLD);

    private static final Profile QISHI_ZHIJIAN_PROFILE = new Profile(VARIANT_QISHI_ZHIJIAN,
            () -> XlvbConfig.QISHI_ZHIJIAN_HEAT_MAX.get(),
            () -> XlvbConfig.QISHI_ZHIJIAN_HEAT_COOLING.get(),
            () -> XlvbConfig.QISHI_ZHIJIAN_AMMO_REGEN_PERCENT.get(),
            () -> XlvbConfig.QISHI_ZHIJIAN_IMAGINARY_DAMAGE.get(),
            null,
            false,
            ChatFormatting.WHITE);

    private static final Profile XUKONG_WANCANG_YZTH_PROFILE = new Profile(VARIANT_XUKONG_WANCANG_YZTH,
            () -> XlvbConfig.XUKONG_WANCANG_YZTH_HEAT_MAX.get(),
            () -> XlvbConfig.XUKONG_WANCANG_YZTH_HEAT_COOLING.get(),
            () -> XlvbConfig.XUKONG_WANCANG_YZTH_AMMO_REGEN_PERCENT.get(),
            null,
            () -> XlvbConfig.XUKONG_WANCANG_YZTH_IMAGINARY_DAMAGE_SCALE.get(),
            true,
            ChatFormatting.RED);

    private static final List<Profile> PROFILES =
            List.of(XUKONG_WANCANG_PROFILE, QISHI_ZHIJIAN_PROFILE, XUKONG_WANCANG_YZTH_PROFILE);

    public XukongWancang(Properties properties) {
        super(properties);
    }

    /** 取栈对应的档位档案；无效变体返回 {@code null}。 */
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
    private static Profile profileOfWearer(LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = CurioSearchHelper.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof XukongWancang);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return profileOf(worn);
    }

    /**
     * 佩戴者是否戴着 T3「虚空万藏·终」这一档。
     *
     * <p>用途：该档的虚数侵染时长是**变体专属配置**
     * （{@link XlvbConfig#XUKONG_WANCANG_YZTH_INFECTION_DURATION}，旧 {@code xukong_wancang_yzth.infectionDuration}），
     * 与全局 {@link XlvbConfig#INFECTION_DURATION} 分开；转虚数是在 {@code ImaginaryConversionHelper}
     * 里统一做的，那里拿不到「哪件饰品触发的转换」，只能反查佩戴者。</p>
     */
    public static boolean isYzthWorn(@Nullable LivingEntity entity) {
        Profile profile = profileOfWearer(entity);
        return profile != null && VARIANT_XUKONG_WANCANG_YZTH.equals(profile.variantId());
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 属性（声明通道）

    /**
     * 声明热量上限与散热速度。
     *
     * <p>两条都是 {@code MULTIPLY_BASE}（旧实现同运算），持重武器时用配置值，否则声明 {@code 0.0}。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile == null || entity == null) {
            return;
        }
        boolean active = matchesRestriction(entity);
        double heatMax = active ? profile.heatMax().getAsDouble() : 0.0D;
        double heatCooling = active ? profile.heatCooling().getAsDouble() : 0.0D;

        AttributeHelper.applyModifier(entity, AttributeHelper.HEAT_MAX, heatMax,
                uuidFor(profile.variantId(), AttributeHelper.HEAT_MAX),
                nameOf(profile, "heat_max"),
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        AttributeHelper.applyModifier(entity, AttributeHelper.HEAT_COOLING, heatCooling,
                uuidFor(profile.variantId(), AttributeHelper.HEAT_COOLING),
                nameOf(profile, "heat_cooling"),
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    /** 卸载：三个变体的两条热量 UUID 全摘。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, AttributeHelper.HEAT_MAX,
                    uuidFor(profile.variantId(), AttributeHelper.HEAT_MAX));
            AttributeHelper.removeModifier(entity, AttributeHelper.HEAT_COOLING,
                    uuidFor(profile.variantId(), AttributeHelper.HEAT_COOLING));
        }
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("rpg", "mg");
    }

    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 周期补弹

    /** 每 20 tick 给手持重武器补一次弹；口径与旧三档 {@code curioTick} 一致。 */
    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
        LivingEntity entity = slotContext == null ? null : slotContext.entity();
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        if (!GunTypeChecker.isHoldingHeavyWeapon(entity)) {
            return;
        }
        if (entity.tickCount % AMMO_REGEN_INTERVAL_TICKS != 0) {
            return;
        }
        Profile profile = profileOf(stack);
        if (profile == null) {
            return;
        }
        ItemStack held = entity.getMainHandItem();
        if (held.isEmpty()) {
            return;
        }
        double percent = Math.max(0.0D, Math.min(1.0D, profile.ammoRegenPercent().getAsDouble()));
        AmmoRegenHelper.regenAmmo(entity, held, percent);
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 转虚数判定 —— 旧 {@code XukongWancangYZTH.onGunHurtPre} 的条件。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre} —— 服务端、攻击者佩戴
     * {@code xukong_wancang_yzth} 档、手持重武器（{@link GunTypeChecker#isHoldingHeavyWeapon}）。</p>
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
        return GunTypeChecker.isHoldingHeavyWeapon(attacker);
    }

    /**
     * 重武器命中后的追加虚数伤害。对应旧三档各自的 {@code onGunHurtPost}
     * （{@code EventPriority.LOWEST}）。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} —— 服务端、攻击者佩戴本系列
     * 任一档、手持重武器、目标未濒死。</p>
     *
     * <p>伤害口径：T1/T2 是配置的固定值（10 / 20）；T3 是
     * {@code 枪械基础伤害 × (虚数抗性 ÷ 100) × imaginaryDamageScale}，四舍五入到 4 位。
     * 旧实现走 {@code TccAttributeEvents.applyMagicDamage}（魔法伤害，绕过虚数抗性）；
     * 本工程统一走 {@link XlvbImaginaryHandler#applyImaginaryDamage} —— 它是唯一带重入保护、
     * 且虚数伤害类型挂了 {@code bypasses_cooldown}（不会被上一发的无敌帧吃掉）的伤害入口，
     * 因此 T1/T2 的固定值也会经过目标的虚数抗性结算，这是<b>有意偏离</b>，报告里有记录。</p>
     *
     * <p>旧 T3 在此之后还会调 {@code applyInfection}（用子弹 NBT 判定），本批<b>不再重复写</b>：
     * 新管线里任何虚数伤害命中都会由 {@code XlvbImaginaryHandler} 自动施加侵染。</p>
     */
    public static void onGunHurtPost(LivingEntity attacker, LivingEntity target) {
        if (attacker == null || target == null) {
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
        if (!GunTypeChecker.isHoldingHeavyWeapon(attacker)) {
            return;
        }

        DoubleSupplier flat = profile.flatImaginaryDamage();
        double damage;
        if (flat != null) {
            damage = flat.getAsDouble();
        } else {
            double baseDamage = GunTypeChecker.getMainHandGunDamage(attacker,
                    GunTypeChecker.HEAVY_WEAPON_TYPES);
            double resistance = ImaginaryResistanceHelper.getResistanceValue(attacker);
            double scale = profile.imaginaryScale() == null ? 0.0D : profile.imaginaryScale().getAsDouble();
            damage = Math.round(baseDamage * (resistance / 100.0D) * scale * 10000.0D) / 10000.0D;
        }
        if (damage <= 0.0D) {
            return;
        }
        XlvbImaginaryHandler.applyImaginaryDamage(target,
                XlDamageSources.imaginaryDamage(attacker.level(), attacker), (float) damage);
    }

    // ================================================================== tooltip

    /** tooltip：空行 → 热量上限 + 散热 + 追加伤害 →（T3）转伤害 → 空行 → 绑定提示。 */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile != null) {
            ChatFormatting style = profile.tooltipStyle();
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifierPercent(profile.heatMax().getAsDouble(), "%.0f%%",
                    AttributeHelper.HEAT_MAX.value().getDescriptionId(), style);
            builder.modifierPercent(profile.heatCooling().getAsDouble(), "%.0f%%",
                    AttributeHelper.HEAT_COOLING.value().getDescriptionId(), style);

            DoubleSupplier flat = profile.flatImaginaryDamage();
            if (flat != null) {
                builder.line(Component.translatable(
                        "item.xlvergilbaubles." + profile.variantId() + ".imaginary_damage",
                        String.format("%.1f", flat.getAsDouble())).withStyle(style));
            } else {
                builder.line(Component.translatable(
                        "item.xlvergilbaubles." + profile.variantId() + ".resistance_scaled").withStyle(style));
            }
            if (profile.convertsGunDamage()) {
                builder.line(Component.translatable(
                        "item.xlvergilbaubles." + profile.variantId() + ".gun_to_imaginary").withStyle(style));
            }
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
