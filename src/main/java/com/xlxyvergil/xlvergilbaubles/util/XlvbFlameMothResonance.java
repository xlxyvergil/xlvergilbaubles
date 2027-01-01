package com.xlxyvergil.xlvergilbaubles.util;

import java.util.List;
import java.util.OptionalDouble;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.items.Griseo;
import com.xlxyvergil.xlvergilbaubles.items.Hua;
import com.xlxyvergil.xlvergilbaubles.items.Kalpas;
import com.xlxyvergil.xlvergilbaubles.weapon.XlvbModInstallRules;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

/**
 * 逐火之蛾系列基础虚数抗性与神之键共鸣加伤的共用入口。
 *
 * <p>每个逐火之蛾系列（{@link Series}）有一份独立的虚数抗性配置：系列内三档共用同一配置值，
 * 该系列宿主在自身属性输出里声明这份抗性，宿主自身 tooltip 也从同一配置读取。各系列默认值以
 * {@link XlvbConfig} 中的用户确认值为准，配置重载后各处同步读取新值。真我使用自己既有的
 * {@code zhen_wo.imaginaryResistance}，不在本表内。</p>
 *
 * <p>神之键的附加虚数/魔法伤害不直接读配置：它通过 XLVLib 的
 * {@link WeaponModItem#collectModifiersFor} 对<b>主手武器上实际安装的</b>同组逐火之蛾 ItemStack
 * 现场执行该件自己的属性声明，只收集其对虚数抗性属性的修饰符并换算为数值；没有安装同组件就没有值、
 * 效果不生效。未来逐火之蛾宿主把单件改装件的物品数据增量写进自己的声明输出时，这里会自动跟随，
 * 不需要在这里映射配置或建立第二套数值来源；结果不缓存，也不读取玩家实体属性总值。</p>
 *
 * <p>伤害沿用既有比例 {@code 基数 × (R ÷ 100) × 系数}，即 {@code 基数 × 百分比点数 ÷ 100}。
 * {@code damagePercent} 返回的就是 {@code R × 系数} 这个百分比点数（例如 R=1、系数=1 时为 1，
 * 即基数伤害的 1%）。</p>
 */
public final class XlvbFlameMothResonance {

    /** 12 个逐火之蛾系列的独立虚数抗性配置来源；真我另有既有配置，不在此枚举。 */
    public enum Series {
        XIORA("xiora.imaginaryResistance", XlvbConfig.XIORA_IMAGINARY_RESISTANCE::get),
        MEBIUS("mebius.imaginaryResistance", XlvbConfig.MEBIUS_IMAGINARY_RESISTANCE::get),
        EDEN("eden.imaginaryResistance", XlvbConfig.EDEN_IMAGINARY_RESISTANCE::get),
        SUMMER_BEACH("summer_beach.imaginaryResistance", XlvbConfig.SUMMER_BEACH_IMAGINARY_RESISTANCE::get),
        GRISEO("griseo.imaginaryResistance", XlvbConfig.GRISEO_IMAGINARY_RESISTANCE::get),
        SU("su.imaginaryResistance", XlvbConfig.SU_IMAGINARY_RESISTANCE::get),
        VILL_V("vill_v.imaginaryResistance", XlvbConfig.VILL_V_IMAGINARY_RESISTANCE::get),
        HUA("hua.imaginaryResistance", XlvbConfig.HUA_IMAGINARY_RESISTANCE::get),
        KOSMA("kosma.imaginaryResistance", XlvbConfig.KOSMA_IMAGINARY_RESISTANCE::get),
        KALPAS("kalpas.imaginaryResistance", XlvbConfig.KALPAS_IMAGINARY_RESISTANCE::get),
        APONIA("aponia.imaginaryResistance", XlvbConfig.APONIA_IMAGINARY_RESISTANCE::get),
        PADO_PHILIPIS("pado_philipis.imaginaryResistance", XlvbConfig.PADO_PHILIPIS_IMAGINARY_RESISTANCE::get);

        private final String configPath;
        private final DoubleSupplier serverValue;

        Series(String configPath, DoubleSupplier serverValue) {
            this.configPath = configPath;
            this.serverValue = serverValue;
        }

