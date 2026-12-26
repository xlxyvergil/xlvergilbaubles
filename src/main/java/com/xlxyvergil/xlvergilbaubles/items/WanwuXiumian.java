package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.ToDoubleFunction;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AmmoRegenHelper;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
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


/**
 * 神之键「万物休眠」系列（{@link #SERIES} = {@code wanwu_tdk}）的三档合一物品类。
 *
 * <p>旧工程三个独立类：{@code WanwuXiumian}（T1）、{@code TingzhiZhijian}（T2）、
 * {@code YinguoZhuanlun}（T3）。三档共用两条逻辑：</p>
 * <ul>
 *     <li><b>溢疗</b>（{@code OVERHEAL}，MULTIPLY_BASE 之外的 ADDITION 口径）—— 手持步枪时生效，
 *         三档分别 0.3 / 0.5 / 1.0。</li>
 *     <li><b>周期补弹</b> —— 每 20 tick 调用 tcclib 的
 *         {@link AmmoRegenHelper#regenAmmo(LivingEntity, ItemStack, double)}（<b>三参，无 {@code IGun}</b>）。
 *         T1 是固定比例，T2 是「基础比例 + 抗性 × 系数」，T3 纯抗性驱动。</li>
 * </ul>
 *
 * <p><b>全档兜底声明</b>：{@code OVERHEAL} 在三档都声明，不持步枪（或未满足档位条件）时声明
 * {@code 0.0}；绝不使用 {@code removeModifier} 表达「这一档没有」。补弹比例每次进入
 * {@code tickWeaponMod} 时重新计算，本身就无残留问题。</p>
 *
 * <p><b>事件折叠</b>：T3 旧实现的 {@code EntityHurtByGunEvent.Pre}（步枪伤害转虚数）折叠成
 * {@link #shouldConvert(EntityHurtByGunEvent.Pre)} 并登记为转伤门；{@code Post}
 * （按抗性追加虚数伤害 + 崩解）折叠成 {@link #onGunHurtPost(LivingEntity, LivingEntity)}，由 S5 分派器调用。</p>
 */
