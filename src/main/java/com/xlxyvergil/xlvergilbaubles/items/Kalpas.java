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
import com.xlxyvergil.xlvergilbaubles.capability.XlAdaptationCapability;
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
 * <p><b>行为要点</b>：虚数抗性常驻（原生通道取本件自身抗性，经 {@link XlvbFlameMothResonance#ownImaginaryResistance} 纯读 self）；
 * T2/T3 额外把「本件自身抗性 × 每点生命系数」直接闭合换算成本件原生 MAX_HEALTH 修饰符（四舍五入 4 位），
 * 由现有装备通道管理施加/移除（不写实体 transient、不读玩家总属性）；{@link #removeVariantModifiers} 仅负责注销适应状态；
 * 三档都有「适应性减伤」——本节只提供纯函数入口 {@link #adaptationOf} / {@link #adaptDamageFactor}，
 * 运行时状态（最近挨打的类型、层数、过期刻）住在玩家侧的
 * {@code capability.XlAdaptationCapability} 里，<b>按档位分族</b>
 * ——族 id 就是当前档位的 {@link Profile#variantId()}，三档各自独立
 * ——由 S5 的伤害分派器在受击时写入、节拍分派器做衰减。</p>
 */
public class Kalpas extends XlBoundModItem {

    /**
     * 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。
     *
     * <p>注意：适应状态的族 id <b>不是</b>这里的系列 id，而是每档各自的 {@link Profile#variantId()}。</p>
     */
    public static final String SERIES = "kalpas_3rd";

    private static final String VARIANT_KALPAS = "kalpas";
    private static final String VARIANT_HUAJIE_ZHIYAN = "huajie_zhiyan";
    private static final String VARIANT_AOMIE = "aomie";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundModItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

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

    public Kalpas() {
        super("aomie", "huajie_zhiyan", "kalpas");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "aomie", "huajie_zhiyan", "kalpas");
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
     * T2/T3 由本件自身抗性直接闭合换算的最大生命值（{@link XlvbFlameMothResonance#selfMaxHealthFromResistance}）。
     * 全部作为该物品原生属性修饰符由现有装备通道管理，不写实体 transient、不读玩家总属性。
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
        if (profile.hasHealth()) {
            double health = XlvbFlameMothResonance.selfMaxHealthFromResistance(
                    ownResistance, profile.healthPerResistance().getAsDouble());
            sink.add(Attributes.MAX_HEALTH, AttributeModifier.Operation.ADD_VALUE, health, "max_health");
        }
    }

    /**
     * 卸载/切手时注销三族的适应状态（虚数抗性与最大生命值均为本件原生属性，由现有装备通道自动随装备移除，
     * 不再需要摘除实体 transient 修饰符）。
     *
     * <p>注销这一步是旧行为：{@code Kalpas} / {@code HuajieZhiyan} / {@code AoMie} 的
     * {@code removeModifiers} 里各有一次 {@code XlAdaptationCapability.unregister(ADAPT_ID)}。
     * 不注销的话「卸下 → 20 秒内重戴」会继承旧的层数，等于把「卸下即重新适应」整条规则废掉。</p>
     *
     * <p>三族一起注销是安全的：注销不存在的族是空操作（{@code Map#remove} 语义，见
     * {@link XlAdaptationCapability#unregister}）。不能只注销当前档 —— 卸载钩子只拿到实体、
     * 拿不到「刚才卸的是哪一档」，而三档同属一个物品类，历史上任一族都可能留下残留。</p>
     */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            XlAdaptationCapability.unregister(entity, profile.variantId());
        }
    }

    // ================================================================== 适应性减伤（S5 分派用）

    /**
     * 适应性参数快照，交给 S5 的伤害分派器持有与衰减。
     *
     * @param id          适应状态的能力族 id = 当前档位的 {@link Profile#variantId()}。
     *                    叠层、衰减、读层数、注销都必须用这一份 id
     *                    （旧实现每档一个 {@code ADAPT_ID}，一次只能用当前装配那一档的族）
     * @param adaptFactor 每层减伤比例（配置值）
     * @param decayTicks  记忆保留 tick 数 = {@code decaySeconds × 20}
     * @param maxCount    同一伤害类型最多叠几层（全局 {@code adaptation.maxCount}）
     */
    public record Adaptation(String id, double adaptFactor, int decayTicks, int maxCount) {
    }

    /**
     * 持有者当前的适应性参数；没装配本系列、或主手不是近战武器时返回 {@code null}。
     *
     * <p>旧 {@code Kalpas}/{@code HuajieZhiyan}/{@code AoMie} 在 {@code applySideEffects} 里往
     * capability 注册这份参数（只在装备/效果刷新时注册，换武器后注册状态就陈旧了）；
     * 本工程改成每次受击现取：配置参数来源单一（变体 JSON + 配置），
     * 运行时状态按「当前档位的族 id」存在玩家的适应能力里（{@link Adaptation#id()}），
     * 由分派器每次现读现比 —— 换档就是换族，上一档攒下的层数不会被继承。</p>
     */
    @Nullable
    public static Adaptation adaptationOf(LivingEntity wearer) {
        if (wearer == null) {
            return null;
        }
        ItemStack stack = XlvbModLookup.findFirstEquippedStack(wearer,
                s -> Kalpas.is(s));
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
     * <p>旧饰品适应能力的公式原样搬运：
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
    public List<String> getWeaponTypeRestriction() {
        return List.of("melee");
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 本件实际栈自身虚数抗性 →（T2/T3）由同一自身抗性现算出的实际最大生命值数值 →
     * 适应性说明 → 熟食掉落 → 绑定提示。属性行直接显示数值，不显示换算公式、不读玩家实体或总属性；
     * 数值从当前实际物品栈 stack 经 {@link XlvbFlameMothResonance#ownImaginaryResistance} 与
     * {@code selfMaxHealthFromResistance} 计算（与原生声明同源），不用配置默认值冒充强化件。
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            double ownResistance = XlvbFlameMothResonance.ownImaginaryResistance(stack);
            ChatFormatting style = profile.tooltipStyle();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(ownResistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            if (profile.hasHealth()) {
                double health = XlvbFlameMothResonance.selfMaxHealthFromResistance(
                        ownResistance, profile.healthPerResistance().getAsDouble());
                builder.modifier(health, "%.2f", Attributes.MAX_HEALTH.value().getDescriptionId(), style);
            }
            int adaptPercent = (int) Math.round(profile.adaptFactor().getAsDouble() * 100.0D);
            builder.line(Component.translatable("item.xlvergilbaubles." + profile.variantId() + ".special_adapt",
                    adaptPercent, profile.decaySeconds().getAsInt()).withStyle(style));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.cooked_drops").withStyle(style));
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