        /** 逐火之蛾宿主自身属性输出/事件结算读取的权威配置值；配置热重载后自动更新。 */
        public double serverValue() {
            return serverValue.getAsDouble();
        }

        /** 逐火之蛾宿主自身 tooltip 读取：优先服务端同步下来的视图，未同步时回落本地配置。 */
        public double tooltipValue() {
            return XlvbSyncedConfig.getDouble(configPath, serverValue());
        }
    }

    private XlvbFlameMothResonance() {
    }

    /**
     * 「本件自身抗性值」纯函数：仅从实际改装件栈 self 读取其自身声明的虚数抗性基线，不调用
     * {@link WeaponModItem#collectModifiersFor}、不读实体/世界，因此可在宿主自己的
     * {@code collectNativeModifiers} 内安全调用，绝不会递归。该函数是 Griseo/Hua/Kalpas 自身抗性声明与
     * 自身派生换算的唯一来源；未来单件强化在此从 self 的已定义数据读取扩展，不要另造未定义 NBT。
     * 当前没有单件强化字段，返回对应系列配置声明基线；非目标宿主返回 0。
     */
    public static double ownImaginaryResistance(@Nullable ItemStack self) {
        if (self == null || self.isEmpty()) {
            return 0.0D;
        }
        if (Griseo.is(self)) {
            return Series.GRISEO.serverValue();
        }
        if (Hua.is(self)) {
            return Series.HUA.serverValue();
        }
        if (Kalpas.is(self)) {
            return Series.KALPAS.serverValue();
        }
        return 0.0D;
    }

    /** 自身闭合换算：本件自身抗性按每点系数向下取整为幸运点数（Griseo T3 原生声明与 Tooltip 共用纯函数）。 */
    public static double selfLuckFromResistance(double ownResistance, double luckPerResistance) {
        return (int) Math.floor(ownResistance * luckPerResistance);
    }

    /** 自身闭合换算：本件自身抗性（负值按 0）按每点总乘比例换算护甲/护甲韧性比例（Hua T3 原生声明与 Tooltip 共用纯函数）。 */
    public static double selfArmorRatioFromResistance(double ownResistance, double armorRatioPerResistance) {
        return Math.max(0.0D, ownResistance) * armorRatioPerResistance;
    }

    /** 自身闭合换算：本件自身抗性按每点生命系数换算最大生命值，四舍五入到 4 位（Kalpas T2/T3 原生声明与 Tooltip 共用纯函数）。 */
    public static double selfMaxHealthFromResistance(double ownResistance, double healthPerResistance) {
        return Math.round(ownResistance * healthPerResistance * 10000.0D) / 10000.0D;
    }