public class WanwuXiumian extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "wanwu_tdk";

    private static final String VARIANT_WANWU_XIUMIAN = "wanwu_xiumian";
    private static final String VARIANT_TINGZHI_ZHIJIAN = "tingzhi_zhijian";
    private static final String VARIANT_YINGUO_ZHUANLUN = "yinguo_zhuanlun";

    /** 补弹周期：旧三档都是 {@code tickCount % 20 == 0}。 */
    private static final int AMMO_REGEN_INTERVAL_TICKS = 20;

    static {
        // 旧 YinguoZhuanlun.onGunHurtPre：手持步枪时把这一发枪伤转成虚数伤害
        ImaginaryConversionHelper.registerConversionGate(WanwuXiumian::shouldConvert);
    }

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param overheal           溢疗上限（比例值）
     * @param ammoRegenPercent   每次补弹的比例（比例值）；参数是<b>佩戴者</b>，T2/T3 需要读虚数抗性
     * @param convertsGunDamage  是否把步枪伤害转成虚数伤害（旧 T3 独有）
     * @param imaginaryScale     命中附加虚数伤害的倍数（伤害 = 枪械基础伤害 × 抗性 ÷ 100 × 该倍数）
     * @param tooltipStyle       tooltip 文本颜色，沿用旧三档的金 / 白 / 红
     */
    private record Profile(String variantId,
                           DoubleSupplier overheal,
                           ToDoubleFunction<LivingEntity> ammoRegenPercent,
                           boolean convertsGunDamage,
                           DoubleSupplier imaginaryScale,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile WANWU_XIUMIAN = new Profile(VARIANT_WANWU_XIUMIAN,
            () -> XlvbConfig.WANWU_XIUMIAN_OVERHEAL.get(),
            wearer -> XlvbConfig.WANWU_XIUMIAN_AMMO_REGEN_PERCENT.get(),
            false,
            () -> 0.0D,
            ChatFormatting.GOLD);

    private static final Profile TINGZHI_ZHIJIAN = new Profile(VARIANT_TINGZHI_ZHIJIAN,
            () -> XlvbConfig.TINGZHI_ZHIJIAN_OVERHEAL.get(),
            wearer -> XlvbConfig.TINGZHI_ZHIJIAN_AMMO_BASE_PERCENT.get(),
            false,
            () -> 0.0D,
            ChatFormatting.WHITE);

    private static final Profile YINGUO_ZHUANLUN = new Profile(VARIANT_YINGUO_ZHUANLUN,
            () -> XlvbConfig.YINGUO_ZHUANLUN_OVERHEAL.get(),
            wearer -> 0.0D,
            true,
            () -> XlvbConfig.YINGUO_ZHUANLUN_IMAGINARY_DAMAGE_SCALE.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES =
            List.of(WANWU_XIUMIAN, TINGZHI_ZHIJIAN, YINGUO_ZHUANLUN);

    public WanwuXiumian(Properties properties) {
        super(properties, "tingzhi_zhijian", "wanwu_xiumian", "yinguo_zhuanlun");
    }

    /** 取栈对应的档位档案；无效变体返回 {@code null}。 */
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
    private static Profile profileOfWearer(LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof WanwuXiumian);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    /** 补弹比例（比例值，clamp 到 0~1）：T2/T3 每次都用<b>当时</b>的抗性重算。 */
    private static double ammoRegenPercentFor(Profile profile, ItemStack boundMod) {
        double resistance = XlvbBoundAttributeSnapshots.inputResistance(boundMod);
        double percent;
        if (profile == TINGZHI_ZHIJIAN) {
            percent = XlvbConfig.TINGZHI_ZHIJIAN_AMMO_BASE_PERCENT.get()
                    + resistance * XlvbConfig.TINGZHI_ZHIJIAN_AMMO_RESISTANCE_SCALE.get();
        } else if (profile == YINGUO_ZHUANLUN) {
            percent = resistance * XlvbConfig.YINGUO_ZHUANLUN_AMMO_RESISTANCE_SCALE.get();
        } else {
            percent = profile.ammoRegenPercent().applyAsDouble(null);
        }
        return Math.max(0.0D, Math.min(1.0D, percent));
    }

    // ================================================================== 属性（声明通道）

    /**
     * 声明溢疗。持步枪时用配置值，否则声明 {@code 0.0}（全档兜底）。
     *
     * <p>旧实现写的是 {@code AttributeHelper.OVERHEAL} + {@code ADDITION}，这里逐字保留：
     * 该属性在 tcclib 里就是「加法口径的溢疗比例」，换成 MULTIPLY_BASE 会改变叠加语义。</p>
     */
        @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        sink.add(AttributeHelper.OVERHEAL, AttributeModifier.Operation.ADD_VALUE,
                profile.overheal().getAsDouble(), "overheal");
    }

    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 过量治疗为常驻配置属性，已交给原生通道。
    }

    /** 卸载：三个变体的溢疗 UUID 全摘。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, AttributeHelper.OVERHEAL,
                    uuidFor(profile.variantId(), AttributeHelper.OVERHEAL));
        }
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("rifle");
    }

    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 周期补弹

    /**
     * 每 20 tick 给手持步枪补一次弹 —— 与旧三档的 {@code tickWeaponMod} 逐条一致
     * （服务端 → 未死亡 → 持步枪 → 到达刻度）。
     *
     * <p>实际回补交给 tcclib {@link AmmoRegenHelper#regenAmmo}：
     * 它内部用 {@code MagazineState.canRegen()} 判「有枪 / 有弹匣 / 非背包直读 / 未满」，
     * 并按最终容量取整、至少 1 发。</p>
     */
    @Override
    public void tickWeaponMod(LivingEntity entity, ItemStack stack) {
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        if (!GunTypeChecker.isHoldingRifle(entity)) {
            return;
        }
        if (entity.tickCount % AMMO_REGEN_INTERVAL_TICKS != 0) {
            return;
        }
        Profile profile = xlProfileOf(stack);
        if (profile == null) {
            return;
        }
        ItemStack held = entity.getMainHandItem();
        if (held.isEmpty()) {
            return;
        }
        AmmoRegenHelper.regenAmmo(entity, held, ammoRegenPercentFor(profile, stack));
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 转虚数判定 —— 旧 {@code YinguoZhuanlun.onGunHurtPre} 的条件。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre} —— 服务端、攻击者佩戴
     * {@code yinguo_zhuanlun} 档、手持步枪（{@link GunTypeChecker#isHoldingRifle}）。</p>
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
        return GunTypeChecker.isHoldingRifle(attacker);
    }

    /**
     * 步枪命中后的追加虚数伤害与崩解。对应旧 {@code YinguoZhuanlun.onGunHurtPost}
     * （{@code EventPriority.LOWEST}）。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} —— 服务端、攻击者佩戴
     * {@code yinguo_zhuanlun} 档、手持步枪、目标未濒死。</p>
     *
     * <p>伤害公式与旧实现一致：{@code 枪械基础伤害 × (虚数抗性 ÷ 100) × imaginaryDamageScale}，
     * 四舍五入到 4 位（旧实现只 round 到 4 位的是伤害值本身，这里在 float 转换前取 4 位）。
     * 追加伤害走 {@link XlvbImaginaryHandler#applyImaginaryDamage}（带重入保护、虚数伤害
     * 无视无敌帧），抗性结算由 {@code XlvbImaginaryHandler} 的 LivingHurt(LOW) 统一处理。</p>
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
        if (profile == null || !profile.convertsGunDamage()) {
            return;
        }
        if (!GunTypeChecker.isHoldingRifle(attacker)) {
            return;
        }
        double baseDamage = GunTypeChecker.getMainHandGunDamage(attacker, GunTypeChecker.RIFLE_GUN_TYPES);
        double resistance = XlvbBoundAttributeSnapshots.equippedResistance(attacker, WanwuXiumian.class);
        double imaginaryDamage = Math.round(baseDamage * (resistance / 100.0D)
                * profile.imaginaryScale().getAsDouble() * 10000.0D) / 10000.0D;
        if (imaginaryDamage > 0.0D) {
            XlvbImaginaryHandler.applyImaginaryDamage(target,
                    XlDamageSources.imaginaryDamage(attacker.level(), attacker), (float) imaginaryDamage);
        }
        if (!target.isDeadOrDying()) {
            XlvbImaginaryHandler.applyCollapse(target, attacker);
        }
    }

    // ================================================================== tooltip

    /**
     * 效果文案逐行对齐 TCC 1.5.7 的 {@code WanwuXiumian} / {@code TingzhiZhijian} /
     * {@code YinguoZhuanlun}：T1（青）溢疗 + 固定补弹比例；T2（白）溢疗 + 「基础 + 抗性」补弹比例 +
     * 抗性提示；T3（红）溢疗 + 按主手步枪面板与抗性折算的附加虚数伤害 + 抗性补弹 + 转虚数 +
     * 抗性提示 + 必定崩解。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            double overheal = profile.overheal().getAsDouble() * 100.0D;
            if (profile == WANWU_XIUMIAN) {
                // T1 万物休眠（青）：溢疗 + 每秒恢复固定比例弹药。
                builder.blank();
                builder.modifier(overheal, "%.0f%%",
                        AttributeHelper.OVERHEAL.value().getDescriptionId(), ChatFormatting.AQUA);
                String ammoRegen = String.format("%.0f",
                        XlvbConfig.WANWU_XIUMIAN_AMMO_REGEN_PERCENT.get() * 100.0D);
                builder.line(Component.translatable("item.xlvergilbaubles.wanwu_xiumian.special_ammo", ammoRegen)
                        .withStyle(ChatFormatting.AQUA));
                builder.blank();
            } else if (profile == TINGZHI_ZHIJIAN) {
                // T2 停滞之键（白）：溢疗 + 补弹比例（基础 + 虚数抗性 × 系数）+ 抗性提示。
                builder.blank();
                builder.modifier(overheal, "%.0f%%",
                        AttributeHelper.OVERHEAL.value().getDescriptionId(), ChatFormatting.WHITE);
                double resistance = 0.0D;
                if (level != null && level.isClientSide()) {
                    LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                    if (wearer != null) {
            resistance = XlvbBoundAttributeSnapshots.inputResistance(stack);
                    }
                }
                double totalPercent = (XlvbConfig.TINGZHI_ZHIJIAN_AMMO_BASE_PERCENT.get()
                        + resistance * XlvbConfig.TINGZHI_ZHIJIAN_AMMO_RESISTANCE_SCALE.get()) * 100.0D;
                builder.line(Component.translatable("item.xlvergilbaubles.tingzhi_zhijian.special_ammo",
                        String.format("%.1f", totalPercent)).withStyle(ChatFormatting.WHITE));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.blank();
            } else if (profile == YINGUO_ZHUANLUN) {
                // T3 因果转轮（红）：静态溢疗 + 按主手步枪与佩戴者抗性动态折算的附加伤害/补弹比例。
                builder.blank();
                builder.modifier(overheal, "%.0f%%",
                        AttributeHelper.OVERHEAL.value().getDescriptionId(), ChatFormatting.RED);
                double resistance = 0.0D;
                double gunDamage = 0.0D;
                if (level != null && level.isClientSide()) {
                    LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                    if (wearer != null) {
            resistance = XlvbBoundAttributeSnapshots.inputResistance(stack);
                        gunDamage = GunTypeChecker.getMainHandGunDamage(wearer, GunTypeChecker.RIFLE_GUN_TYPES);
                    }
                }
                double ammoPercent = resistance * XlvbConfig.YINGUO_ZHUANLUN_AMMO_RESISTANCE_SCALE.get() * 100.0D;
                double imaginaryDamage = gunDamage * (resistance / 100.0D)
                        * XlvbConfig.YINGUO_ZHUANLUN_IMAGINARY_DAMAGE_SCALE.get();
                builder.line(Component.translatable("item.xlvergilbaubles.yinguo_zhuanlun.special.damage",
                        String.format("%.2f", imaginaryDamage)).withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("item.xlvergilbaubles.yinguo_zhuanlun.special.ammo",
                        String.format("%.0f", ammoPercent)).withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.blank();
                builder.line(Component.translatable("tooltip.xlvergilbaubles.always_imaginary_collapse")
                        .withStyle(ChatFormatting.RED));
            }
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
