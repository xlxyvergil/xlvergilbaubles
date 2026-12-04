package com.xlxyvergil.xlvergilbaubles.items;

import java.util.UUID;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.tcclib.registry.LibMobEffects;
import com.xlxyvergil.tcclib.util.AttributeHelper;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import top.theillusivec4.curios.api.SlotContext;

/**
 * 神之键「鸦」系列（第三个系列，{@link #SERIES} = {@code raven_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code Xiora} / {@code Raven} / {@code IslandBoomRaven}），
 * 三者的差别只有「配置前缀 + 三条修饰符 UUID + 是否每 200 tick 给再生」，
 * 所以折叠成一个物品类、按 {@code variantOf(stack).variantId()} 分派：
 * <b>一个物品 id {@code xiora} + 变体 NBT 才是档位</b>（{@code xiora} / {@code raven} /
 * {@code island_boom_raven}，分别对应 T1 / T2 / T3）。</p>
 *
 * <p><b>属性 UUID 必须与旧工程逐字一致</b>：旧存档里已经存在的修饰符靠 UUID 覆盖，
 * 换一个 UUID 就会在新旧之间叠出两份护甲/移速。所以这里用常量照抄旧值，
 * <b>不使用</b> {@code VariantModifier.derive}（它的 UUID 是派生出来的，永远对不上）。
 * 同一槽位只可能戴一个变体，三个变体的 UUID 互不重叠，卸载时按系列整体回收。</p>
 *
 * <p><b>行为要点</b>：护甲与移速只在「手持狙击枪」时生效（{@code matchesRestrictionEitherHand}，
 * 旧行为），虚数抗性常驻；气息遮蔽按配置间隔刷新，且同样要求手持狙击枪；
 * T3 额外每 200 tick 给一次再生。周期逻辑写在 {@code curioTick} —— 库的
 * {@code applySideEffects} 只在装备/属性重建时跑一次，不是每 tick。</p>
 */
