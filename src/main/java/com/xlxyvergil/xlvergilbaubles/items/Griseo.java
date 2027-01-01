package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「格蕾修」系列（第三个系列，{@link #SERIES} = {@code griseo_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Griseo} / {@code HuishiZhijuan} / {@code Fanxing}），
 * 三者共享「虚数抗性 + 受击冷却」两条语义，只差冷却算法与繁星额外的幸运值联动：
 * <b>一个物品 id {@code griseo} + 变体 NBT 才是档位</b>（{@code griseo} / {@code huishi_zhijuan} /
 * {@code fanxing}，分别对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@code XlBoundModItem.uuidFor}，RFC 4122 v3）：
 * 本工程不兼容旧存档，唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」。
 * 虚数抗性三档都由原生物品属性通道提供本件自身抗性；T3（繁星）的幸运也作为本件原生属性，由该实际物品栈
 * 自身抗性直接闭合换算后输出，其余变体不声明幸运。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻；T3 的幸运由本件自身抗性（{@code self} 实际栈）按配置系数向下取整，
 * 作为本件原生属性修饰符经现有装备通道施加/移除（不写实体 transient、不读玩家总属性、不写改装件 NBT）。
 * 受击冷却由 S5 的 mitigation 分派器调用
 * {@link #hurtCooldownTicks} 在受击当下读取使用者此刻的幸运属性现算，只有主手装有有效的本系列改装件时
 * 才返回非 {@code null}。本类不加任何静态监听器。</p>
 */
public class Griseo extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "griseo_3rd";

    private static final String VARIANT_GRISEO = "griseo";
    private static final String VARIANT_HUISHI_ZHIJUAN = "huishi_zhijuan";
    private static final String VARIANT_FANXING = "fanxing";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundModItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param hasLuck        仅 T3（繁星）把虚数抗性换算成幸运值；T1/T2 完全不声明 LUCK。
     * @param fixedCooldown  T1 直接读单一配置；T2/T3 的冷却随幸运值增长并受上限约束。
     * @param luckPerResistance T3 专用：每点虚数抗性转成的幸运值；T1/T2 恒 0。
     */
    private record Profile(String variantId,
                           boolean hasLuck,
                           IntSupplier baseCooldown,
                           IntSupplier luckPerTick,
                           IntSupplier maxCooldown,
                           DoubleSupplier luckPerResistance,
                           boolean fixedCooldown,
                           String cooldownLangKey,
                           String extraLangKey,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile GRISEO = new Profile(VARIANT_GRISEO, false,
            () -> XlvbConfig.GRISEO_HURT_COOLDOWN_TICKS.get(),
            () -> 0,
            () -> XlvbConfig.GRISEO_HURT_COOLDOWN_TICKS.get(),
            () -> 0.0D,
            true,
            "item.xlvergilbaubles.griseo.effect",
            null,
            ChatFormatting.GOLD);

    private static final Profile HUISHI_ZHIJUAN = new Profile(VARIANT_HUISHI_ZHIJUAN, false,
            () -> XlvbConfig.HUISHI_ZHIJUAN_BASE_COOLDOWN.get(),
            () -> XlvbConfig.HUISHI_ZHIJUAN_LUCK_PER_TICK.get(),
            () -> XlvbConfig.HUISHI_ZHIJUAN_MAX_COOLDOWN.get(),
            () -> 0.0D,
            false,
            "item.xlvergilbaubles.huishi_zhijuan.effect",
            "tooltip.xlvergilbaubles.affected_by_luck",
            ChatFormatting.WHITE);

    private static final Profile FANXING = new Profile(VARIANT_FANXING, true,
            () -> XlvbConfig.FANXING_BASE_COOLDOWN.get(),
            () -> XlvbConfig.FANXING_LUCK_PER_TICK.get(),
            () -> XlvbConfig.FANXING_MAX_COOLDOWN.get(),
            () -> XlvbConfig.FANXING_LUCK_PER_RESISTANCE.get(),
            false,
            "item.xlvergilbaubles.fanxing.special_cooldown",
            "tooltip.xlvergilbaubles.affected_by_luck",
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(GRISEO, HUISHI_ZHIJUAN, FANXING);

    public Griseo() {
        super("fanxing", "griseo", "huishi_zhijuan");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "fanxing", "griseo", "huishi_zhijuan");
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

    // ================================================================== 属性（声明通道）

    /**
     * 原生通道输出本件自身抗性（经 {@link XlvbFlameMothResonance#ownImaginaryResistance} 纯读 self）与
     * T3 繁星由「本件自身抗性」直接闭合换算的幸运（{@link XlvbFlameMothResonance#selfLuckFromResistance}）。
     * 全部作为该物品的原生属性修饰符由现有装备通道管理，不写实体 transient、不读玩家总属性。
     */
    @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        double ownResistance = XlvbFlameMothResonance.ownImaginaryResistance(self);
        sink.add(XlAttributes.imaginaryDamageResistance(), AttributeModifier.Operation.ADD_VALUE,
                ownResistance, "imaginary_resistance");
        if (profile.hasLuck()) {
            double luck = XlvbFlameMothResonance.selfLuckFromResistance(ownResistance,
                    profile.luckPerResistance().getAsDouble());
            sink.add(Attributes.LUCK, AttributeModifier.Operation.ADD_VALUE, luck, "luck");
        }
    }

    // ================================================================== 受击冷却（S5 分派用）

    /**
     * 主手本系列改装件的受击冷却时长（tick）；未生效时返回 {@code null}（表示「本件不参与」）。
     *
     * <p>旧 {@code IDamageMitigation.hurtCooldownTicks} 在 xlvb 与 xlvlib 里都不存在，
     * 折叠后由 S5 的 mitigation 分派器在受击事件里统一调用本方法。T1 读单值配置；T2/T3 的公式为
     * {@code baseCooldown + (luck / 2) * luckPerTick}，再以 {@code maxCooldown} 封顶；
     * 幸运取受击当下使用者<b>此刻</b>的 LUCK 属性（含本件 T3 主手提供的部分），不读任何 NBT 或缓存。</p>
     */
    @Nullable
    public static Integer hurtCooldownTicks(LivingEntity wearer) {
        if (wearer == null) {
            return null;
        }
        ItemStack stack = XlvbModLookup.findFirstEquippedStack(wearer,
                s -> Griseo.is(s));
        if (stack.isEmpty()) {
            return null;
        }
        Profile profile = xlProfileOf(stack);
        if (profile == null) {
            return null;
        }
        return computeCooldownTicks(wearer, profile);
    }

    private static int computeCooldownTicks(LivingEntity entity, Profile profile) {
        if (profile.fixedCooldown()) {
            return profile.baseCooldown().getAsInt();
        }
        int luck = (int) entity.getAttributeValue(Attributes.LUCK);
        int cooldown = profile.baseCooldown().getAsInt()
                + (luck / 2) * profile.luckPerTick().getAsInt();
        return Math.min(cooldown, profile.maxCooldown().getAsInt());
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("smg");
    }

    // ================================================================== tooltip

    /**
     * tooltip：自身抗性行与 T3 幸运属性行都从当前实际物品栈 stack 经
     * {@link XlvbFlameMothResonance#ownImaginaryResistance} / {@code selfLuckFromResistance} 现算（与原生声明同源），
     * 直接显示属性数值，不显示换算公式、不读玩家实体或总属性；受击冷却在事件时读取持有者当前 LUCK
     * （含本件原生幸运），此处只展示冷却的配置系数/固定冷却说明。
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            double resistance = XlvbFlameMothResonance.ownImaginaryResistance(stack);
            ChatFormatting style = profile.tooltipStyle();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            if (profile.fixedCooldown()) {
                builder.line(Component.translatable(profile.cooldownLangKey(),
                        profile.baseCooldown().getAsInt()).withStyle(style));
            } else {
                builder.line(Component.translatable(profile.cooldownLangKey(),
                        profile.baseCooldown().getAsInt(), profile.luckPerTick().getAsInt(),
                        profile.maxCooldown().getAsInt()).withStyle(style));
            }
            if (profile.hasLuck()) {
                double luck = XlvbFlameMothResonance.selfLuckFromResistance(resistance,
                        profile.luckPerResistance().getAsDouble());
                builder.modifier(luck, "%.0f", Attributes.LUCK.value().getDescriptionId(), style);
            }
            if (profile.extraLangKey() != null) {
                builder.line(Component.translatable(profile.extraLangKey())
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
