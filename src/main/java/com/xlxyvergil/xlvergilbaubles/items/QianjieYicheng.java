package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「潜界遗城」系列（{@link #SERIES} = {@code qianjie_tdk}）的三档合一物品类。
 *
 * <p>旧工程三个独立类：{@code QianjieYicheng}（T1）、{@code YongjieZhijian}（T2）、
 * {@code ShijieFanyan}（T3）。共同点是<b>手持冲锋枪时才生效的幸运加成</b>，档位差异是
 * 「幸运是否派生暴击」与「是否把枪械伤害转成虚数」：</p>
 * <ul>
 *     <li>T1：只有幸运（{@code LUCK} ADDITION，配置值 20）。</li>
 *     <li>T2：固定幸运（原生通道）+ 派生暴击率 / 暴击伤害（每点幸运 × 0.01 / × 0.02）；暴击由
 *         {@link #declareVariantModifiers} 在主手切换后的刷新时刻读取使用者<b>当前幸运属性</b>换算并声明。</li>
 *     <li>T3：同 T2（幸运配置值 40），额外在命中时按幸运折算崩解概率。</li>
 * </ul>
 *
 * <p><b>静态 / 动态分工</b>：三档的固定幸运值走原生物品属性通道；T2/T3 的暴击率与暴击伤害依赖实体幸运属性，
 * 由 {@link #declareVariantModifiers} 声明固定 UUID 的 transient 修饰符，{@link #removeVariantModifiers}
 * 按三档全部 UUID 统一摘除。T3 的崩解概率属于命中触发效果，在事件当下读取攻击者此刻的幸运属性现算，
 * 不读任何 NBT 快照或缓存。</p>
 *
 * <p><b>事件折叠</b>：T3 旧实现的 {@code EntityHurtByGunEvent.Pre}（转虚数）与
 * {@code Post}（崩解判定）都折叠成静态入口：转虚数通过
 * {@link ImaginaryConversionHelper#registerConversionGate} 在静态块里登记判定（这是本工程既定的
 * 转伤接缝，不是事件订阅），崩解判定暴露为 {@link #onGunHurtPost(LivingEntity, LivingEntity)}
 * 交给 S5 分派器。</p>
 */
public class QianjieYicheng extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "qianjie_tdk";

    private static final String VARIANT_QIANJIE_YICHENG = "qianjie_yicheng";
    private static final String VARIANT_YONGJIE_ZHIJIAN = "yongjie_zhijian";
    private static final String VARIANT_SHIJIE_FANYAN = "shijie_fanyan";

    static {
        // 旧 ShijieFanyan.onGunHurtPre：手持任意枪械时把这一发枪伤转成虚数伤害
        ImaginaryConversionHelper.registerConversionGate(QianjieYicheng::shouldConvert);
    }

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param luck              手持冲锋枪时的幸运值（绝对值）
     * @param critChancePerLuck 每点幸运的暴击率（比例值）；{@code null} = 本档不派生暴击
     * @param critDamagePerLuck 每点幸运的暴击伤害（比例值）；{@code null} = 本档不派生暴击
     * @param convertsGunDamage 是否把枪械伤害转成虚数伤害（旧 T3 独有）
     * @param tooltipStyle      tooltip 文本颜色，沿用旧三档的金 / 白 / 红
     */
    private record Profile(String variantId,
                           IntSupplier luck,
                           @Nullable DoubleSupplier critChancePerLuck,
                           @Nullable DoubleSupplier critDamagePerLuck,
                           boolean convertsGunDamage,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile QIANJIE_YICHENG = new Profile(VARIANT_QIANJIE_YICHENG,
            () -> XlvbConfig.QIANJIE_YICHENG_LUCK.get(),
            null,
            null,
            false,
            ChatFormatting.GOLD);

    private static final Profile YONGJIE_ZHIJIAN = new Profile(VARIANT_YONGJIE_ZHIJIAN,
            () -> XlvbConfig.YONGJIE_ZHIJIAN_LUCK.get(),
            () -> XlvbConfig.YONGJIE_ZHIJIAN_CRIT_CHANCE_PER_LUCK.get(),
            () -> XlvbConfig.YONGJIE_ZHIJIAN_CRIT_DAMAGE_PER_LUCK.get(),
            false,
            ChatFormatting.WHITE);

    private static final Profile SHIJIE_FANYAN = new Profile(VARIANT_SHIJIE_FANYAN,
            () -> XlvbConfig.SHIJIE_FANYAN_LUCK.get(),
            () -> XlvbConfig.SHIJIE_FANYAN_CRIT_CHANCE_PER_LUCK.get(),
            () -> XlvbConfig.SHIJIE_FANYAN_CRIT_DAMAGE_PER_LUCK.get(),
            true,
            ChatFormatting.RED);

    private static final List<Profile> PROFILES =
            List.of(QIANJIE_YICHENG, YONGJIE_ZHIJIAN, SHIJIE_FANYAN);

    public QianjieYicheng() {
        super("qianjie_yicheng", "shijie_fanyan", "yongjie_zhijian");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "qianjie_yicheng", "shijie_fanyan", "yongjie_zhijian");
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
                stack -> QianjieYicheng.is(stack));
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 属性（声明通道）

    /**
     * 原生通道只输出本档固定配置的幸运值（本体武器限制由库对物品属性统一门控）；
     * T2/T3 的暴击依赖当前实体幸运属性，改由 {@link #declareVariantModifiers} 声明 transient。
     */
    @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        sink.add(AttributeHelper.LUCK, AttributeModifier.Operation.ADD_VALUE,
                profile.luck().getAsInt(), "luck");
    }

    /**
     * T2/T3 的派生暴击：只在主手切换后的刷新时刻，读取使用者当时的幸运属性（非负，与旧换算口径一致），
     * 按「幸运 × 每点系数」换算暴击率与暴击伤害并声明为固定 UUID 的 transient 修饰符。
     * 旧实现先施加幸运再读；现在固定幸运由原生通道随主手装备生效，本方法在切手后的 ServerTick END 刷新时
     * 读取实体此刻真实的 LUCK 属性（已含本件原生幸运），主手不变期间不重算。
     * T1 不派生暴击，不声明任何 transient 属性；切手/卸载由 {@link #removeVariantModifiers} 全档摘除。
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile == null || (profile.critChancePerLuck() == null && profile.critDamagePerLuck() == null)) {
            return;
        }
        double effectiveLuck = Math.max(0.0D, entity.getAttributeValue(AttributeHelper.LUCK));
        DoubleSupplier chancePerLuck = profile.critChancePerLuck();
        DoubleSupplier damagePerLuck = profile.critDamagePerLuck();
        if (chancePerLuck != null) {
            AttributeHelper.applyModifier(entity, AttributeHelper.CRIT_CHANCE, chancePerLuck.getAsDouble() * effectiveLuck,
                    uuidFor(profile.variantId(), AttributeHelper.CRIT_CHANCE), nameOf(profile, "crit_chance"),
                    AttributeModifier.Operation.ADD_VALUE);
        }
        if (damagePerLuck != null) {
            AttributeHelper.applyModifier(entity, AttributeHelper.CRIT_DAMAGE, damagePerLuck.getAsDouble() * effectiveLuck,
                    uuidFor(profile.variantId(), AttributeHelper.CRIT_DAMAGE), nameOf(profile, "crit_damage"),
                    AttributeModifier.Operation.ADD_VALUE);
        }
    }

    /** 卸载：三个变体的暴击率/暴击伤害临时属性 UUID 全摘；固定幸运走原生通道，随主手装备自动移除。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, AttributeHelper.CRIT_CHANCE,
                    uuidFor(profile.variantId(), AttributeHelper.CRIT_CHANCE));
            AttributeHelper.removeModifier(entity, AttributeHelper.CRIT_DAMAGE,
                    uuidFor(profile.variantId(), AttributeHelper.CRIT_DAMAGE));
        }
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("smg");
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 转虚数判定 —— 旧 {@code ShijieFanyan.onGunHurtPre} 的条件。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre} —— 服务端、攻击者装配
     * {@code shijie_fanyan} 档。</p>
     *
     * <p>本方法在静态块里登记给 {@link ImaginaryConversionHelper}，由
     * {@code XlvbImaginaryHandler} 的 Pre（HIGH）统一调用；S5 也可以直接拿它做诊断判定。</p>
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
     * 枪击命中后的崩解判定。对应旧 {@code ShijieFanyan.onGunHurtPost}
     * （{@code EventPriority.LOWEST}）。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} —— 服务端、攻击者装配
     * {@code shijie_fanyan} 档、目标未濒死。调用点应在
     * {@code XlvbImaginaryHandler.onGunHurtPost}（NORMAL）之后，保证「这一发已被转成虚数」已经生效。</p>
     *
     * <p>崩解概率 = {@code collapseBaseChance + (幸运 ÷ 10) × collapsePerLuck}，四舍五入到 4 位；
     * 幸运在命中事件当下直接读取攻击者<b>此刻</b>的 LUCK 属性（含本件原生提供的固定幸运值），负值按 0，
     * 不读任何 NBT 快照或缓存。</p>
     *
     * <p>旧实现此处的侵染调用（{@code ImaginaryConversionHelper.applyInfection(event, attacker)}）
     * <b>不再重复写</b>：新管线里任何虚数伤害命中都会由 {@code XlvbImaginaryHandler} 的
     * LivingHurt(LOWEST) / Post(NORMAL) 观察者自动施加侵染，重复调用会被同 tick 去重。</p>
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
        double luck = Math.max(0.0D, attacker.getAttributeValue(AttributeHelper.LUCK));
        double chance = Math.round((XlvbConfig.SHIJIE_FANYAN_COLLAPSE_BASE_CHANCE.get()
                + (luck / 10.0D) * XlvbConfig.SHIJIE_FANYAN_COLLAPSE_PER_LUCK.get()) * 10000.0D) / 10000.0D;
        if (chance <= 0.0D) {
            return;
        }
        if (attacker.getRandom().nextDouble() < chance) {
            XlvbImaginaryHandler.applyCollapse(target, attacker);
        }
    }

    // ================================================================== tooltip

    /**
     * T1 只有固定的配置幸运值（金）；T2/T3 展示固定幸运值，并用自然语句说明每点幸运提高多少暴击率与暴击伤害
     * （配置比例值已 ×100 转成显示百分比，白/红）。这两条暴击属性是动态的——刷新时按佩戴者「总幸运」属性
     * （含其他幸运来源）换算，所以保留「每点幸运提高」的公式句；T3 另示崩解概率说明与转虚数说明，
     * 并注明动态主手属性只在主手切换后刷新、触发效果在命中时按当时属性结算。
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            int luck = profile.luck().getAsInt();
            if (profile == QIANJIE_YICHENG) {
                // T1 千界一乘（金）：仅幸运。
                builder.blank();
                builder.modifier(luck, "%.0f", AttributeHelper.LUCK.value().getDescriptionId(), ChatFormatting.GOLD);
                builder.blank();
            } else if (profile == YONGJIE_ZHIJIAN) {
                // T2 永劫之键（白）：固定幸运 + 每点幸运提高暴击率/暴击伤害（动态加成，保留公式句）+ 幸运影响提示。
                builder.blank();
                builder.modifier(luck, "%.0f", AttributeHelper.LUCK.value().getDescriptionId(), ChatFormatting.WHITE);
                builder.line(Component.translatable("tooltip.xlvergilbaubles.qianjie.crit_per_luck",
                        String.format("%.1f", profile.critChancePerLuck().getAsDouble() * 100.0D),
                        String.format("%.1f", profile.critDamagePerLuck().getAsDouble() * 100.0D))
                        .withStyle(ChatFormatting.WHITE));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_luck")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.hand_switch_note")
                        .withStyle(ChatFormatting.GRAY));
                builder.blank();
            } else if (profile == SHIJIE_FANYAN) {
                // T3 千界一乘·视界反演（红）：幸运取配置值；暴击为每点幸运提高的百分比（动态加成），崩解概率为自然语句说明。
                builder.blank();
                builder.modifier(luck, "%.0f", AttributeHelper.LUCK.value().getDescriptionId(), ChatFormatting.RED);
                builder.line(Component.translatable("tooltip.xlvergilbaubles.qianjie.crit_per_luck",
                        String.format("%.1f", profile.critChancePerLuck().getAsDouble() * 100.0D),
                        String.format("%.1f", profile.critDamagePerLuck().getAsDouble() * 100.0D))
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("item.xlvergilbaubles.shijie_fanyan.special",
                        String.format("%.0f", XlvbConfig.SHIJIE_FANYAN_COLLAPSE_BASE_CHANCE.get() * 100.0D),
                        String.format("%.0f", XlvbConfig.SHIJIE_FANYAN_COLLAPSE_PER_LUCK.get() * 100.0D))
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_luck")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.hand_switch_note")
                        .withStyle(ChatFormatting.GRAY));
                builder.blank();
            }
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
