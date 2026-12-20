package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.api.items.IFluidWalk;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.util.MobEffectPoolHelper;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.tags.FluidTags;

/**
 * 神之键「阿波尼亚」系列（第三个系列，{@link #SERIES} = {@code aponia_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Aponia} / {@code Jielv} / {@code ShenzuiZhijian}），
 * 三者逐行同构 —— 差别只有「配置段名 + 一条修饰符 UUID + tooltip 文本」，
 * 所以折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：
 * <b>一个物品 id {@code aponia} + 变体 NBT 才是档位</b>（{@code aponia} / {@code shenzui_zhijian} /
 * {@code jielv}，按变体 JSON 的 {@code tier} 字段分别对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}，RFC 4122 v3）：
 * 本工程不兼容旧存档，唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」。
 * 每档只有一条虚数抗性，卸载时按系列整体回收。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻（{@code 1.0 + 成长进度}）；手持霰弹枪时可在水面行走
 * （{@link IFluidWalk}）；枪击命中后按配置几率给目标挂若干随机负面效果 ——
 * 旧实现是 {@code @SubscribeEvent} 静态监听器，这里抽成静态入口
 * {@link #applyDebuffsOnGunHit}，由 S5 的枪击命中分派器调用，本类<b>不加任何静态监听器</b>。</p>
 */
public class Aponia extends XlBoundCurioItem implements IFluidWalk {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "aponia_3rd";

    private static final String VARIANT_APONIA = "aponia";
    private static final String VARIANT_SHENZUI_ZHIJIAN = "shenzui_zhijian";
    private static final String VARIANT_JIELV = "jielv";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundCurioItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * <p>用 {@link DoubleSupplier}/{@link IntSupplier} 而不是直接取值：配置值可以在
     * {@code ModConfigEvent} 重载后变化，档案只持有取用入口，每次用到时现读。</p>
     *
     * @param debuffChance          枪击命中后触发负面效果的几率
     * @param debuffDurationSeconds 负面效果持续秒数（下发时 ×20 转 tick）
     * @param debuffCount           一次触发施加几个随机负面效果
     */
    private record Profile(String variantId,
                           DoubleSupplier debuffChance,
                           IntSupplier debuffDurationSeconds,
                           IntSupplier debuffCount,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile APONIA = new Profile(VARIANT_APONIA,
            () -> XlvbConfig.APONIA_DEBUFF_CHANCE.get(),
            () -> XlvbConfig.APONIA_DEBUFF_DURATION_SECONDS.get(),
            () -> XlvbConfig.APONIA_DEBUFF_COUNT.get(),
            ChatFormatting.GOLD);

    private static final Profile SHENZUI_ZHIJIAN = new Profile(VARIANT_SHENZUI_ZHIJIAN,
            () -> XlvbConfig.SHENZUI_ZHIJIAN_DEBUFF_CHANCE.get(),
            () -> XlvbConfig.SHENZUI_ZHIJIAN_DEBUFF_DURATION_SECONDS.get(),
            () -> XlvbConfig.SHENZUI_ZHIJIAN_DEBUFF_COUNT.get(),
            ChatFormatting.WHITE);

    private static final Profile JIELV = new Profile(VARIANT_JIELV,
            () -> XlvbConfig.JIELV_DEBUFF_CHANCE.get(),
            () -> XlvbConfig.JIELV_DEBUFF_DURATION_SECONDS.get(),
            () -> XlvbConfig.JIELV_DEBUFF_COUNT.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(APONIA, SHENZUI_ZHIJIAN, JIELV);

    public Aponia(Properties properties) {
        super(properties, "aponia", "jielv", "shenzui_zhijian");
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
     * 声明虚数抗性。真正写入由父类 {@code applyDeclaredEffects} 统一完成。
     *
     * <p>三档都只有这一条属性，且不依赖武器类型，所以没有「条件性属性」需要补 0.0；
     * 但若后续给某档加条件属性，必须在中性状态下声明 0.0 —— 父类只增改、从不删除。</p>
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
    }

    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 虚数抗性已交给 tcclib 原生常驻属性通道；本宿主无其它常驻属性。
    }

    /** 卸载：三个变体的虚数抗性 UUID 全摘（多摘不存在的 UUID 是空操作）。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 流体行走

    /**
     * 水面行走：旧 {@code Aponia.canStandOnFluid} 原样搬运（三档都是水，不走岩浆）。
     *
     * <p>{@link IFluidWalk} 由 {@code mixin.FluidWalkMixin} 在两处调用（{@code canStandOnFluid} 与
     * {@code tickFluidWalk}），装备后即时生效；本类只声明规则。</p>
     */
    @Override
    public boolean canStandOnFluid(LivingEntity wearer, FluidState state) {
        return state.is(FluidTags.WATER);
    }

    // ================================================================== 枪击命中负面效果（S5 分派用）

    /**
     * 枪击命中后按几率施加随机负面效果，返回<b>实际施加的个数</b>（0 = 没触发/没佩戴）。
     *
     * <p>旧的 {@code EntityHurtByGunEvent.Post} 静态监听器已折叠成这个纯静态入口，
     * 由 S5 的枪击命中分派器在服务端调用。判定顺序与旧实现逐条一致：</p>
     * <ol>
     *   <li>攻击者身上戴着本系列任一档；</li>
     *   <li>攻击者主手是霰弹枪（{@code matchesRestriction} 的静态复刻）；</li>
     *   <li>{@code random.nextDouble() < debuffChance}；</li>
     *   <li>循环 {@code debuffCount} 次：取一个随机有害效果，时长 {@code debuffDurationSeconds × 20}。</li>
     * </ol>
     */
    public static int applyDebuffsOnGunHit(LivingEntity attacker, LivingEntity target, RandomSource random) {
        if (attacker == null || target == null || random == null) {
            return 0;
        }
        if (!GunTypeChecker.isHoldingConfiguredGunTypes(attacker, List.of("shotgun"))) {
            return 0;
        }
        ItemStack stack = XlvbModLookup.findFirstEquippedStack(attacker,
                s -> s.getItem() instanceof Aponia);
        if (stack.isEmpty()) {
            return 0;
        }
        Profile profile = xlProfileOf(stack);
        if (profile == null) {
            return 0;
        }
        if (random.nextDouble() >= profile.debuffChance().getAsDouble()) {
            return 0;
        }
        int durationTicks = profile.debuffDurationSeconds().getAsInt() * 20;
        int count = profile.debuffCount().getAsInt();
        int applied = 0;
        for (int i = 0; i < count; i++) {
            MobEffect effect = MobEffectPoolHelper.randomHarmful(random);
            if (effect == null) {
                break;
            }
            MobEffectPoolHelper.applyEffect(target, effect, durationTicks, 0, attacker);
            applied++;
        }
        return applied;
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("shotgun");
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 负面效果说明 → 水上行走 → 绑定提示。
     *
     * <p>百分比/数值行的前缀由 {@code TooltipBuilder} 统一格式化。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
            ChatFormatting style = profile.tooltipStyle();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            builder.line(Component.translatable("item.xlvergilbaubles." + profile.variantId() + ".curio_effect",
                    profile.debuffCount().getAsInt()).withStyle(style));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.water_walk")
                    .withStyle(ChatFormatting.AQUA));
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
