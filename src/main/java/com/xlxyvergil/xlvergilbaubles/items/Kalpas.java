package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.capability.XlAdaptationCapability;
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
 * 神之键「千劫」系列（第三个系列，{@link #SERIES} = {@code kalpas_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Kalpas} / {@code HuajieZhiyan} / {@code AoMie}），
 * 三者的差别只有「配置段名 + 是否按虚数抗性加最大生命值 + 适应系数」，
 * 所以折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：
 * <b>一个物品 id {@code kalpas} + 变体 NBT 才是档位</b>（{@code kalpas} /
 * {@code huajie_zhiyan} / {@code aomie}，分别对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}，RFC 4122 v3）：
 * 本工程不兼容旧存档，唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻（{@code 1.0 + 成长进度}）；T2/T3 额外把
 * 「当前虚数抗性 × 每点换算值」加成到最大生命值（值随抗性成长变化，故
 * {@link #dependsOnOtherAttributes()} 为 {@code true}）；三档都有「适应性减伤」——
 * 本节只提供纯函数入口 {@link #adaptationOf} / {@link #adaptDamageFactor}，
 * 运行时状态（最近挨打的类型、层数、过期刻）住在玩家侧的
 * {@code capability.XlAdaptationCapability} 里，<b>按档位分族</b>
 * ——族 id 就是当前档位的 {@link Profile#variantId()}，三档各自独立
 * ——由 S5 的伤害分派器在受击时写入、节拍分派器做衰减。</p>
 */
public class Kalpas extends XlBoundCurioItem {

    /**
     * 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。
     *
     * <p>注意：适应状态的族 id <b>不是</b>这里的系列 id，而是每档各自的 {@link Profile#variantId()}。</p>
     */
    public static final String SERIES = "kalpas_3rd";

    private static final String VARIANT_KALPAS = "kalpas";
    private static final String VARIANT_HUAJIE_ZHIYAN = "huajie_zhiyan";
    private static final String VARIANT_AOMIE = "aomie";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundCurioItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * <p>用 {@link DoubleSupplier}/{@link IntSupplier} 而不是直接取值：配置值可以在
     * {@code ModConfigEvent} 重载后变化，档案只持有取用入口，每次用到时现读。</p>
     *
     * @param variantId            变体 id（{@code kalpas} / {@code huajie_zhiyan} / {@code aomie}）：
     *                             属性 UUID 的派生源，<b>同时是适应状态的能力族 id</b>。
     *                             旧 {@code Kalpas} / {@code HuajieZhiyan} / {@code AoMie} 各用一个
     *                             {@code ADAPT_ID} 注册，进化换档就是换族（上一档的层数不继承）；
     *                             三档共用一个 id 会让进化白送已攒的层数，卸下时也无从区分该注销哪一族。
     * @param hasHealth            只有 T2/T3 把虚数抗性换算成最大生命值；T1 不声明 MAX_HEALTH
     * @param healthPerResistance  T2/T3 专用：每点虚数抗性换多少最大生命值；T1 恒 0
     */
    private record Profile(String variantId,
                           DoubleSupplier adaptFactor,
                           IntSupplier decaySeconds,
                           boolean hasHealth,
                           DoubleSupplier healthPerResistance,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile KALPAS = new Profile(VARIANT_KALPAS,
            () -> XlvbConfig.KALPAS_ADAPT_FACTOR.get(),
            () -> XlvbConfig.KALPAS_DECAY_SECONDS.get(),
            false,
            () -> 0.0D,
            ChatFormatting.GOLD);

    private static final Profile HUAJIE_ZHIYAN = new Profile(VARIANT_HUAJIE_ZHIYAN,
            () -> XlvbConfig.HUAJIE_ZHIYAN_ADAPT_FACTOR.get(),
            () -> XlvbConfig.HUAJIE_ZHIYAN_DECAY_SECONDS.get(),
            true,
            () -> XlvbConfig.HUAJIE_ZHIYAN_HEALTH_PER_RESISTANCE.get(),
            ChatFormatting.WHITE);

    private static final Profile AOMIE = new Profile(VARIANT_AOMIE,
            () -> XlvbConfig.AOMIE_ADAPT_FACTOR.get(),
            () -> XlvbConfig.AOMIE_DECAY_SECONDS.get(),
            true,
            () -> XlvbConfig.AOMIE_HEALTH_PER_RESISTANCE.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(KALPAS, HUAJIE_ZHIYAN, AOMIE);

    public Kalpas(Properties properties) {
        super(properties, "aomie", "huajie_zhiyan", "kalpas");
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
     * 声明虚数抗性，以及 T2/T3 的最大生命值。真正写入由父类 {@code applyDeclaredEffects} 完成。
     *
     * <p>最大生命值 = {@code round(当前虚数抗性 × 每点换算值, 4 位小数)}，旧 {@code AoMie} /
     * {@code HuajieZhiyan} 的算法原样搬运：先施加抗性再读实体属性值，读到的就是含本次抗性的总值。
     * 这里没有条件性属性（T1 干脆不声明 MAX_HEALTH，它的 UUID 从头到尾不存在），
     * 因此不需要补 0.0。</p>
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
        Profile profile = xlProfileOf(stack);
        if (profile == null || entity == null || !profile.hasHealth()) {
            return;
        }
        // 最大生命值按实体当前总抗性（含其它来源）实时换算，属于动态派生，仍走功能通道。
        double totalResistance = entity.getAttributeValue(XlAttributes.imaginaryDamageResistance());
        double health = Math.round(totalResistance * profile.healthPerResistance().getAsDouble() * 10000.0D)
                / 10000.0D;
        AttributeHelper.applyModifier(entity, Attributes.MAX_HEALTH, health,
                uuidFor(profile.variantId(), Attributes.MAX_HEALTH), nameOf(profile, "max_health"),
                AttributeModifier.Operation.ADD_VALUE);
    }

    /**
     * 卸载：三档虚数抗性全摘，T2/T3 的最大生命值一并摘掉，<b>并注销三族的适应状态</b>。
     *
     * <p>注销这一步是旧行为：{@code Kalpas} / {@code HuajieZhiyan} / {@code AoMie} 的
     * {@code removeModifiers} 里各有一次 {@code CurioAdaptationCapability.unregister(ADAPT_ID)}。
     * 不注销的话「卸下 → 20 秒内重戴」会继承旧的层数，等于把「卸下即重新适应」整条规则废掉。</p>
     *
     * <p>三族一起注销是安全的：注销不存在的族是空操作（{@code Map#remove} 语义，见
     * {@link XlAdaptationCapability#unregister}）。不能只注销当前档 —— 卸载钩子只拿到实体、
     * 拿不到「刚才卸的是哪一档」，而三档同属一个物品类，历史上任一族都可能留下残留。</p>
     */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
            if (profile.hasHealth()) {
                AttributeHelper.removeModifier(entity, Attributes.MAX_HEALTH,
                        uuidFor(profile.variantId(), Attributes.MAX_HEALTH));
            }
            XlAdaptationCapability.unregister(entity, profile.variantId());
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 适应性减伤（S5 分派用）

    /**
     * 适应性参数快照，交给 S5 的伤害分派器持有与衰减。
     *
     * @param id          适应状态的能力族 id = 当前档位的 {@link Profile#variantId()}。
     *                    叠层、衰减、读层数、注销都必须用这一份 id
     *                    （旧实现每档一个 {@code ADAPT_ID}，一次只能用当前佩戴那一档的族）
     * @param adaptFactor 每层减伤比例（配置值）
     * @param decayTicks  记忆保留 tick 数 = {@code decaySeconds × 20}
     * @param maxCount    同一伤害类型最多叠几层（全局 {@code adaptation.maxCount}）
     */
    public record Adaptation(String id, double adaptFactor, int decayTicks, int maxCount) {
    }

    /**
     * 佩戴者当前的适应性参数；没佩戴本系列、或主手不是近战武器时返回 {@code null}。
     *
     * <p>旧 {@code Kalpas}/{@code HuajieZhiyan}/{@code AoMie} 在 {@code applySideEffects} 里往
     * capability 注册这份参数（只在装备/效果刷新时注册，换武器后注册状态就陈旧了）；
     * 本工程改成每次受击现取：配置参数来源单一（变体 JSON + 配置），
     * 运行时状态按「当前档位的族 id」存在玩家的适应能力里（{@link Adaptation#id()}），
     * 由分派器每次现读现比 —— 换档就是换族，上一档攒下的层数不会被继承。</p>
     */
    @Nullable
    public static Adaptation adaptationOf(LivingEntity wearer) {
        if (wearer == null || !GunTypeChecker.isHoldingMeleeWeapon(wearer)) {
            return null;
        }
        ItemStack stack = XlvbModLookup.findFirstEquippedStack(wearer,
                s -> s.getItem() instanceof Kalpas);
        if (stack.isEmpty()) {
            return null;
        }
        Profile profile = xlProfileOf(stack);
        if (profile == null) {
            return null;
        }
        return new Adaptation(profile.variantId(),
                profile.adaptFactor().getAsDouble(),
                profile.decaySeconds().getAsInt() * 20,
                XlvbConfig.ADAPTATION_MAX_COUNT.get());
    }

    /**
     * 已叠 {@code stackCount} 层时的伤害保留比例（{@code 1.0} = 不减伤）。
     *
     * <p>旧 {@code CurioAdaptationCapability} 的公式原样搬运：
     * {@code factor = pow(1 - adaptFactor, count - 1)}；第一层不生效，即「第一次挨打只是记住类型，
     * 从第二次开始才减伤」。层数 ≤ 1 时恒为 1.0。</p>
     */
    public static float adaptDamageFactor(int stackCount, double adaptFactor) {
        if (stackCount <= 1) {
            return 1.0F;
        }
        return (float) Math.pow(1.0D - adaptFactor, stackCount - 1);
    }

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
     * tooltip：空行 → 虚数抗性 →（T2/T3）最大生命值 → 适应性说明 → 熟食掉落 →
     * （T2/T3）受虚数抗性影响 → 绑定提示。
     *
     * <p>最大生命值行与旧实现一样按「佩戴者当前虚数抗性」现算：客户端用
     * {@code LibClientTooltip.resolveWearer} 找佩戴者，找不到（物品在背包里未佩戴）
     * 就退回「本饰品自身的抗性 = 1 + 成长进度」。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double ownResistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
            ChatFormatting style = profile.tooltipStyle();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(ownResistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            if (profile.hasHealth()) {
                LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                double totalResistance = wearer == null
                        ? ownResistance
                        : wearer.getAttributeValue(XlAttributes.imaginaryDamageResistance());
                double health = Math.round(totalResistance
                        * profile.healthPerResistance().getAsDouble() * 100.0D) / 100.0D;
                builder.modifier(health, "%.1f", Attributes.MAX_HEALTH.value().getDescriptionId(), style);
            }
            int adaptPercent = (int) Math.round(profile.adaptFactor().getAsDouble() * 100.0D);
            builder.line(Component.translatable("item.xlvergilbaubles." + profile.variantId() + ".special_adapt",
                    adaptPercent, profile.decaySeconds().getAsInt()).withStyle(style));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.cooked_drops").withStyle(style));
            if (profile.hasHealth()) {
                builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
