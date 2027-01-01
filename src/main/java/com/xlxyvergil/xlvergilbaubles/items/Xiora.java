package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvlib.registry.LibMobEffects;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「羽」系列（第三个系列，{@link #SERIES} = {@code raven_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Xiora} / {@code Raven} / {@code IslandBoomRaven}），
 * 三者的差别只有「配置前缀 + 三条修饰符 UUID + 是否每 200 tick 给再生」，
 * 所以折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：
 * <b>一个物品 id {@code xiora} + 变体 NBT 才是档位</b>（{@code xiora} / {@code raven} /
 * {@code island_boom_raven}，分别对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@code XlBoundModItem.uuidFor}，RFC 4122 v3）：
 * 本工程不兼容旧存档，唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」，
 * 换运行、换机器都一样。同一栏位只可能戴一个变体，因此三个变体的 UUID 互不重叠，
 * 卸载时按系列整体回收。</p>
 *
 * <p><b>行为要点</b>：主手有效安装件提供属性和周期效果；气息遮蔽按配置间隔刷新，
 * T3 每 200 tick 刷新再生。枪型限制只用于安装准入，副手只提供气息遮蔽，不提供再生或属性。</p>
 */
public class Xiora extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "raven_3rd";

    private static final String VARIANT_XIORA = "xiora";
    private static final String VARIANT_RAVEN = "raven";
    private static final String VARIANT_ISLAND_BOOM_RAVEN = "island_boom_raven";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundModItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * <p>用 {@link DoubleSupplier}/{@link IntSupplier} 而不是直接取值：配置值可以在
     * {@code ModConfigEvent} 重载后变化，档案只持有取用入口，每次用到时现读。
     * {@code regenAmplifier} 为 {@code null} 表示这一档没有再生（T1/T2）。</p>
     */
    private record Profile(String variantId,
                           DoubleSupplier armorMultiplier,
                           DoubleSupplier speedMultiplier,
                           IntSupplier invisRefreshInterval,
                           IntSupplier invisDuration,
                           @Nullable IntSupplier regenAmplifier,
                           String invisLangKey,
                           ChatFormatting invisStyle) {

        boolean hasRegen() {
            return regenAmplifier != null;
        }
    }

    private static final Profile XIORA = new Profile(VARIANT_XIORA,
            () -> XlvbConfig.XIORA_ARMOR_MULTIPLIER.get(),
            () -> XlvbConfig.XIORA_SPEED_MULTIPLIER.get(),
            () -> XlvbConfig.XIORA_INVIS_REFRESH_INTERVAL.get(),
            () -> XlvbConfig.XIORA_INVIS_DURATION.get(),
            null,
            "item.xlvergilbaubles.xiora.special_invis",
            ChatFormatting.WHITE);

    private static final Profile RAVEN = new Profile(VARIANT_RAVEN,
            () -> XlvbConfig.RAVEN_ARMOR_MULTIPLIER.get(),
            () -> XlvbConfig.RAVEN_SPEED_MULTIPLIER.get(),
            () -> XlvbConfig.RAVEN_INVIS_REFRESH_INTERVAL.get(),
            () -> XlvbConfig.RAVEN_INVIS_DURATION.get(),
            null,
            "item.xlvergilbaubles.raven.special_invis",
            ChatFormatting.WHITE);

    private static final Profile ISLAND_BOOM_RAVEN = new Profile(VARIANT_ISLAND_BOOM_RAVEN,
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_ARMOR_MULTIPLIER.get(),
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_SPEED_MULTIPLIER.get(),
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_INVIS_REFRESH_INTERVAL.get(),
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_INVIS_DURATION.get(),
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_REGEN_AMPLIFIER.get(),
            "item.xlvergilbaubles.island_boom_raven.special_invis",
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(XIORA, RAVEN, ISLAND_BOOM_RAVEN);

    public Xiora() {
        super("island_boom_raven", "raven", "xiora");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "island_boom_raven", "raven", "xiora");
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

    /** 主手有效变体的常驻属性由原生通道提供。 */
        @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(self);
        double resistance = XlvbFlameMothResonance.Series.XIORA.serverValue();
        sink.add(XlAttributes.imaginaryDamageResistance(), AttributeModifier.Operation.ADD_VALUE,
                resistance, "imaginary_resistance");
        // 安装准入已限定狙击；护甲/移速的档位配置是常驻值。
        sink.add(Attributes.ARMOR, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                profile.armorMultiplier().getAsDouble(), "armor");
        sink.add(Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                profile.speedMultiplier().getAsDouble(), "movement_speed");
    }

    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 虚数抗性、护甲与移速常驻属性已交给原生通道。
    }

    /**
     * 卸载：把本系列三个变体的 UUID 全部摘掉。
     *
     * <p>父类只给 {@code LivingEntity}、拿不到物品栈，按系列整体回收是唯一安全的做法
     * （玩家身上同时只可能有一个变体，多摘的 UUID 本来就不存在，{@code removeModifier}
     * 对不存在的 UUID 是空操作）。</p>
     */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
            AttributeHelper.removeModifier(entity, Attributes.ARMOR,
                    uuidFor(profile.variantId(), Attributes.ARMOR));
            AttributeHelper.removeModifier(entity, Attributes.MOVEMENT_SPEED,
                    uuidFor(profile.variantId(), Attributes.MOVEMENT_SPEED));
        }
    }

    /**
     * 武器限制：狙击枪（旧 {@code Xiora.java:60-63} / {@code Raven.java:61-64} /
     * {@code IslandBoomRaven.java:62-65} 三档都是 {@code List.of("sniper")}）。
     *
     * <p>此限制由 xlvlib 在安装时使用；运行时不再重复检查枪型。</p>
     */
    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("sniper");
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 周期性效果（tick 通道）

    /** 保留副手气息遮蔽的白名单例外；属性和再生仍只取主手。 */
    @Override
    public boolean supportsOffhandFunction() {
        return true;
    }

    @Override
    public void tickOffhandWeaponMod(LivingEntity entity, ItemStack stack) {
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            refreshShroud(entity, profile);
        }
    }

    private static void refreshShroud(LivingEntity entity, Profile profile) {
        int interval = Math.max(20, profile.invisRefreshInterval().getAsInt());
        if (entity.tickCount % interval == 0) {
            entity.addEffect(new MobEffectInstance(LibMobEffects.QI_XI_ZHE_BI,
                    profile.invisDuration().getAsInt(), 0, false, false, true));
        }
    }

    @Override
    public void tickWeaponMod(LivingEntity entity, ItemStack stack) {
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        Profile profile = xlProfileOf(stack);
        if (profile == null) {
            return;
        }
        // 只检查当前安装件的有效变体；枪型已在安装时检查。
        refreshShroud(entity, profile);
        if (profile.hasRegen() && entity.tickCount % 200 == 0) {
            entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 2 * 60 * 20,
                    profile.regenAmplifier().getAsInt(), false, false, true));
        }
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 护甲% → 移速% →（T3 再生等级）→ 气息遮蔽参数 → 静默移动 → 绑定提示。
     *
     * <p>全部走 {@code TooltipBuilder}：它按语言键自动决定是否整段跳过，且百分比行的
     * {@code attributeslib.modifier.plus/take} 前缀由库统一格式化。</p>
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = XlvbFlameMothResonance.Series.XIORA.tooltipValue();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId());
            builder.modifierPercent(profile.armorMultiplier().getAsDouble(), "%.0f%%",
                    Attributes.ARMOR.value().getDescriptionId());
            builder.modifierPercent(profile.speedMultiplier().getAsDouble(), "%.0f%%",
                    Attributes.MOVEMENT_SPEED.value().getDescriptionId());
            if (profile.hasRegen()) {
                builder.line(effectLine(MobEffects.REGENERATION, profile.regenAmplifier().getAsInt())
                        .withStyle(ChatFormatting.GOLD));
            }
            float intervalSeconds = profile.invisRefreshInterval().getAsInt() / 20.0F;
            float durationSeconds = profile.invisDuration().getAsInt() / 20.0F;
            builder.line(Component.translatable(profile.invisLangKey(), intervalSeconds, durationSeconds)
                    .withStyle(profile.invisStyle()));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.silent_movement")
                    .withStyle(ChatFormatting.RED));
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
