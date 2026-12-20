package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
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
 * 前两个逐行同构（只有配置段与数值不同），第三个把护甲/韧性的数值来源换成「佩戴者的实击虚数抗性」。
 * 折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：{@code hua} / {@code duchen_zhi_yu} /
 * {@code fusheng}，按变体 JSON 的 {@code tier} 字段分别对应 T1 / T2 / T3。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}，RFC 4122 v3）。旧实现的三条
 * {@code UUID.fromString} 字面量（旧 {@code Hua.java:30-32}）属于非法十六进制的高危写法，本类不再出现。</p>
 *
 * <p><b>属性要点</b>：虚数抗性常驻；护甲与护甲韧性为<b>条件性</b>属性 —— 只在主手为近战武器时生效。
 * 按「全档兜底」契约，不满足门槛时同样声明 <b>0.0</b>（而不是 {@code removeModifier}）：
 * 父类只会增改本次声明过的 UUID，从不删除未声明项，否则换档/换武器会残留旧修饰符。</p>
 */
public class Hua extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "hua_3rd";

    private static final String VARIANT_HUA = "hua";
    private static final String VARIANT_DUCHEN_ZHI_YU = "duchen_zhi_yu";
    private static final String VARIANT_FUSHENG = "fusheng";

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param armorPercent    护甲/韧性加成比例（总乘算法）；{@code fromResistance} 为真时该值不用
     * @param fromResistance  是否改由佩戴者实击虚数抗性推导加成比例（T3「浮生」的口径）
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

    public Hua(Properties properties) {
        super(properties, "duchen_zhi_yu", "fusheng", "hua");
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
    private static double armorRatio(Profile profile, LivingEntity entity) {
        if (profile.fromResistance()) {
            return Math.max(0.0D, ImaginaryResistanceHelper.getResistanceValue(entity)) / 100.0D;
        }
        return profile.armorPercent().getAsDouble();
    }

    // ================================================================== 属性（声明通道）

    /**
     * 声明虚数抗性（常驻）与护甲/护甲韧性（近战门槛，否则 0.0 兜底）。
     *
     * <p>旧 {@code Hua.java:63-74} 在不满足门槛时调 {@code removeModifier} 摘除两条修饰符；
     * 但 {@code AttributeHelper.removeModifier} 在声明收集模式下是空操作，搬过来等于「不摘」。
     * 这里改为<b>恒声明、值取 0.0</b>：非收集模式下就会写入一条 0 值的同 UUID 修饰符，
     * 效果与旧实现的「清掉」等价，且不会残留上一档的数值。</p>
     */
        @Override
    protected void collectPermanentModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(self);
        double resistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
        sink.add(XlAttributes.imaginaryDamageResistance(), AttributeModifier.Operation.ADD_VALUE,
                resistance, "imaginary_resistance");
        // 固定护甲百分比档是常驻值，交给原生通道；按抗性实时换算的档仍走功能通道。
        if (!profile.fromResistance()) {
            double ratio = profile.armorPercent().getAsDouble();
            sink.add(Attributes.ARMOR, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ratio, "armor");
            sink.add(Attributes.ARMOR_TOUGHNESS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, ratio, "armor_toughness");
        }
    }

    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile == null || entity == null || !profile.fromResistance()) {
            return;
        }
        // 由实体当前总抗性实时换算护甲的档位属于动态派生，仍由功能通道施加。
        double ratio = matchesRestriction(entity) ? armorRatio(profile, entity) : 0.0D;
        AttributeHelper.applyModifier(entity, Attributes.ARMOR, ratio,
                uuidFor(profile.variantId(), Attributes.ARMOR), nameOf(profile, "armor"),
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        AttributeHelper.applyModifier(entity, Attributes.ARMOR_TOUGHNESS, ratio,
                uuidFor(profile.variantId(), Attributes.ARMOR_TOUGHNESS), nameOf(profile, "armor_toughness"),
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /** 卸载：三个变体的三条属性 UUID 全摘（多摘不存在的 UUID 是空操作）。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
            AttributeHelper.removeModifier(entity, Attributes.ARMOR,
                    uuidFor(profile.variantId(), Attributes.ARMOR));
            AttributeHelper.removeModifier(entity, Attributes.ARMOR_TOUGHNESS,
                    uuidFor(profile.variantId(), Attributes.ARMOR_TOUGHNESS));
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    /**
     * 护甲类属性随手持武器类型与（T3）虚数抗性变化，必须走事件驱动刷新，不能只在装备时算一次。
     */
    @Override
    public boolean isEventDriven() {
        return true;
    }

    /** T3 的加成比例直接由别的属性推导，装备变更/击杀结算时要重算。 */
    @Override
    public boolean dependsOnOtherAttributes() {
        return true;
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("melee");
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 护甲% → 护甲韧性% →（T3）受虚数抗性影响 → 绑定提示。
     *
     * <p>比例直接交给 {@link TooltipBuilder#modifierPercent}（内部 ×100），配置里存的是比例不再乘 100；
     * T3 的比例取客户端解析到的佩戴者实击虚数抗性，取不到佩戴者时按 0 显示。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
            ChatFormatting style = profile.tooltipStyle();

            double ratio;
            if (profile.fromResistance()) {
                LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                ratio = wearer == null
                        ? 0.0D
                        : Math.max(0.0D, ImaginaryResistanceHelper.getResistanceValue(wearer)) / 100.0D;
            } else {
                ratio = profile.armorPercent().getAsDouble();
            }

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            builder.modifierPercent(ratio, "%.0f%%", Attributes.ARMOR.value().getDescriptionId(), style);
            builder.modifierPercent(ratio, "%.0f%%", Attributes.ARMOR_TOUGHNESS.value().getDescriptionId(), style);
            builder.onlyIf(profile.fromResistance(), b -> b.line(
                    Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                            .withStyle(ChatFormatting.LIGHT_PURPLE)));
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
