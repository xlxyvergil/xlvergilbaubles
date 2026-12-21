package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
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
 *     <li>T2：幸运 + 派生暴击率 / 暴击伤害（每点幸运 × 0.01 / × 0.02），后两者读<b>当前幸运属性</b>，
 *         因此声明 {@link #dependsOnOtherAttributes()} = true，与 {@code Kalpas} 的跨档派生同一套机制。</li>
 *     <li>T3：同 T2（幸运配置值 40），额外在命中时按幸运折算崩解概率。</li>
 * </ul>
 *
 * <p><b>全档兜底声明</b>：三条属性（LUCK / CRIT_CHANCE / CRIT_DAMAGE）在<b>三档</b>都会声明 ——
 * 不生效时声明 {@code 0.0}。T1 本来没有暴击，仍然声明 0.0，是因为声明引擎只增改、
 * 从不删除未声明的 UUID，否则同一条链上换档会残留上一档的数值。</p>
 *
 * <p><b>事件折叠</b>：T3 旧实现的 {@code EntityHurtByGunEvent.Pre}（转虚数）与
 * {@code Post}（崩解判定）都折叠成静态入口：转虚数通过
 * {@link ImaginaryConversionHelper#registerConversionGate} 在静态块里登记判定（这是本工程既定的
 * 转伤接缝，不是事件订阅），崩解判定暴露为 {@link #onGunHurtPost(LivingEntity, LivingEntity)}
 * 交给 S5 分派器。</p>
 */
public class QianjieYicheng extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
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

    public QianjieYicheng(Properties properties) {
        super(properties, "qianjie_yicheng", "shijie_fanyan", "yongjie_zhijian");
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
                stack -> stack.getItem() instanceof QianjieYicheng);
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
     * 声明幸运与（T2/T3 的）派生暴击。
     *
     * <p>顺序与旧实现一致：先施加幸运，再读<b>当前</b>幸运属性算暴击 —— 读取发生在同一个声明通道内，
     * 靠 {@link #dependsOnOtherAttributes()} = true 让引擎在属性写入后再收集一次。</p>
     *
     * <p>不满足武器限制时三条属性全部声明 {@code 0.0}（不是 return，更不是 removeModifier）。</p>
     */
        @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        // 本档固定幸运值常驻；暴击由安装时绑定玩家幸运换算并固化的快照输出。
        sink.add(AttributeHelper.LUCK, AttributeModifier.Operation.ADD_VALUE,
                profile.luck().getAsInt(), "luck");
        double critChance = storedBoundCritChance(self);
        double critDamage = storedBoundCritDamage(self);
        sink.add(AttributeHelper.CRIT_CHANCE, AttributeModifier.Operation.ADD_VALUE, critChance, "crit_chance");
        sink.add(AttributeHelper.CRIT_DAMAGE, AttributeModifier.Operation.ADD_VALUE, critDamage, "crit_damage");
    }

    /** 安装派生公式：只读绑定玩家当前总幸运（非负），按本档每点幸运系数换算暴击率/暴伤并固化。 */
    public static void captureBoundCrit(ItemStack boundMod, @Nullable LivingEntity boundOwner) {
        if (boundMod == null || boundMod.isEmpty() || boundOwner == null) {
            return;
        }
        Profile profile = xlProfileOf(boundMod);
        if (profile == null) {
            return;
        }
        double effectiveLuck = Math.max(0.0D, boundOwner.getAttributeValue(AttributeHelper.LUCK));
        DoubleSupplier chancePerLuck = profile.critChancePerLuck();
        DoubleSupplier damagePerLuck = profile.critDamagePerLuck();
        double critChance = chancePerLuck == null ? 0.0D : chancePerLuck.getAsDouble() * effectiveLuck;
        double critDamage = damagePerLuck == null ? 0.0D : damagePerLuck.getAsDouble() * effectiveLuck;
        XlvbBoundAttributeSnapshots.putDouble(boundMod, XlvbBoundAttributeSnapshots.TAG_CRIT_CHANCE, critChance);
        XlvbBoundAttributeSnapshots.putDouble(boundMod, XlvbBoundAttributeSnapshots.TAG_CRIT_DAMAGE, critDamage);
    }

    public static double storedBoundCritChance(ItemStack stack) {
        return XlvbBoundAttributeSnapshots.getDouble(stack, XlvbBoundAttributeSnapshots.TAG_CRIT_CHANCE);
    }

    public static double storedBoundCritDamage(ItemStack stack) {
        return XlvbBoundAttributeSnapshots.getDouble(stack, XlvbBoundAttributeSnapshots.TAG_CRIT_DAMAGE);
    }

    /** 卸载：三个变体的三条属性 UUID 全摘。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, AttributeHelper.LUCK,
                    uuidFor(profile.variantId(), AttributeHelper.LUCK));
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

    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 转虚数判定 —— 旧 {@code ShijieFanyan.onGunHurtPre} 的条件。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre} —— 服务端、攻击者佩戴
     * {@code shijie_fanyan} 档、攻击者手持任意枪械（{@link GunTypeChecker#isHoldingAnyGun}）。</p>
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
        return GunTypeChecker.isHoldingAnyGun(attacker);
    }

    /**
     * 枪击命中后的崩解判定。对应旧 {@code ShijieFanyan.onGunHurtPost}
     * （{@code EventPriority.LOWEST}）。
     *
     * <p><b>(事件, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} —— 服务端、攻击者佩戴
     * {@code shijie_fanyan} 档、手持任意枪械、目标未濒死。调用点应在
     * {@code XlvbImaginaryHandler.onGunHurtPost}（NORMAL）之后，保证「这一发已被转成虚数」已经生效。</p>
     *
     * <p>崩解概率 = {@code collapseBaseChance + (幸运 ÷ 10) × collapsePerLuck}，四舍五入到 4 位；
     * 幸运取攻击者<b>当前</b>幸运属性（含本饰品自己给的 40 点），负值按 0。</p>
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
        if (!GunTypeChecker.isHoldingAnyGun(attacker)) {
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
     * 效果文案逐行对齐 TCC 1.5.7 的 {@code QianjieYicheng} / {@code YongjieZhijian} /
     * {@code ShijieFanyan}：T1 只有幸运（金）；T2 幸运 + 幸运折算的暴击率/暴击伤害（白）与
     * 「效果受到幸运值影响」；T3 同结构（红）并按佩戴者当前幸运动态显示崩解概率与转虚数。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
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
                // T2 永劫之键（白）：幸运 + 幸运折算的暴击率 / 暴击伤害 + 幸运影响提示。
                builder.blank();
                builder.modifier(luck, "%.0f", AttributeHelper.LUCK.value().getDescriptionId(), ChatFormatting.WHITE);
                builder.modifier(storedBoundCritChance(stack), "%.2f",
                        AttributeHelper.CRIT_CHANCE.value().getDescriptionId(), ChatFormatting.WHITE);
                builder.modifier(storedBoundCritDamage(stack), "%.2f",
                        AttributeHelper.CRIT_DAMAGE.value().getDescriptionId(), ChatFormatting.WHITE);
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_luck")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.blank();
            } else if (profile == SHIJIE_FANYAN) {
                // T3 千界一乘·视界反演（红）：幸运取配置值，暴击与崩解概率按佩戴者当前幸运动态计算。
                builder.blank();
                double critChance = 0.0D;
                double critDamage = 0.0D;
                double collapseChance = 0.0D;
                if (level != null && level.isClientSide()) {
                    LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                    if (wearer != null) {
                        int actualLuck = (int) wearer.getAttributeValue(AttributeHelper.LUCK);
                        collapseChance = (XlvbConfig.SHIJIE_FANYAN_COLLAPSE_BASE_CHANCE.get()
                                + (actualLuck / 10.0D) * XlvbConfig.SHIJIE_FANYAN_COLLAPSE_PER_LUCK.get()) * 100.0D;
                    }
                }
                critChance = storedBoundCritChance(stack);
                critDamage = storedBoundCritDamage(stack);
                builder.modifier(luck, "%.0f", AttributeHelper.LUCK.value().getDescriptionId(), ChatFormatting.RED);
                builder.modifier(critChance, "%.2f",
                        AttributeHelper.CRIT_CHANCE.value().getDescriptionId(), ChatFormatting.RED);
                builder.modifier(critDamage, "%.2f",
                        AttributeHelper.CRIT_DAMAGE.value().getDescriptionId(), ChatFormatting.RED);
                builder.line(Component.translatable("item.xlvergilbaubles.shijie_fanyan.special",
                        String.format("%.1f", collapseChance)).withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_luck")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                builder.blank();
            }
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
