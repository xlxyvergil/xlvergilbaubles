package com.xlxyvergil.xlvergilbaubles.items;

import net.minecraft.world.entity.ai.attributes.Attribute;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.client.LibClientTooltip;
import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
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
 * 神之键「格蕾修」系列（第三个系列，{@link #SERIES} = {@code griseo_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Griseo} / {@code HuishiZhijuan} / {@code Fanxing}），
 * 三者共享「虚数抗性 + 受击冷却」两条语义，只差冷却算法与繁星额外的幸运值联动：
 * <b>一个物品 id {@code griseo} + 变体 NBT 才是档位</b>（{@code griseo} / {@code huishi_zhijuan} /
 * {@code fanxing}，分别对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@code XlBoundCurioItem.uuidFor}，RFC 4122 v3）：
 * 本工程不兼容旧存档，唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」。
 * 虚数抗性三档各一条；幸运值只有 T3（繁星）一条，其余变体不声明。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻；T3 在手持冲锋枪时把「当前虚数抗性 × 系数」转成幸运值
 * （条件不成立时声明 0.0）；受击冷却由 S5 的 mitigation 分派器调用 {@link #hurtCooldownTicks}
 * 现算，只有手持任意枪械时才返回非 {@code null}。本类不加任何静态监听器。</p>
 */
public class Griseo extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "griseo_3rd";

    private static final String VARIANT_GRISEO = "griseo";
    private static final String VARIANT_HUISHI_ZHIJUAN = "huishi_zhijuan";
    private static final String VARIANT_FANXING = "fanxing";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundCurioItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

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

    public Griseo(Properties properties) {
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

    // ================================================================== 属性（声明通道）

    /**
     * 声明虚数抗性与（仅 T3）幸运值。真正写入由父类 {@code applyDeclaredEffects} 统一完成。
     *
     * <p>T3 的幸运值在「没拿冲锋枪」时声明成 <b>0.0</b>：{@code applyDeclaredEffects} 只做
     * 「按 UUID 加/改」，从不删除本次没声明的 UUID，声明 0.0 才能保证切枪后不残留。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile == null || entity == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        double resistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
        AttributeHelper.applyModifier(entity, XlAttributes.imaginaryDamageResistance(), resistance,
                uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()),
                nameOf(profile, "imaginary_resistance"),
                AttributeModifier.Operation.ADD_VALUE);

        if (!profile.hasLuck()) {
            return;
        }
        double luck = 0.0D;
        if (matchesRestriction(entity)) {
            // 旧实现先施加虚数抗性，再按实体当前总抗性换算幸运值：
            //   luck = (int) ((int) Math.round(x * 10000) / 10000.0)
            // 外层强转 int 就是向下取整，内层 4 位小数舍入对它毫无意义，故直接写 floor。
            // 向下取整是有意的：0.9 不该被算成 1 点幸运，否则抗性微涨就多一格增益。
            double x = entity.getAttributeValue(XlAttributes.imaginaryDamageResistance())
                    * profile.luckPerResistance().getAsDouble();
            luck = (int) Math.floor(x);
        }
        AttributeHelper.applyModifier(entity, Attributes.LUCK, luck,
                uuidFor(profile.variantId(), Attributes.LUCK), nameOf(profile, "luck"),
                AttributeModifier.Operation.ADD_VALUE);
    }

    /** 卸载：三个变体的 UUID 全摘（多摘不存在的 UUID 是空操作）。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
            if (profile.hasLuck()) {
                AttributeHelper.removeModifier(entity, Attributes.LUCK,
                        uuidFor(profile.variantId(), Attributes.LUCK));
            }
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 受击冷却（S5 分派用）

    /**
     * 手持任意枪械时的受击冷却时长（tick）；不持枪返回 {@code null}（表示「本件不参与」）。
     *
     * <p>旧 {@code IDamageMitigation.hurtCooldownTicks} 在 xlvb 与 tcclib 里都不存在，
     * 折叠后由 S5 的 mitigation 分派器统一调用本方法。T1 读单值配置；T2/T3 的公式为
     * {@code baseCooldown + (luck / 2) * luckPerTick}，再以 {@code maxCooldown} 封顶。</p>
     */
    @Nullable
    public static Integer hurtCooldownTicks(LivingEntity wearer) {
        if (wearer == null || !GunTypeChecker.isHoldingAnyGun(wearer)) {
            return null;
        }
        ItemStack stack = CurioSearchHelper.findFirstEquippedStack(wearer,
                s -> s.getItem() instanceof Griseo);
        if (stack.isEmpty()) {
            return null;
        }
        Profile profile = profileOf(stack);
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

    /**
     * T3（繁星）的幸运值依赖虚数抗性，需要在属性刷新事件里重算；
     * 无参钩子拿不到实体，本类统一返回 {@code true}（多刷一次无害，少刷会卡住幸运值）。
     */
    @Override
    public boolean dependsOnOtherAttributes() {
        return true;
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("smg");
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 受击冷却 →（T2/T3 受幸运值影响）。
     *
     * <p>冷却行展示基础配置值：{@code appendVariantTooltip} 拿不到佩戴者实体，
     * 动态幸运值（旧实现经客户端 tooltip 扩展解析佩戴者）留给 S10/S11 的客户端扩展，
     * 这里不引入客户端耦合。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            // 旧实现用 TaczCuriosClientTooltip.resolveWearer 解析佩戴者后实时算；这里用 tcclib 等价入口。
            LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
            double resistance = wearer != null
                    ? wearer.getAttributeValue(XlAttributes.imaginaryDamageResistance())
                    : 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
            ChatFormatting style = profile.tooltipStyle();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            int cooldown = wearer != null
                    ? computeCooldownTicks(wearer, profile)
                    : profile.baseCooldown().getAsInt();
            builder.line(Component.translatable(profile.cooldownLangKey(), cooldown).withStyle(style));
            if (profile.hasLuck()) {
                int luck = 0;
                if (wearer != null) {
                    luck = (int) Math.floor(Math.max(0.0D, wearer.getAttributeValue(Attributes.LUCK))
                            * profile.luckPerResistance().getAsDouble());
                }
                builder.modifier(luck, "%.0f", Attributes.LUCK.value().getDescriptionId(), style);
            }
            if (profile.extraLangKey() != null) {
                builder.line(Component.translatable(profile.extraLangKey())
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
