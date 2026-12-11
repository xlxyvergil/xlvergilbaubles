package com.xlxyvergil.xlvergilbaubles.items;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.ai.attributes.Attribute;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import top.theillusivec4.curios.api.SlotContext;

/**
 * 神之键「夏日海滩」系列（第三个系列，{@link #SERIES} = {@code heaven_fire_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code SummerBeach} / {@code BrahmaBeasts} / {@code Salvation}），
 * 前两档是纯属性饰品（配置里一个键都没有），第三档「救世」额外给击退抗性、抗性提升与减伤：
 * <b>一个物品 id {@code summer_beach} + 变体 NBT 才是档位</b>（{@code summer_beach} /
 * {@code brahma_beasts} / {@code salvation}，分别对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@code XlBoundCurioItem.uuidFor}，RFC 4122 v3）：
 * 本工程不兼容旧存档，唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」。
 * 虚数抗性三档各一条；击退抗性只有 T3（救世）一条，其余变体不声明。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻（{@code calculateTotalResistance(1, tag)}）；
 * T3 的击退抗性只在手持手枪时生效（条件不成立时声明 0.0）；T3 的抗性提升是「装备瞬间一次
 * + 每 200 tick 续期」两条路径，但<b>门槛不同</b>：装备那次 2400 tick / amp 2、要求
 * {@code matchesRestriction}（主手手枪，旧 {@code Salvation.applySideEffects} 外层就是这个判断）；
 * 续期读配置 amp、<b>不看枪种</b>（旧 {@code onPlayerTick}）。减伤由 S5 的
 * mitigation 分派器调用 {@link #retainFactor} 现算。本类不加任何静态监听器。</p>
 */