    /**
     * 只对主手武器上实际安装的同组逐火之蛾 ItemStack 现场收集其声明的虚数抗性数值。
     *
     * <p>{@code divineKeyType} 与 {@code flameMothType} 都是<b>行为类型</b>（{@code XlBoundModItem} 的
     * 子类，如 {@code Imer.class}），<b>不是物品类</b>：已安装件的 {@code getItem()} 恒为通用载体，身份由
     * 变体 id 对应的行为对象承载，因此两处筛选都走 {@link XlvbModLookup#hasBehavior}；命中的安装件再由
     * 载体 {@code WeaponModItem} 读取其自身声明的属性修饰符。</p>
     *
     * @param bearer        持有主手武器的生物
     * @param divineKeyType 神之键行为类型（不是物品类）
     * @param flameMothType 逐火之蛾行为类型（不是物品类）
     * @return 未安装同组逐火之蛾（或声明无效）时为空；安装了则给出该件声明输出的抗性点数
     *         （属性基础默认值为 0，按其声明的 ADD_VALUE / ADD_MULTIPLIED_BASE / ADD_MULTIPLIED_TOTAL
     *         修饰符合成）。不读玩家实体属性总值，不缓存。
     */
    public static OptionalDouble installedHostResistance(@Nullable LivingEntity bearer,
                                                         @Nullable Class<?> divineKeyType,
                                                         @Nullable Class<?> flameMothType) {
        if (bearer == null || divineKeyType == null || flameMothType == null) {
            return OptionalDouble.empty();
        }
        ItemStack weapon = bearer.getMainHandItem();
        if (weapon.isEmpty()) {
            return OptionalDouble.empty();
        }
        List<InstalledWeaponMod> installed = InstalledWeaponMods.installedOn(weapon);
        if (installed.isEmpty()) {
            return OptionalDouble.empty();
        }
        int group = 0;
        for (InstalledWeaponMod candidate : installed) {
            ItemStack stack = candidate.stack();
            if (!XlvbModLookup.hasBehavior(stack, divineKeyType)) {
                continue;
            }
            group = XlvbModInstallRules.groupOf(stack);
            if (group != 0) {
                break;
            }
        }
        if (group == 0) {
            return OptionalDouble.empty();
        }
        ModifierContext context = new ModifierContext(installed);
        boolean foundHost = false;
        double additive = 0.0D;
        double multipliedBase = 1.0D;
        double multipliedTotal = 1.0D;
        for (InstalledWeaponMod installedMod : installed) {
            ItemStack hostStack = installedMod.stack();
            if (!XlvbModLookup.hasBehavior(hostStack, flameMothType)
                    || !(hostStack.getItem() instanceof WeaponModItem hostItem)
                    || XlvbModInstallRules.groupOf(hostStack) != group) {
                continue;
            }
            ItemVariantDefinition definition = WeaponModItem.definitionOf(hostStack);
            WeaponModProfile profile = hostItem.profileOf(hostStack);
            if (definition == null || profile == null) {
                continue;
            }
            foundHost = true;
            // [0]=ADD_VALUE 合计，[1]=ADD_MULTIPLIED_BASE 合计，[2]=ADD_MULTIPLIED_TOTAL 连乘
            double[] collected = {0.0D, 0.0D, 1.0D};
            hostItem.collectModifiersFor(hostStack, definition, profile, context, (attribute, operation, amount, key) -> {
                // 1.21.1 的 ModifierSink 与 XlAttributes.imaginaryDamageResistance() 都以 Holder<Attribute> 表示属性。
                if (!XlAttributes.imaginaryDamageResistance().equals(attribute) || !Double.isFinite(amount)) {
                    return;
                }
                if (operation == AttributeModifier.Operation.ADD_VALUE) {
                    collected[0] += amount;
                } else if (operation == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
                    collected[1] += amount;
                } else if (operation == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                    collected[2] *= 1.0D + amount;
                }
            });
            additive += collected[0];
            multipliedBase += collected[1];
            multipliedTotal *= collected[2];
        }
        if (!foundHost) {
            return OptionalDouble.empty();
        }
        // 该属性自身基础默认值为 0：总值 = (0 + ADD_VALUE) × (1 + ADD_MULTIPLIED_BASE) × ∏(1 + ADD_MULTIPLIED_TOTAL)
        return OptionalDouble.of(additive * multipliedBase * multipliedTotal);
    }

    /**
     * 直接从给定逐火之蛾改装件栈自身声明的属性里读取其虚数抗性点数（权威物品读取，不读配置默认值、不读玩家实体属性）。
     * 用于 tooltip 在确实取得同武器实际安装的配对件时计算准确数值；栈无效/不是改装件/声明为空时返回 empty。
     */
    public static OptionalDouble declaredHostResistance(@Nullable ItemStack hostStack) {
        if (hostStack == null || hostStack.isEmpty() || !(hostStack.getItem() instanceof WeaponModItem hostItem)) {
            return OptionalDouble.empty();
        }
        ItemVariantDefinition definition = WeaponModItem.definitionOf(hostStack);
        WeaponModProfile profile = hostItem.profileOf(hostStack);
        if (definition == null || profile == null) {
            return OptionalDouble.empty();
        }
        ModifierContext context = new ModifierContext(List.of());
        // [0]=ADD_VALUE 合计，[1]=ADD_MULTIPLIED_BASE 合计，[2]=ADD_MULTIPLIED_TOTAL 连乘
        double[] collected = {0.0D, 0.0D, 1.0D};
        hostItem.collectModifiersFor(hostStack, definition, profile, context, (attribute, operation, amount, key) -> {
            // 1.21.1 的 ModifierSink 与 XlAttributes.imaginaryDamageResistance() 都以 Holder<Attribute> 表示属性。
            if (!XlAttributes.imaginaryDamageResistance().equals(attribute) || !Double.isFinite(amount)) {
                return;
            }
            if (operation == AttributeModifier.Operation.ADD_VALUE) {
                collected[0] += amount;
            } else if (operation == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
                collected[1] += amount;
            } else if (operation == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                collected[2] *= 1.0D + amount;
            }
        });
        // 该属性自身基础默认值为 0：总值 = (0 + ADD_VALUE) × (1 + ADD_MULTIPLIED_BASE) × ∏(1 + ADD_MULTIPLIED_TOTAL)
        return OptionalDouble.of(collected[0] * (1.0D + collected[1]) * collected[2]);
    }

