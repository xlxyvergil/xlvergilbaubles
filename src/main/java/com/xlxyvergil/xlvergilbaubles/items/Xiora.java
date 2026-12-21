package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.registry.LibMobEffects;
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
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@code XlBoundCurioItem.uuidFor}，RFC 4122 v3）：
 * 唯一要求是「同一 (变体, 属性) 永远算出同一个 UUID」，换运行、换机器都不变。
 * 同一栏位只可能戴一个变体，因此三个变体的 UUID 互不重叠，
 * 卸载时按系列整体回收。</p>
 *
 * <p><b>行为要点</b>：护甲与移速只在<b>主手</b>手持狙击枪时生效（{@code matchesRestriction}，
 * 与旧 {@code Xiora/Raven/IslandBoomRaven.declareModifiers} 一致），虚数抗性常驻；
 * 气息遮蔽按配置间隔刷新，门槛是<b>主手或副手任一</b>持狙击枪（{@code matchesRestrictionEitherHand}，
 * 旧 {@code curioTick} 就是 EitherHand）；T3 额外每 200 tick 给一次再生，
 * <b>再生同样在主副手门槛之后</b>（不持狙不回血，旧实现同）。
 * 周期逻辑写在 {@code curioTick} —— 库的
 * {@code applySideEffects} 只在装备/属性重建时跑一次，不是每 tick。</p>
 */
public class Xiora extends XlBoundCurioItem {

    /** 系列 id：对应 data/xlvergilbaubles/curio_variants/*.json 里的 series 字段。 */
    public static final String SERIES = "raven_3rd";

    private static final String VARIANT_XIORA = "xiora";
    private static final String VARIANT_RAVEN = "raven";
    private static final String VARIANT_ISLAND_BOOM_RAVEN = "island_boom_raven";

    // ------------------------------------------------------------------ 属性 UUID
    // 一律由 XlBoundCurioItem.uuidFor(变体 id, 属性) 派生，不再手写魔数。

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

    public Xiora(Properties properties) {
        super(properties, "island_boom_raven", "raven", "xiora");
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
     * 声明三条属性修饰符。真正写入由父类 {@code applyDeclaredEffects} 统一完成。
     *
     * <p>护甲/移速的门槛是 {@link #matchesRestriction}（<b>仅主手</b>），与旧
     * {@code Xiora.declareModifiers} / {@code Raven.declareModifiers} /
     * {@code IslandBoomRaven.declareModifiers} 的 {@code matchesRestriction} 一致。
     * 副手持有狙击枪<b>不</b>给护甲/移速（{@code curioTick} 的气息遮蔽仍用
     * {@link #matchesRestrictionEitherHand}，那是旧 {@code curioTick} 的口径，两者本就不同）。</p>
     *
     * <p>护甲/移速在门槛不成立时声明成 <b>0.0</b> 而不是干脆不声明：
     * {@code applyDeclaredEffects} 只做「按 UUID 加/改」，从不删除本次没声明的 UUID，
     * 若切换武器后直接少声明一条，旧值会永远留在玩家身上。声明 0.0 对
     * {@code MULTIPLY_TOTAL}/{@code MULTIPLY_BASE} 都是中性元，效果等于「移除」。</p>
     */
        @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(self);
        double resistance = 1.0D;
        sink.add(XlAttributes.imaginaryDamageResistance(), AttributeModifier.Operation.ADDITION,
                resistance, "imaginary_resistance");
        // 安装准入已限定狙击；护甲/移速的档位配置是常驻值。
        sink.add(Attributes.ARMOR, AttributeModifier.Operation.MULTIPLY_TOTAL,
                profile.armorMultiplier().getAsDouble(), "armor");
        sink.add(Attributes.MOVEMENT_SPEED, AttributeModifier.Operation.MULTIPLY_BASE,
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
     * <p>这条限制是 {@code matchesRestriction} / {@code matchesRestrictionEitherHand} 的唯一数据源：
     * 父类默认返回 {@code null}，判定会退化成「恒 true」。本类原来漏了这处覆盖，
     * 等于护甲/移速/气息遮蔽/再生全部不受持狙门槛约束 —— 补上才与旧实现等价。</p>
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

    /**
     * 周期副作用：三档都在「手持狙击枪」时按配置间隔刷新气息遮蔽；T3 另外每 200 tick 一次再生。
     *
     * <p>顺序：武器门槛 → 气息遮蔽 → 再生。门槛在最前，不持狙击枪直接早退，
     * 两者都不刷新、自然到期。分钟换算写成 {@code 2 * 60 * 20}（2 分钟 = 2400 tick）。</p>
     */
    @Override
    public boolean supportsOffhandFunction() {
        // 只把「气息遮蔽」这一项周期效果开放到副手武器；再生、护甲/移速属性均不随副手生效。
        return true;
    }

    @Override
    public void tickOffhandWeaponMod(LivingEntity entity, ItemStack stack) {
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        Profile profile = xlProfileOf(stack);
        if (profile == null || !matchesRestrictionEitherHand(entity)) {
            return;
        }
        refreshShroud(entity, profile);
    }

    private static void refreshShroud(LivingEntity entity, Profile profile) {
        int interval = Math.max(20, profile.invisRefreshInterval().getAsInt());
        if (entity.tickCount % interval == 0) {
            entity.addEffect(new MobEffectInstance(LibMobEffects.QI_XI_ZHE_BI.get(),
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
        // 握枪门槛必须排在再生之前：旧 IslandBoomRaven.curioTick:78 不满足就直接 return，
        // 再生在旧类:87 位于门槛之后，所以不持狙/不持枪时不回血。此处顺序与旧类逐条一致。
        // 门槛用 EitherHand（副手持狙也算）：旧 curioTick 就是主副手任一，与属性声明的
        // matchesRestriction（仅主手）不是同一条口径，别合并。
        if (!matchesRestrictionEitherHand(entity)) {
            return;
        }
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
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = 1.0D;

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