public class SummerBeach extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "heaven_fire_3rd";

    private static final String VARIANT_SUMMER_BEACH = "summer_beach";
    private static final String VARIANT_BRAHMA_BEASTS = "brahma_beasts";
    private static final String VARIANT_SALVATION = "salvation";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundCurioItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * <p>T1/T2 的配置键在旧工程里就是空段，这里用恒 0 的 supplier 占位，
     * 避免给它们凭空造出配置项（硬约束：默认值与范围照旧工程）。</p>
     *
     * @param salvation T3 才有抗性提升 / 击退抗性 / 减伤三件额外行为。
     */
    private record Profile(String variantId,
                           DoubleSupplier damageReduction,
                           IntSupplier resistanceLevel,
                           boolean salvation,
                           String tooltipDamageReductionKey,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile SUMMER_BEACH = new Profile(VARIANT_SUMMER_BEACH,
            () -> 0.0D, () -> 0, false, null, ChatFormatting.RED);

    private static final Profile BRAHMA_BEASTS = new Profile(VARIANT_BRAHMA_BEASTS,
            () -> 0.0D, () -> 0, false, null, ChatFormatting.RED);

    private static final Profile SALVATION = new Profile(VARIANT_SALVATION,
            () -> XlvbConfig.SALVATION_DAMAGE_REDUCTION.get(),
            () -> XlvbConfig.SALVATION_RESISTANCE_LEVEL.get(),
            true,
            "tooltip.xlvergilbaubles.damage_reduction",
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(SUMMER_BEACH, BRAHMA_BEASTS, SALVATION);

    public SummerBeach(Properties properties) {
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

    // ------------------------------------------------------------------ 旧物品行为（附魔 / 耐久）

    /** 旧 {@code SummerBeach} 系三个类都不可附魔。 */
    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public int getEnchantmentValue() {
        return 0;
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return false;
    }

    // ================================================================== 属性（声明通道）

    /**
     * 声明虚数抗性与（仅 T3）击退抗性。真正写入由父类 {@code applyDeclaredEffects} 统一完成。
     *
     * <p>T3 的击退抗性在「没拿手枪」时声明成 <b>0.0</b>：{@code applyDeclaredEffects} 只做
     * 「按 UUID 加/改」，从不删除本次没声明的 UUID，声明 0.0 才能保证切枪后不残留。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile == null || entity == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        double resistance = ImaginaryResistanceHelper.calculateTotalResistance(1, tag);
        AttributeHelper.applyModifier(entity, XlAttributes.imaginaryDamageResistance(), resistance,
                uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()),
                nameOf(profile, "imaginary_resistance"),
                AttributeModifier.Operation.ADD_VALUE);

        if (!profile.salvation()) {
            return;
        }
        double knockback = matchesRestriction(entity) ? 1.0D : 0.0D;
        AttributeHelper.applyModifier(entity, Attributes.KNOCKBACK_RESISTANCE, knockback,
                uuidFor(profile.variantId(), Attributes.KNOCKBACK_RESISTANCE),
                nameOf(profile, "knockback_resistance"),
                AttributeModifier.Operation.ADD_VALUE);
    }

    /** 卸载：三个变体的 UUID 全摘（多摘不存在的 UUID 是空操作）。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
            if (profile.salvation()) {
                AttributeHelper.removeModifier(entity, Attributes.KNOCKBACK_RESISTANCE,
                        uuidFor(profile.variantId(), Attributes.KNOCKBACK_RESISTANCE));
            }
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 周期效果 / 装备钩子

    /**
     * T3 的抗性提升续期：每 200 tick 给 2400 tick，amp 读 {@code salvation.resistanceLevel}
     * （装备瞬间另有一次固定 amp 2 的发放，见 {@link #onEquip}）。
     *
     * <p>旧实现是 {@code PlayerTickEvent.END} 上的静态监听器，本轮折叠进 {@code curioTick}
     * 以遵守「不加静态监听器」的约束；条件同为「装备中 + 服务端」，行为等价。
     * T1/T2 无周期逻辑。</p>
     */
    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
        LivingEntity entity = slotContext.entity();
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        Profile profile = profileOf(stack);
        if (profile == null || !profile.salvation()) {
            return;
        }
        if (entity.tickCount % 200 == 0) {
            entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2 * 60 * 20,
                    profile.resistanceLevel().getAsInt(), false, false, true));
        }
    }

    /**
     * 装备瞬间补发一次抗性提升（旧 {@code Salvation.applySideEffects}：装备 / 属性重建时下发
     * 2400 tick、amp <b>2</b>）。
     *
     * <p>为什么必须有这一条：{@link #curioTick} 只在 {@code tickCount % 200 == 0} 时续期，
     * 装备瞬间到下一次续期之间最长有 10 秒完全没有抗性提升；旧实现用两条路径叠在一起
     * （装备瞬间一次 + 每 200 tick 续期），这里补齐装备那一次。</p>
     *
     * <p>参数与旧的 {@code applySideEffects} 逐条一致：时长 {@code 2 * 60 * 20}（2400 tick）、
     * amp 固定 {@code 2}（旧装备路径传的是字面量 2；续期路径才读配置），
     * {@code false, false, true}（不显示粒子 / 不显示图标 / 显示在背包界面）。只对 T3 生效。</p>
     *
     * <p>与续期路径的关键区别：旧 {@code applySideEffects} 外面套了
     * {@code if (matchesRestriction(livingEntity))}，也就是<b>装备瞬间这一发要求手持手枪</b>；
     * 而 {@code onPlayerTick} 的续期不看枪种。两者不同，别合并。</p>
     */
    @Override
    public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
        super.onEquip(slotContext, prevStack, stack);
        if (slotContext == null) {
            return;
        }
        LivingEntity entity = slotContext.entity();
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        Profile profile = profileOf(stack);
        if (profile == null || !profile.salvation()) {
            return;
        }
        if (!matchesRestriction(entity)) {
            return;
        }
        entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2 * 60 * 20,
                2, false, false, true));
    }

    /*
     * 抗性提升有两条路径，缺一不可，且**触发条件不同**：
     *   1. 装备瞬间（上面的 onEquip）：要求主手手枪、2400 tick、amp 2 —— 旧 Salvation.applySideEffects
     *      （外层 if (matchesRestriction(livingEntity))）；
     *   2. 续期（curioTick）：不看枪种、每 200 tick 给 2400 tick、amp 读配置 —— 旧 Salvation.onPlayerTick。
     *
     * 这里仍然不覆盖 applySideEffects：父类那套「按 VariantModifier 声明属性」的通道已经覆盖了
     * 属性部分，本类曾在这里加过的「持手枪时额外加抗性」覆盖属于无中生有（会让持枪玩家多拿一次
     * 瞬间 buff），已删除。
     */

    // ================================================================== 减伤（S5 分派用）

    /**
     * 手持手枪、且佩戴者是小玩家时的伤害保留比例（{@code 1.0} = 不减伤，{@code 0.0} = 完全免伤）。
     *
     * <p>旧的 {@code IDamageMitigation} 接口在 xlvb 与 tcclib 里都不存在，折叠后由 S5 的
     * mitigation 分派器统一调用本方法 —— 所以这里是静态纯函数，不实现任何接口。
     * 只有 T3（救世）参与减伤，T1/T2 返回 {@code null}。</p>
     */
    @Nullable
    public static Float retainFactor(LivingEntity wearer, net.minecraft.world.damagesource.DamageSource source,
                                     float amount) {
        if (wearer == null || !(wearer instanceof Player)) {
            return null;
        }
        if (!GunTypeChecker.isHoldingPistol(wearer)) {
            return null;
        }
        ItemStack stack = CurioSearchHelper.findFirstEquippedStack(wearer,
                s -> s.getItem() instanceof SummerBeach);
        if (stack.isEmpty()) {
            return null;
        }
        Profile profile = profileOf(stack);
        if (profile == null || !profile.salvation()) {
            return null;
        }
        return (float) (1.0D - profile.damageReduction().getAsDouble());
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("pistol");
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 →（T3 抗性提升 / 击退免疫 / 减伤%）→ 抗火熔岩免疫 → 绑定提示。
     *
     * <p>旧 T1/T2 只显示虚数抗性与抗火熔岩免疫；T3 多三行。全部走 {@code TooltipBuilder}。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = ImaginaryResistanceHelper.calculateTotalResistance(1, tag);
            ChatFormatting style = profile.tooltipStyle();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            if (profile.salvation()) {
                builder.line(effectLine(MobEffects.DAMAGE_RESISTANCE,
                        profile.resistanceLevel().getAsInt()).withStyle(style));
                builder.line(Component.translatable("item.xlvergilbaubles.salvation.knockback_immunity")
                        .withStyle(style));
                double damageTakenPercent = profile.damageReduction().getAsDouble() * 100.0D;
                builder.line(Component.translatable(profile.tooltipDamageReductionKey(),
                        String.format("%.0f", damageTakenPercent)).withStyle(style));
            }
            builder.line(Component.translatable("tooltip.xlvergilbaubles.fire_lava_immunity")
                    .withStyle(style));
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