    /**
     * tooltip 专用：只有客户端当前持有者主手武器确实安装了与本神之键配对的实际同组逐火之蛾改装件时，
     * 才从该实际安装件自身声明读数（{@link #declaredHostResistance(ItemStack)}，支持未来单件成长）；
     * 独立物品栏/未持有对应武器/无实际配对件时返回 empty；调用方可用 {@link #tooltipHostResistance} 回退到系列配置值。
     *
     * <p>{@code flameMothType} 为逐火之蛾<b>行为类型</b>（不是物品类），配对查找由
     * {@link XlvbSyncedConfig} 按行为类型完成，返回的仍是实际安装件栈。</p>
     */
    public static OptionalDouble tooltipInstalledHostResistance(@Nullable ItemStack tooltipStack,
                                                                @Nullable Class<?> flameMothType) {
        if (tooltipStack == null || tooltipStack.isEmpty() || flameMothType == null) {
            return OptionalDouble.empty();
        }
        ItemStack hostStack = XlvbSyncedConfig.resolveInstalledPairForTooltip(tooltipStack, flameMothType);
        if (hostStack.isEmpty()) {
            return OptionalDouble.empty();
        }
        return declaredHostResistance(hostStack);
    }

    /**
     * tooltip 显示用的虚数抗性：已解析到同武器实际安装的对应逐火之蛾件时，读该件自身声明的抗性（支持未来单件成长）；
     * 独立查看、尚未搭配或未持有对应武器时，回退到该系列的当前配置值作为默认预览（客户端优先读服务端同步配置，
     * 未同步时回落本地配置）。
     * {@code flameMothType} 为逐火之蛾行为类型（不是物品类）。
     */
    public static double tooltipHostResistance(@Nullable ItemStack tooltipStack,
                                               @Nullable Class<?> flameMothType,
                                               @Nullable Series defaultSeries) {
        OptionalDouble installed = tooltipInstalledHostResistance(tooltipStack, flameMothType);
        if (installed.isPresent()) {
            return installed.getAsDouble();
        }
        return defaultSeries == null ? 0.0D : defaultSeries.tooltipValue();
    }

    /**
     * 实际安装了同组逐火之蛾时，返回附加伤害占本次基数的固定百分比点数；未安装时为空。
     * 百分比点数 = 实际安装件声明的虚数抗性 R × 神之键自身配置系数；{@code 1.0} 表示 {@code 1%}，
     * 实际伤害 = {@code 基数 × 本值 ÷ 100}。
     *
     * <p>{@code divineKeyType} 与 {@code flameMothType} 均为行为类型（神之键 / 逐火之蛾），不是物品类；
     * 语义同 {@link #installedHostResistance}。</p>
     */
    public static OptionalDouble installedHostDamagePercent(@Nullable LivingEntity bearer,
                                                            @Nullable Class<?> divineKeyType,
                                                            @Nullable Class<?> flameMothType,
                                                            double divineKeyCoefficient) {
        OptionalDouble resistance = installedHostResistance(bearer, divineKeyType, flameMothType);
        if (!resistance.isPresent()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(damagePercent(resistance.getAsDouble(), divineKeyCoefficient));
    }

    /**
     * 附加伤害占本次基数的百分比点数：既有公式 {@code 基数 × (R ÷ 100) × 系数} 的
     * {@code R × 系数} 部分，{@code 1.0} 表示 {@code 1%}。实际伤害 = {@code 基数 × 本值 ÷ 100}。
     */
    public static double damagePercent(double flameMothResistance, double divineKeyCoefficient) {
        return flameMothResistance * divineKeyCoefficient;
    }
}
