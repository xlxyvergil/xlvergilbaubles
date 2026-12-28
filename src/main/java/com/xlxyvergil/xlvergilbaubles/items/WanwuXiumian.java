package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.OptionalDouble;
import java.util.function.DoubleSupplier;
import java.util.function.ToDoubleFunction;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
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
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;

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
 *         T1 是配置固定比例；T2 是「基础比例 + 同武器实际安装的同组逐火之蛾「苏」改装件自身声明的虚数抗性 × 系数」；
 *         T3 纯由该实际安装的同组苏自身抗性驱动。正常安装必先有同组苏；仅对异常脏数据（无配对）做防御性结算，
 *         不在玩家 tooltip 展示该异常分支。</li>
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
     * @param ammoRegenPercent   T1 使用的固定补弹比例（比例值）；T2/T3 的补弹见 {@link #ammoRegenPercentFor}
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

    /** 取持有者的档位档案；未装配本物品返回 {@code null}。 */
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

    /**
     * 补弹比例（比例值，clamp 到 0~1）：T1 为配置固定值。T2/T3 的虚数抗性部分在每次补弹时通过
     * {@link XlvbFlameMothResonance#installedHostResistance} 从主手武器上<b>实际安装的同组逐火之蛾「苏」</b>
     * 改装件自身声明的虚数抗性现读（不读取使用者总属性、不缓存、不读 NBT 快照）；未实际安装同组苏时抗性部分按 0，
     * 即 T2 只保留基础比例；T3 返回 empty，调用方不调用 {@link AmmoRegenHelper#regenAmmo}，不恢复任何弹药
     * （否则其「至少 1 发」会把未搭配状态变成仍回 1 发）。
     */
    private static OptionalDouble ammoRegenPercentFor(Profile profile, LivingEntity wearer) {
        double percent;
        if (profile == TINGZHI_ZHIJIAN || profile == YINGUO_ZHUANLUN) {
            OptionalDouble hostResistance = XlvbFlameMothResonance.installedHostResistance(
                    wearer, WanwuXiumian.class, Su.class);
            if (profile == YINGUO_ZHUANLUN && !hostResistance.isPresent()) {
                return OptionalDouble.empty();
            }
            double resistance = hostResistance.orElse(0.0D);
            if (profile == TINGZHI_ZHIJIAN) {
                percent = XlvbConfig.TINGZHI_ZHIJIAN_AMMO_BASE_PERCENT.get()
                        + resistance * XlvbConfig.TINGZHI_ZHIJIAN_AMMO_RESISTANCE_SCALE.get();
            } else {
                percent = resistance * XlvbConfig.YINGUO_ZHUANLUN_AMMO_RESISTANCE_SCALE.get();
            }
        } else {
            percent = profile.ammoRegenPercent().applyAsDouble(null);
        }
        return OptionalDouble.of(Math.max(0.0D, Math.min(1.0D, percent)));
    }

    /**
     * 由「实际安装的同组苏改装件自身声明的虚数抗性」换算搭配时的补弹比例（比例值，clamp 到 0~1）。
     * 仅由 tooltip 在解析到真实配对件时调用，传入的 resistance 必须来自 {@link #actualPairedSuResistance}；
     * 独立物品栏/无实际配对件时不调用本方法，绝不拿配置默认值猜数。
     */
    private static double pairedAmmoRegenFromResistance(Profile profile, double resistance) {
        double percent;
        if (profile == TINGZHI_ZHIJIAN) {
            percent = XlvbConfig.TINGZHI_ZHIJIAN_AMMO_BASE_PERCENT.get()
                    + resistance * XlvbConfig.TINGZHI_ZHIJIAN_AMMO_RESISTANCE_SCALE.get();
        } else if (profile == YINGUO_ZHUANLUN) {
            percent = resistance * XlvbConfig.YINGUO_ZHUANLUN_AMMO_RESISTANCE_SCALE.get();
        } else {
            percent = XlvbConfig.WANWU_XIUMIAN_AMMO_REGEN_PERCENT.get();
        }
        return Math.max(0.0D, Math.min(1.0D, percent));
    }

    /**
     * 由实际安装的同组苏自身抗性换算 T3 附加虚数伤害占本次枪械基础伤害的百分比点数（R × 本件配置倍率）。
     * 实际结算为 本次枪械基础伤害 × (R × 倍率) ÷ 100；resistance 必须来自真实配对件，否则调用方只显示通用文案。
     */
    private static double pairedImaginaryPercentFromResistance(Profile profile, double resistance) {
        double scale = profile.imaginaryScale() == null ? 0.0D
                : Math.max(0.0D, profile.imaginaryScale().getAsDouble());
        return Math.max(0.0D, resistance) * scale;
    }

    /**
     * tooltip 权威来源解析：仅当客户端当前持有者主手武器确实安装了本神之键同物品同变体、并实际安装了同组
     * 逐火之蛾「苏」改装件时，才返回从该实际安装件自身声明现读的虚数抗性（支持未来单件成长）；
     * 独立物品栏/未持有对应武器/无实际配对件时返回 empty，绝不回退到配置默认值推算具体数值。
     */
    private static OptionalDouble actualPairedSuResistance(ItemStack tooltipStack) {
        return XlvbFlameMothResonance.tooltipInstalledHostResistance(tooltipStack, Su.class);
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

    // ================================================================== 周期补弹

    /**
     * 每 20 tick 给手持步枪补一次弹 —— 与旧三档的 {@code tickWeaponMod} 逐条一致
     * （服务端 → 未死亡 → 有效安装件 → 到达刻度）。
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
        OptionalDouble percent = ammoRegenPercentFor(profile, entity);
        if (!percent.isPresent()) {
            return;
        }
        AmmoRegenHelper.regenAmmo(entity, held, percent.getAsDouble());
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 转虚数判定 —— 旧 {@code YinguoZhuanlun.onGunHurtPre} 的条件。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre} —— 服务端、攻击者装配
     * {@code yinguo_zhuanlun} 档。</p>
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
     * 步枪命中后的追加虚数伤害与崩解。对应旧 {@code YinguoZhuanlun.onGunHurtPost}
     * （{@code EventPriority.LOWEST}）。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} —— 服务端、攻击者装配
     * {@code yinguo_zhuanlun} 档、目标未濒死。</p>
     *
     * <p>T3 因果转轮的附加虚数伤害沿用既有比例：{@code 本次枪械基础伤害 × (R ÷ 100) × imaginaryDamageScale}，
     * 四舍五入到 4 位。枪械基础伤害保留原主手面板口径（{@code GunTypeChecker.getMainHandGunDamage}）；
     * {@code R} 不再读取使用者自身抗性，而是通过 TCCLib 属性收集接口从主手武器上实际安装的同组逐火之蛾
     * 「苏」ItemStack 现场读取其自身声明的虚数抗性（不直接读配置、不缓存），且只有确实安装了苏才生效
     * （未安装时附加伤害为 0）。命中后的虚数崩解仍是 T3 原有独立效果，不受此门槛影响。</p>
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
        double baseDamage = GunTypeChecker.getMainHandGunDamage(attacker, GunTypeChecker.ALL_GUN_TYPES);
        double imaginaryDamage = 0.0D;
        OptionalDouble fixedPercent = XlvbFlameMothResonance.installedHostDamagePercent(
                attacker, WanwuXiumian.class, Su.class, profile.imaginaryScale().getAsDouble());
        if (fixedPercent.isPresent()) {
            imaginaryDamage = Math.round(baseDamage * fixedPercent.getAsDouble() / 100.0D * 10000.0D) / 10000.0D;
        }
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
     * T1（青）：溢疗 + 配置固定补弹比例（实际生效值，含最低 1 发说明）。
     * T2（白）：溢疗 + 条件补弹数值（搭配同组逐火之蛾「苏」时为按当前配置苏抗性换算的结果）+ 抗性提示。
     * T3（红）：溢疗 + 命中附加虚数伤害的条件数值（搭配同组苏时为本次枪械基础伤害的 X%，按同步配置预览）+
     * 灰色需安装苏限制行 + 条件补弹数值（搭配同组苏时的结果）+ 转虚数 + 抗性提示 + 必定崩解。
     * T2/T3 的补弹与 T3 附加伤害都只读实际安装的同组苏自身声明的抗性，不读玩家总属性。正常安装必先有同组苏，
     * 无配对的防御性回退只用于异常脏数据，不在玩家 tooltip 展示；独立物品栏 tooltip 用正面条件文案说明数值前提。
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
                // T2 停滞之键（白）：溢疗 + 搭配同组苏时的补弹数值（条件文案）+ 抗性提示；无配对回退仅在结算防御，不展示。
                builder.blank();
                builder.modifier(overheal, "%.0f%%",
                        AttributeHelper.OVERHEAL.value().getDescriptionId(), ChatFormatting.WHITE);
                OptionalDouble pairedResistance = actualPairedSuResistance(stack);
                if (pairedResistance.isPresent()) {
                    String pairedAmmo = String.format("%.1f",
                            pairedAmmoRegenFromResistance(profile, pairedResistance.getAsDouble()) * 100.0D);
                    builder.line(Component.translatable("item.xlvergilbaubles.tingzhi_zhijian.special_ammo",
                            pairedAmmo).withStyle(ChatFormatting.WHITE));
                } else {
                    builder.line(Component.translatable("item.xlvergilbaubles.tingzhi_zhijian.special_ammo.generic")
                            .withStyle(ChatFormatting.WHITE));
                }
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.blank();
            } else if (profile == YINGUO_ZHUANLUN) {
                // T3 因果转轮（红）：静态溢疗 + 命中附加虚数伤害条件数值（实际搭配同组苏时）+ 条件补弹数值。
                builder.blank();
                builder.modifier(overheal, "%.0f%%",
                        AttributeHelper.OVERHEAL.value().getDescriptionId(), ChatFormatting.RED);
                OptionalDouble pairedResistance = actualPairedSuResistance(stack);
                if (pairedResistance.isPresent()) {
                    String pairedDamage = String.format("%.1f",
                            pairedImaginaryPercentFromResistance(profile, pairedResistance.getAsDouble()));
                    builder.line(Component.translatable("item.xlvergilbaubles.yinguo_zhuanlun.special.damage", pairedDamage)
                            .withStyle(ChatFormatting.RED));
                } else {
                    builder.line(Component.translatable("item.xlvergilbaubles.yinguo_zhuanlun.special.damage.generic")
                            .withStyle(ChatFormatting.RED));
                }
                builder.line(Component.translatable("tooltip.xlvergilbaubles.flame_moth_required",
                        Component.translatable("item.xlvergilbaubles.su")).withStyle(ChatFormatting.GRAY));
                if (pairedResistance.isPresent()) {
                    String pairedAmmo = String.format("%.1f",
                            pairedAmmoRegenFromResistance(profile, pairedResistance.getAsDouble()) * 100.0D);
                    builder.line(Component.translatable("item.xlvergilbaubles.yinguo_zhuanlun.special.ammo", pairedAmmo)
                            .withStyle(ChatFormatting.RED));
                } else {
                    builder.line(Component.translatable("item.xlvergilbaubles.yinguo_zhuanlun.special.ammo.generic")
                            .withStyle(ChatFormatting.RED));
                }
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
