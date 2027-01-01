package com.xlxyvergil.xlvergilbaubles.items;

import net.minecraft.core.Holder;
import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.registry.XlMobEffects;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryInfectionHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「地藏御魂」系列（{@link #SERIES} = {@code dizang_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档两套类：{@code DizangYuhun}（T1）、{@code QinshiZhijian}（T2）、
 * {@code YuhunShixian}（T3 的独立类，虽然与本类的 T3 变体同名但不是同一个文件）。三者行为同构：
 * <b>近战命中时按当前护甲/韧性的一个比例把它们削掉</b>，T3 的削甲比例改为「攻击者虚数抗性 ÷ 100」，
 * 并额外施加虚数侵染。</p>
 *
 * <p>本类<b>不产生任何持有者属性</b>：削甲作用在<b>被击目标</b>身上，走
 * {@link AttributeHelper#applyStackingModifier} 的「叠加式临时修饰符」，与旧实现一致。
 * 因此这里没有条件性属性需要 0.0 兜底，也没有需要 {@code removeVariantModifiers} 清理的 UUID ——
 * 削甲 UUID 由 {@link #uuidFor} 按「变体 id + 属性」派生，重复命中时同一个 UUID 会继续叠加，
 * 不会产生新修饰符。</p>
 *
 * <p><b>事件折叠</b>：旧实现的 {@code @SubscribeEvent(LivingIncomingDamageEvent, LOWEST)} 折叠成
 * {@link #onMeleeHurt(LivingEntity, LivingEntity)}，由 S5 分派器调用（见方法 javadoc 的事件说明）。</p>
 */
public class DizangYuhun extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "dizang_tdk";

    private static final String VARIANT_DIZANG_YUHUN = "dizang_yuhun";
    private static final String VARIANT_QINSHI_ZHIJIAN = "qinshi_zhijian";
    private static final String VARIANT_YUHUN_SHIXIAN = "yuhun_shixian";

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param configuredStripPercent T1/T2 的削甲比例配置（比例值）；T3 为 {@code null}，改由
     *                               {@link #stripPercentFor(Profile, LivingEntity)} 按抗性实时计算
     * @param appliesInfection       命中后是否额外施加虚数侵染（旧 T3 {@code YuhunShixian} 独有）
     * @param tooltipStyle           tooltip 文本颜色，沿用旧三档的金 / 白 / 红
     */
    private record Profile(String variantId,
                           @Nullable DoubleSupplier configuredStripPercent,
                           boolean appliesInfection,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile DIZANG_YUHUN = new Profile(VARIANT_DIZANG_YUHUN,
            () -> XlvbConfig.DIZANG_YUHUN_ARMOR_STRIP_PERCENT.get(),
            false,
            ChatFormatting.GOLD);

    private static final Profile QINSHI_ZHIJIAN = new Profile(VARIANT_QINSHI_ZHIJIAN,
            () -> XlvbConfig.QINSHI_ZHIJIAN_ARMOR_STRIP_PERCENT.get(),
            false,
            ChatFormatting.WHITE);

    private static final Profile YUHUN_SHIXIAN = new Profile(VARIANT_YUHUN_SHIXIAN,
            null,
            true,
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(DIZANG_YUHUN, QINSHI_ZHIJIAN, YUHUN_SHIXIAN);

    public DizangYuhun() {
        super("dizang_yuhun", "qinshi_zhijian", "yuhun_shixian");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "dizang_yuhun", "qinshi_zhijian", "yuhun_shixian");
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
    private static Profile profileOfWearer(LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> DizangYuhun.is(stack));
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    // ================================================================== 属性（声明通道）

    /**
     * 三档都没有持有者侧属性：削甲只作用在被击目标身上，走事件路径而不是声明通道。
     *
     * <p>这里保持空实现是有意的 —— 一旦未来给本系列加常驻属性，必须在该方法里对<b>所有三档</b>
     * 都声明一遍（不生效的档位声明 0.0），不要用 {@code removeModifier} 表达「这一档没有」。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 无持有者属性，见类 javadoc。
    }

    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        // 无持有者属性可摘；目标身上的削甲是临时修饰符，不随卸下回收（旧实现同此语义）。
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("melee");
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 近战命中后削甲。对应旧 {@code DizangYuhun} / {@code QinshiZhijian} /
     * {@code YuhunShixian} 的 {@code onLivingHurt}。
     *
     * <p><b>(事件, 触发条件)</b>：{@code LivingIncomingDamageEvent}（{@code EventPriority.LOWEST}）——
     * 伤害源为 {@code player_attack} 或 {@code mob_attack}、服务端、攻击者存活且主手是近战武器、
     * 攻击者装配本系列任一档、目标未濒死。</p>
     *
     * <p>削甲顺序与旧实现一致：先按<b>当前</b>护甲值算出本次削去量（四舍五入到 2 位小数，
     * 且不超过当前值），再对 {@code ARMOR} 与 {@code ARMOR_TOUGHNESS} 各叠加一次负向 ADDITION。
     * 因为每次都读「已削过」的当前值，多次命中是收敛的（不会把护甲削成负数）。</p>
     *
     * @param attacker 攻击者（持有者）
     * @param target   被命中的目标
     */
    public static void onMeleeHurt(LivingEntity attacker, LivingEntity target) {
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
        double percent = stripPercentFor(profile, attacker);
        stripArmour(target, Attributes.ARMOR, percent, profile, "armor_strip");
        stripArmour(target, Attributes.ARMOR_TOUGHNESS, percent, profile, "toughness_strip");

        if (profile.appliesInfection()) {
            // 旧 T3 的 TccAttributeEvents.applyInfection(target, attacker, resolveMaxLevel(attacker))
            XlvbImaginaryHandler.applyInfection(target, attacker,
                    ImaginaryInfectionHelper.resolveMaxLevel(attacker));
        }
    }

    /**
     * 该档位的削甲比例（比例值）。
     *
     * <p>T1/T2 读配置；T3 沿用旧 {@code YuhunShixian} 的做法：{@code 虚数抗性 ÷ 100}
     * （30 点抗性 = 削 30%），抗性用 {@link ImaginaryResistanceHelper#getResistanceValue}
     * 读取（负值按 0），再封顶 100% —— 旧实现没有封顶，抗性 > 100 时会一次削掉全部护甲，
     * 这里按「比例不超过 1」修正。</p>
     */
    private static double stripPercentFor(Profile profile, LivingEntity attacker) {
        DoubleSupplier configured = profile.configuredStripPercent();
        if (configured != null) {
            return Math.max(0.0D, Math.min(1.0D, configured.getAsDouble()));
        }
        // 神之键效果：命中事件当下现读攻击者主手实际安装的同组逐火之蛾「科斯魔」自身声明的虚数抗性
        // （权威物品读取，负值按 0），不读玩家总属性 / NBT 快照 / 缓存；未实际安装该件时按 0。
        double resistance = XlvbFlameMothResonance.installedHostResistance(
                attacker, DizangYuhun.class, Kosma.class).orElse(0.0D);
        return Math.max(0.0D, Math.min(1.0D, resistance / 100.0D));
    }

    /**
     * 对目标某条属性叠加一次负向修饰符。
     *
     * <p>{@code percent} 是比例（0.05 = 5%），直接乘当前值，不 ×100。</p>
     */
    private static void stripArmour(LivingEntity target, Holder<Attribute> attribute, double percent,
                                    Profile profile, String suffix) {
        if (percent <= 0.0D) {
            return;
        }
        double current = target.getAttributeValue(attribute);
        if (current <= 0.0D) {
            return;
        }
        double strip = Math.min(Math.round(current * percent * 100.0D) / 100.0D, current);
        if (strip <= 0.0D) {
            return;
        }
        AttributeHelper.applyStackingModifier(target, attribute, -strip,
                uuidFor(profile.variantId(), attribute),
                "xlvergilbaubles." + profile.variantId() + "." + suffix,
                AttributeModifier.Operation.ADD_VALUE);
    }

    // ================================================================== tooltip

    /**
     * 效果文案逐行对齐 TCC 1.5.7 的 {@code DizangYuhun} / {@code QinshiZhijian} / {@code YuhunShixian}：
     * 紧跟头部、不加前导空行；T1/T2 为金色「攻击必定削减目标当前护甲/韧性 X%」（X 取各自配置），
     * T3 御魂示现为金色「攻击必定削减目标当前护甲/韧性」+ 亮紫色「效果受到虚数抗性影响」。
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            if (profile.appliesInfection()) {
                // T3：文案不带数字，削甲比例来自实际安装的同组逐火之蛾「科斯魔」自身抗性；灰行标明同武器安装条件。
                builder.line(Component.translatable("item.xlvergilbaubles.dawn.key_effect_resistance")
                        .withStyle(ChatFormatting.GOLD));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.flame_moth_required",
                        Component.translatable("item.xlvergilbaubles.kosma")).withStyle(ChatFormatting.GRAY));
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            } else {
                double percent = profile.configuredStripPercent().getAsDouble() * 100.0D;
                builder.line(Component.translatable("item.xlvergilbaubles.dawn.key_effect",
                        String.format("%.0f", percent)).withStyle(ChatFormatting.GOLD));
            }
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