public class Xiora extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "raven_3rd";

    private static final String VARIANT_XIORA = "xiora";
    private static final String VARIANT_RAVEN = "raven";
    private static final String VARIANT_ISLAND_BOOM_RAVEN = "island_boom_raven";

    // ------------------------------------------------------------------ 旧 UUID（逐字照抄）

    /** 旧 {@code Xiora.ARMOR_UUID}。 */
    private static final VariantUuids XIORA_UUIDS = new VariantUuids(
            UUID.fromString("1b0eb9dc-4f2c-4b2f-9e80-cb6c3b0a9b3c"),
            UUID.fromString("d8a8f4c6-1a12-4c3a-9ee2-7b190f0a0cf7"),
            UUID.fromString("8f21d12f-2c90-4c8f-a3f0-6bf0f64b4fdf"));
    /** 旧 {@code Raven.ARMOR_UUID}。 */
    private static final VariantUuids RAVEN_UUIDS = new VariantUuids(
            UUID.fromString("3d18c48e-0b11-4cb9-ae4e-55f9e1bf78d6"),
            UUID.fromString("c2c51883-9c72-46bf-9f46-2d4a622b0e08"),
            UUID.fromString("22b2a8f2-1f8d-4b32-b243-5021d626b1fa"));
    /** 旧 {@code IslandBoomRaven.ARMOR_UUID}。 */
    private static final VariantUuids ISLAND_BOOM_RAVEN_UUIDS = new VariantUuids(
            UUID.fromString("2dddf4c2-5d16-4f88-9e08-e5f9131c7b4e"),
            UUID.fromString("1ed0c2f3-7bcd-4a1e-bc6f-13d1fcb6c7ad"),
            UUID.fromString("90e98bd7-80b6-4e7f-8b1f-b6a0d74c3f78"));

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * <p>用 {@link DoubleSupplier}/{@link IntSupplier} 而不是直接取值：配置值可以在
     * {@code ModConfigEvent} 重载后变化，档案只持有取用入口，每次用到时现读。
     * {@code regenAmplifier} 为 {@code null} 表示这一档没有再生（T1/T2）。</p>
     */
    private record Profile(String variantId,
                           VariantUuids uuids,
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

    private static final Profile XIORA = new Profile(VARIANT_XIORA, XIORA_UUIDS,
            () -> XlvbConfig.XIORA_ARMOR_MULTIPLIER.get(),
            () -> XlvbConfig.XIORA_SPEED_MULTIPLIER.get(),
            () -> XlvbConfig.XIORA_INVIS_REFRESH_INTERVAL.get(),
            () -> XlvbConfig.XIORA_INVIS_DURATION.get(),
            null,
            "item.xlvergilbaubles.xiora.special_invis",
            ChatFormatting.WHITE);

    private static final Profile RAVEN = new Profile(VARIANT_RAVEN, RAVEN_UUIDS,
            () -> XlvbConfig.RAVEN_ARMOR_MULTIPLIER.get(),
            () -> XlvbConfig.RAVEN_SPEED_MULTIPLIER.get(),
            () -> XlvbConfig.RAVEN_INVIS_REFRESH_INTERVAL.get(),
            () -> XlvbConfig.RAVEN_INVIS_DURATION.get(),
            null,
            "item.xlvergilbaubles.raven.special_invis",
            ChatFormatting.WHITE);

    private static final Profile ISLAND_BOOM_RAVEN = new Profile(VARIANT_ISLAND_BOOM_RAVEN, ISLAND_BOOM_RAVEN_UUIDS,
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_ARMOR_MULTIPLIER.get(),
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_SPEED_MULTIPLIER.get(),
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_INVIS_REFRESH_INTERVAL.get(),
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_INVIS_DURATION.get(),
            () -> XlvbConfig.ISLAND_BOOM_RAVEN_REGEN_AMPLIFIER.get(),
            "item.xlvergilbaubles.island_boom_raven.special_invis",
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(XIORA, RAVEN, ISLAND_BOOM_RAVEN);

    public Xiora(Properties properties) {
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
     * 声明三条属性修饰符。真正写入由父类 {@code applyDeclaredEffects} 统一完成。
     *
     * <p>护甲/移速在「没拿狙击枪」时声明成 <b>0.0</b> 而不是干脆不声明：
     * {@code applyDeclaredEffects} 只做「按 UUID 加/改」，从不删除本次没声明的 UUID，
     * 若切换武器后直接少声明一条，旧值会永久留在玩家身上。声明 0.0 对
     * {@code MULTIPLY_TOTAL}/{@code MULTIPLY_BASE} 都是中性元，效果等于「移除」。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile == null || entity == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        // 旧实现：1 点基础 + 成长计数带来的额外点数，旧 Xiora 传的 baseResistance 就是 1
        double resistance = ImaginaryResistanceHelper.calculateTotalResistance(1, tag);
        AttributeHelper.applyModifier(entity, XlAttributes.imaginaryDamageResistance(), resistance,
                profile.uuids().imaginaryResistance(), nameOf(profile, "imaginary_resistance"),
                AttributeModifier.Operation.ADDITION);

        boolean sniper = matchesRestrictionEitherHand(entity);
        AttributeHelper.applyModifier(entity, Attributes.ARMOR,
                sniper ? profile.armorMultiplier().getAsDouble() : 0.0D,
                profile.uuids().armor(), nameOf(profile, "armor"),
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        AttributeHelper.applyModifier(entity, Attributes.MOVEMENT_SPEED,
                sniper ? profile.speedMultiplier().getAsDouble() : 0.0D,
                profile.uuids().movementSpeed(), nameOf(profile, "movement_speed"),
                AttributeModifier.Operation.MULTIPLY_BASE);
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
                    profile.uuids().imaginaryResistance());
            AttributeHelper.removeModifier(entity, Attributes.ARMOR, profile.uuids().armor());
            AttributeHelper.removeModifier(entity, Attributes.MOVEMENT_SPEED, profile.uuids().movementSpeed());
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 周期效果（tick 通道）

    /**
     * 周期副作用：T3 每 200 tick 一次再生；三档都在「手持狙击枪」时按配置间隔刷新气息遮蔽。
     *
     * <p>顺序与旧实现一致：先再生（无武器要求），再过武器门槛刷气息遮蔽。
     * 分钟数换算刻意写成 {@code 2 * 60 * 20}（旧代码原样：2 分钟、20 tick/秒）。</p>
     */
    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
        LivingEntity entity = slotContext.entity();
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        Profile profile = profileOf(stack);
        if (profile == null) {
            return;
        }
        if (profile.hasRegen() && entity.tickCount % 200 == 0) {
            entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 2 * 60 * 20,
                    profile.regenAmplifier().getAsInt(), false, false, true));
        }
        if (!matchesRestrictionEitherHand(entity)) {
            return;
        }
        int interval = Math.max(20, profile.invisRefreshInterval().getAsInt());
        if (entity.tickCount % interval == 0) {
            entity.addEffect(new MobEffectInstance(LibMobEffects.QI_XI_ZHE_BI.get(),
                    profile.invisDuration().getAsInt(), 0, false, false, true));
        }
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 护甲% → 移速% →（T3 再生等级）→ 气息遮蔽参数 → 静默移动 → 绑定提示。
     *
     * <p>全部走 {@code TooltipBuilder}：它按语言键自动决定是否整段跳过，且百分比行的
     * {@code attributeslib.modifier.plus/take} 前缀由库统一格式化，不会出现手写
     * {@code Component.literal} 的负数符号问题。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = ImaginaryResistanceHelper.calculateTotalResistance(1, tag);

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().getDescriptionId());
            builder.modifierPercent(profile.armorMultiplier().getAsDouble(), "%.0f%%",
                    Attributes.ARMOR.getDescriptionId());
            builder.modifierPercent(profile.speedMultiplier().getAsDouble(), "%.0f%%",
                    Attributes.MOVEMENT_SPEED.getDescriptionId());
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
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
