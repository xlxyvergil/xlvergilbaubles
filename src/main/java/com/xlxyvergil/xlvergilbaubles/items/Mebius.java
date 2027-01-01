package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMods;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;
import com.xlxyvergil.xlvergilbaubles.event.XlvbRefreshEvents;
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
 * 神之键「梅比乌斯」系列（第六个系列，{@link #SERIES} = {@code mebius_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Mebius} / {@code ShijieZhiShe} / {@code Wuxian}），
 * 三者逐行同构 —— 差别只有「配置段名 + 每种类型的加成比例 + tooltip 颜色」，
 * 折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：{@code mebius} /
 * {@code shijie_zhi_she} / {@code wuxian}，按变体 JSON 的 {@code tier} 字段分别对应 T1 / T2 / T3。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻；<b>每击杀过一种新实体类型</b>就往物品 NBT 里记一笔
 * （{@code tcc_kill_count_<实体 id>}），记录数 × 单类型比例 = 全属性乘算加成（狙击限制下生效，
 * 不持狙击时清零）。旧实现靠 {@code LivingDeathEvent} 静态监听器记账，本轮折叠成静态入口
 * {@link #recordKill}，由 S5 的分派器在击杀结算时调用，<b>本类不加任何静态监听器</b>。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}）：虚数抗性按「变体 + 属性」派生；
 * 全属性加成实际是「同一 UUID 复制到每个属性上」，用代表属性 {@code max_health} 做盐派生一次即可，
 * 三档互不相同。旧实现的 {@code UUID.fromString} 字面量（旧 {@code Mebius.java:33-34}）不再出现。</p>
 */
public class Mebius extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "mebius_3rd";

    /** 击杀记录键前缀（沿用旧键名，语义不变：值 = 实体 id 字符串）。 */
    public static final String KILL_KEY_PREFIX = "tcc_kill_count_";

    private static final String VARIANT_MEBIUS = "mebius";
    private static final String VARIANT_SHIJIE_ZHI_SHE = "shijie_zhi_she";
    private static final String VARIANT_WUXIAN = "wuxian";

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param perTypeBonus 每多一种击杀类型的全属性乘算加成比例
     * @param recordLimit  可记录的实体类型上限（NBT 键数量上限）
     */
    private record Profile(String variantId,
                           DoubleSupplier perTypeBonus,
                           IntSupplier recordLimit,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile MEBIUS = new Profile(VARIANT_MEBIUS,
            () -> XlvbConfig.MEBIUS_PER_TYPE_BONUS.get(),
            () -> XlvbConfig.MEBIUS_KILL_TYPE_RECORD_LIMIT.get(),
            ChatFormatting.GOLD);

    private static final Profile SHIJIE_ZHI_SHE = new Profile(VARIANT_SHIJIE_ZHI_SHE,
            () -> XlvbConfig.SHIJIE_ZHI_SHE_PER_TYPE_BONUS.get(),
            () -> XlvbConfig.SHIJIE_ZHI_SHE_KILL_TYPE_RECORD_LIMIT.get(),
            ChatFormatting.WHITE);

    private static final Profile WUXIAN = new Profile(VARIANT_WUXIAN,
            () -> XlvbConfig.WUXIAN_PER_TYPE_BONUS.get(),
            () -> XlvbConfig.WUXIAN_KILL_TYPE_RECORD_LIMIT.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(MEBIUS, SHIJIE_ZHI_SHE, WUXIAN);

    public Mebius() {
        super("mebius", "shijie_zhi_she", "wuxian");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "mebius", "shijie_zhi_she", "wuxian");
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

    /** 已记录的不同实体类型数量（旧实现遍历全部键、按前缀计数）。 */
    public static int countKilledTypes(ItemStack stack) {
        return countIn(ItemNbtHelper.getTag(stack));
    }

    /** 在给定标签上按前缀计数（写事务内部也用它，避免读到副本外的旧值）。 */
    private static int countIn(CompoundTag tag) {
        int count = 0;
        for (String key : tag.getAllKeys()) {
            if (key.startsWith(KILL_KEY_PREFIX)) {
                count++;
            }
        }
        return count;
    }

    // ================================================================== 原生属性（xlvlib 统一施加与展示）

    /**
     * 虚数抗性常驻值取本系列独立配置（{@link XlvbFlameMothResonance.Series#MEBIUS}）；
     * 全属性成长是独立功能：击杀类型计数存改装件自身 NBT，每次收集物品属性时按计数现算，
     * 所有非黑名单属性经 XLVLib 原生通道输出（ADD_MULTIPLIED_BASE 对应旧 MULTIPLY_BASE），
     * 面板与实际持有加成同源。
     */
    @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(self);
        sink.add(XlAttributes.imaginaryDamageResistance(), AttributeModifier.Operation.ADD_VALUE,
                XlvbFlameMothResonance.Series.MEBIUS.serverValue(), "imaginary_resistance");
        double bonus = countIn(tag) * profile.perTypeBonus().getAsDouble();
        if (bonus == 0.0D || !Double.isFinite(bonus)) {
            return;
        }
        for (var entry : net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.entrySet()) {
            net.minecraft.world.entity.ai.attributes.Attribute attribute = entry.getValue();
            if (com.xlxyvergil.xlvlib.util.LibAttributeBonus.isBlacklisted(attribute)) {
                continue;
            }
            var holder = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getHolder(entry.getKey());
            if (holder.isPresent()) {
                sink.add(holder.get(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE, bonus,
                        "all_attributes/" + entry.getKey().location());
            }
        }
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("sniper");
    }

    // ================================================================== 击杀记账（S5 分派用）

    /**
     * 记一次击杀，返回<b>是否记入了新的实体类型</b>（false = 没装配 / 门槛不满足 / 类型已记过 / 已达上限）。
     *
     * <p>旧的 {@code LivingDeathEvent} 静态监听器已折叠成这个纯静态入口，由 S5 在击杀结算时调用。
     * 判定顺序与旧 {@code Mebius.onLivingDeath}（113-152 行）逐条一致：</p>
     * <ol>
     *   <li>被杀实体在服务端（客户端不记账）；</li>
     *   <li>直接击杀者本人（玩家或女仆等生物）是实际记账对象，不解析主人；</li>
     *   <li>击杀者主手武器安装了本系列某一档，且该武器符合狙击枪限制；</li>
     *   <li>被杀实体有注册 id，且当前记录数未达上限；</li>
     *   <li>键不存在才写入 —— 记过一次的类型不会重复触发属性刷新。</li>
     * </ol>
     */
    public static boolean recordKill(LivingEntity killer, LivingEntity killed) {
        if (killer == null || killed == null || killed.level().isClientSide()) {
            return false;
        }
        InstalledWeaponMod installed = null;
        for (InstalledWeaponMod candidate : InstalledWeaponMods.installedOn(killer.getMainHandItem())) {
            if (Mebius.is(candidate.stack())) {
                installed = candidate;
                break;
            }
        }
        if (installed == null) {
            return false;
        }
        ItemStack stack = installed.stack();
        Mebius item = (Mebius) XlvbModLookup.behaviorOf(stack);
        Profile profile = xlProfileOf(stack);
        if (profile == null) {
            return false;
        }
        String encodeId = killed.getEncodeId();
        if (encodeId == null || encodeId.isEmpty()) {
            return false;
        }
        int limit = profile.recordLimit().getAsInt();
        String key = KILL_KEY_PREFIX + encodeId;

        // InstalledWeaponMod.stack() 是只读副本：计数写回走 xlvlib 受控 update，写进主手武器的
        // xlvlib_mods，卸下/重装时随改装件本身走。
        boolean[] recorded = {false};
        boolean updated = InstalledWeaponMods.update(killer.getMainHandItem(), installed.group(), installed.index(), edited -> {
            CompoundTag tag = ItemNbtHelper.getTag(edited);
            if (tag == null || countIn(tag) >= limit || tag.contains(key)) {
                return edited;
            }
            ItemNbtHelper.updateTag(edited, mutable -> mutable.putString(key, encodeId));
            recorded[0] = true;
            return edited;
        });
        if (!updated) {
            return false;
        }
        if (recorded[0]) {
            // 计数已写回主手武器的改装件 NBT。这里只登记内部刷新，避免把同一把武器的 NBT 变化误判为换装；
            // 成长属性由 XLVLib 原生物品属性通道按更新后的 NBT 现算，不需要切手或重登。
            XlvbRefreshEvents.resync(killer);
        }
        return recorded[0];
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 单类型加成 → 当前累计加成 → 空行 → 绑定提示。
     *
     * <p>百分比沿用旧的 {@code String.format("%.1f", 比例 × 100)} 口径 —— 这里直接乘 100 后配
     * {@code "%.1f%%"}，不用 {@code modifierPercent}（那条路会再 ×100）。</p>
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = XlvbFlameMothResonance.Series.MEBIUS.tooltipValue();
            ChatFormatting style = profile.tooltipStyle();
            String prefix = "item.xlvergilbaubles." + profile.variantId();
            double perType = profile.perTypeBonus().getAsDouble() * 100.0D;
            double current = countIn(tag) * perType;

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            builder.line(Component.translatable(prefix + ".mod_effect",
                    String.format("%.1f", perType)).withStyle(style));
            builder.line(Component.translatable(prefix + ".mod_effect_current",
                    String.format("%.1f", current)).withStyle(style));
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
