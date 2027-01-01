package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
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
 * 神之键「华」系列（第五个系列，{@link #SERIES} = {@code hua_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Hua} / {@code DuchenZhiYu} / {@code Fusheng}），
 * 前两个逐行同构（只有配置段与数值不同），第三个把护甲/韧性的数值来源换成「持有者的实击虚数抗性」。
 * 折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：{@code hua} / {@code duchen_zhi_yu} /
 * {@code fusheng}，按变体 JSON 的 {@code tier} 字段分别对应 T1 / T2 / T3。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}，RFC 4122 v3）。旧实现的三条
 * {@code UUID.fromString} 字面量（旧 {@code Hua.java:30-32}）属于非法十六进制的高危写法，本类不再出现。</p>
 *
 * <p><b>属性要点</b>：虚数抗性常驻（原生通道取本件自身抗性，经 {@link XlvbFlameMothResonance#ownImaginaryResistance} 纯读 self）。
 * T1/T2 的护甲与护甲韧性为配置固定比例；T3「浮生」由本件自身抗性直接闭合换算为护甲/护甲韧性总乘比例，
 * 三档全部作为本件原生属性修饰符经现有装备通道施加/移除（近战门槛由库按武器类型门控；不写实体 transient、
 * 不读玩家总属性、不写 NBT 快照）。</p>
 */
public class Hua extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "hua_3rd";

    private static final String VARIANT_HUA = "hua";
    private static final String VARIANT_DUCHEN_ZHI_YU = "duchen_zhi_yu";
    private static final String VARIANT_FUSHENG = "fusheng";

    /** T3「浮生」每点虚数抗性转化的护甲/护甲韧性总乘比例（0.01 = +1%）。 */
    private static final double FUSHENG_ARMOR_RATIO_PER_RESISTANCE = 0.01D;

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param armorPercent    护甲/韧性加成比例（总乘算法）；{@code fromResistance} 为真时该值不用
     * @param fromResistance  是否改由持有者实击虚数抗性推导加成比例（T3「浮生」的口径）
     */
    private record Profile(String variantId,
                           DoubleSupplier armorPercent,
                           boolean fromResistance,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile HUA = new Profile(VARIANT_HUA,
            () -> XlvbConfig.HUA_ARMOR_PERCENT.get(),
            false,
            ChatFormatting.GOLD);

    private static final Profile DUCHEN_ZHI_YU = new Profile(VARIANT_DUCHEN_ZHI_YU,
            () -> XlvbConfig.DUCHEN_ZHI_YU_ARMOR_PERCENT.get(),
            false,
            ChatFormatting.WHITE);

    /** T3：无独立配置键，比例 = 实击虚数抗性 / 100（旧 {@code Fusheng.java:60}）。 */
    private static final Profile FUSHENG = new Profile(VARIANT_FUSHENG,
            () -> 0.0D,
            true,
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(HUA, DUCHEN_ZHI_YU, FUSHENG);

    public Hua() {
        super("duchen_zhi_yu", "fusheng", "hua");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "duchen_zhi_yu", "fusheng", "hua");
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

    /** 档位在当前状态下的护甲加成比例（不含武器门槛判定）。 */
    private static double armorRatio(Profile profile, double ownResistance) {
        if (profile.fromResistance()) {
            return XlvbFlameMothResonance.selfArmorRatioFromResistance(
                    ownResistance, FUSHENG_ARMOR_RATIO_PER_RESISTANCE);
        }
        return profile.armorPercent().getAsDouble();
    }

    // ================================================================== 属性（声明通道）

    /**
     * 原生通道输出本件自身抗性（经 {@link XlvbFlameMothResonance#ownImaginaryResistance} 纯读 self）以及三档的
     * 护甲/护甲韧性总乘比例：T1/T2 为配置固定比例，T3「浮生」由本件自身抗性经
     * {@link XlvbFlameMothResonance#selfArmorRatioFromResistance} 直接闭合换算。全部作为该物品原生属性修饰符
     * 由现有装备通道管理，不写实体 transient、不读玩家总属性。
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
        double ratio = armorRatio(profile, ownResistance);
        sink.add(Attributes.ARMOR, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ratio, "armor");
        sink.add(Attributes.ARMOR_TOUGHNESS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ratio, "armor_toughness");
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("melee");
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 本件实际栈自身虚数抗性（{@link XlvbFlameMothResonance#ownImaginaryResistance}）→
     * 护甲/护甲韧性实际加成百分比（T3 由同一自身抗性经 {@code selfArmorRatioFromResistance} 现算，与原生声明同源；
     * T1/T2 为配置固定比例）→ 绑定提示。不读玩家总属性、不用配置默认值冒充强化件。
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
            double ratio = armorRatio(profile, resistance);
            builder.modifierPercent(ratio, "%.0f%%", Attributes.ARMOR.value().getDescriptionId(), style);
            builder.modifierPercent(ratio, "%.0f%%", Attributes.ARMOR_TOUGHNESS.value().getDescriptionId(), style);
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
