package com.xlxyvergil.xlvergilbaubles.items;

import net.minecraft.world.entity.ai.attributes.Attribute;
import java.util.List;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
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

import top.theillusivec4.curios.api.SlotContext;

/**
 * 神之键「维尔薇」系列（第八个系列，{@link #SERIES} = {@code vill_v_3rd}）的三档合一物品类。
 *
 * <p>旧工程里这是三个独立的类（{@code VillV} / {@code YuxiZhixia} / {@code Luoxuan}），
 * 三者逐行同构 —— 差别只有「配置段名 + 黄心上限/间隔 + tooltip 文本与颜色」，
 * 折叠成一个物品类、按 {@code definitionOf(stack).id().getPath()} 分派：{@code vill_v} /
 * {@code yuxi_zhixia} / {@code luoxuan}，按变体 JSON 的 {@code tier} 字段分别对应 T1 / T2 / T3。</p>
 *
 * <p><b>行为要点</b>：虚数抗性常驻；手持重武器（火箭筒/机枪）时，每 {@code intervalSeconds} 秒
 * 把黄心（{@code absorption}）<b>只抬不压</b>地补到配置值 —— 旧 {@code VillV.curioTick}（60-72 行）
 * 就是按 {@code tickCount % interval == 0} 判定的纯周期逻辑，确实需要每 tick 参与，
 * 所以留在 {@code curioTick} 里，不事件化。</p>
 *
 * <p>卸载时<b>只摘虚数抗性，不扣黄心</b>（旧实现注释：避免误伤金苹果/其它吸收来源的收益）。</p>
 *
 * <p><b>属性 UUID 一律由变体 id 派生</b>（{@link #uuidFor}，RFC 4122 v3）；旧实现的
 * {@code UUID.fromString} 字面量（旧 {@code VillV.java:28}）不再出现。黄心不产生属性修饰符，
 * 因此没有需要兜底声明的条件性属性。</p>
 */
public class VillV extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "vill_v_3rd";

    private static final String VARIANT_VILL_V = "vill_v";
    private static final String VARIANT_YUXI_ZHIXIA = "yuxi_zhixia";
    private static final String VARIANT_LUOXUAN = "luoxuan";

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param absorptionAmount 黄心吸收量（1 点 = 1 颗黄心的血量）
     * @param intervalSeconds  黄心补满间隔秒数（tick 判定时 ×20）
     */
    private record Profile(String variantId,
                           IntSupplier absorptionAmount,
                           IntSupplier intervalSeconds,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile VILL_V = new Profile(VARIANT_VILL_V,
            () -> XlvbConfig.VILL_V_ABSORPTION_AMOUNT.get(),
            () -> XlvbConfig.VILL_V_ABSORPTION_INTERVAL_SECONDS.get(),
            ChatFormatting.GOLD);

    private static final Profile YUXI_ZHIXIA = new Profile(VARIANT_YUXI_ZHIXIA,
            () -> XlvbConfig.YUXI_ZHIXIA_ABSORPTION_AMOUNT.get(),
            () -> XlvbConfig.YUXI_ZHIXIA_ABSORPTION_INTERVAL_SECONDS.get(),
            ChatFormatting.WHITE);

    private static final Profile LUOXUAN = new Profile(VARIANT_LUOXUAN,
            () -> XlvbConfig.LUOXUAN_ABSORPTION_AMOUNT.get(),
            () -> XlvbConfig.LUOXUAN_ABSORPTION_INTERVAL_SECONDS.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(VILL_V, YUXI_ZHIXIA, LUOXUAN);

    public VillV(Properties properties) {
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
     * 声明虚数抗性与伤害吸收上限。真正写入由父类 {@code applyDeclaredEffects} 统一完成。
     *
     * <p><b>为什么必须声明 {@code MAX_ABSORPTION}</b>：1.21.1 的
     * {@code LivingEntity#setAbsorptionAmount} 会把吸收值 clamp 到
     * {@code Attributes.MAX_ABSORPTION}（默认 0）。旧版为此显式加了这条修饰符，
     * 否则 {@link #curioTick} 里的「补满黄心」永远写不进去（写多少都被夹成 0）。
     * 上限取本档的吸收量，与旧 {@code VillV/YuxiZhixia/Luoxuan} 的
     * {@code MAX_ABSORPTION = absorptionAmount} 一致。</p>
     *
     * <p>两条属性都不依赖武器类型，所以没有条件性属性需要补 0.0 兜底。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile == null || entity == null) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        // 成长系统已按设计决定删除，抗性恒为 1.0（保留 helper 调用是为与其它类保持同一种写法）
        double resistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
        AttributeHelper.applyModifier(entity, XlAttributes.imaginaryDamageResistance(), resistance,
                uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()),
                nameOf(profile, "imaginary_resistance"),
                AttributeModifier.Operation.ADD_VALUE);
        // 伤害吸收上限：1.21.1 起 setAbsorptionAmount 会按此属性 clamp
        AttributeHelper.applyModifier(entity, Attributes.MAX_ABSORPTION,
                profile.absorptionAmount().getAsInt(),
                uuidFor(profile.variantId(), Attributes.MAX_ABSORPTION),
                nameOf(profile, "max_absorption"),
                AttributeModifier.Operation.ADD_VALUE);
    }

    /** 卸载：三个变体的虚数抗性/吸收上限 UUID 全摘；黄心按旧实现<b>不</b>主动扣减。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, XlAttributes.imaginaryDamageResistance(),
                    uuidFor(profile.variantId(), XlAttributes.imaginaryDamageResistance()));
            AttributeHelper.removeModifier(entity, Attributes.MAX_ABSORPTION,
                    uuidFor(profile.variantId(), Attributes.MAX_ABSORPTION));
        }
    }

    /** 修饰符名只用于调试面板显示，带上变体 id 便于排错。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("rpg", "mg");
    }

    // ================================================================== 黄心续期

    /**
     * 黄心按间隔补满：与旧 {@code VillV.curioTick}（60-72 行）逐条一致。
     *
     * <p>顺序：客户端跳过 → 必须是服务端实体且未死亡 → 主手持重武器 → 到达间隔刻度 →
     * {@code setAbsorptionAmount(max(当前, 配置值))}（只抬不压，不会把金苹果的黄心削掉）。</p>
     */
    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
        LivingEntity entity = slotContext == null ? null : slotContext.entity();
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        Profile profile = profileOf(stack);
        if (profile == null) {
            return;
        }
        if (!GunTypeChecker.isHoldingHeavyWeapon(entity)) {
            return;
        }
        int intervalTicks = Math.max(1, profile.intervalSeconds().getAsInt() * 20);
        if (entity.tickCount % intervalTicks != 0) {
            return;
        }
        float amount = profile.absorptionAmount().getAsInt();
        entity.setAbsorptionAmount(Math.max(entity.getAbsorptionAmount(), amount));
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 空行 → 黄心说明 → 空行 → 绑定提示。
     *
     * <p>旧 T3 的文案里多一个前导空参数，本批三档统一为「间隔秒数 + 吸收量」两个参数。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile != null) {
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            double resistance = 1.0D + ImaginaryResistanceHelper.getExtraResistanceFromProgress(tag);
            ChatFormatting style = profile.tooltipStyle();

            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.blank();
            builder.modifier(resistance, "%.0f",
                    XlAttributes.imaginaryDamageResistance().value().getDescriptionId(), style);
            builder.blank();
            builder.line(Component.translatable(
                    "item.xlvergilbaubles." + profile.variantId() + ".effect",
                    profile.intervalSeconds().getAsInt(),
                    profile.absorptionAmount().getAsInt()).withStyle(style));
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
