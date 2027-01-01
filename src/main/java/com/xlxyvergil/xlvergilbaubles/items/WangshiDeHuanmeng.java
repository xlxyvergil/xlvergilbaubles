package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「往事·幻梦」系列（{@link #SERIES} = {@code huanmeng_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档三个类：{@code WangshiDeHuanmeng}（T1）、{@code YeZhiTong}（T2）、
 * {@code LaZhiYan}（T3）。三档<b>都没有持有者属性</b>，都是<b>枪械命中</b>驱动：</p>
 * <ul>
 *   <li>命中时按「虚数抗性概率」整次放大伤害（{@code amount × damageMultiplier}，
 *       旧 T1 1.5 / T2 1.8 / T3 2.0）—— 这条要求主手霰弹枪（相当旧 {@code matchesRestriction}）。</li>
 *   <li>T3 额外：枪伤转虚数（转伤门）+ 命中施加虚数崩解 —— 这两条<b>不判枪种</b>，
 *       与旧 {@code LaZhiYan.onGunHurtPre}/{@code onGunHurtPost} 一致。</li>
 * </ul>
 *
 * <p><b>关于「梦境内外的状态切换」</b>：旧工程这三档<b>并没有</b>任何梦境维度/状态机逻辑，
 * 只有上面这条抗性概率倍率，所以本类不实现任何梦境状态切换（该描述在旧工程里同样不成立）。</p>
 */
public class WangshiDeHuanmeng extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "huanmeng_tdk";

    private static final String VARIANT_WANGSHI_DE_HUANMENG = "wangshi_de_huanmeng";
    private static final String VARIANT_YE_ZHI_TONG = "ye_zhi_tong";
    private static final String VARIANT_LA_ZHI_YAN = "la_zhi_yan";

    static {
        // 旧 LaZhiYan.onGunHurtPre：装配即把这一发枪伤转成虚数（旧版不判枪种）
        ImaginaryConversionHelper.registerConversionGate(WangshiDeHuanmeng::shouldConvert);
    }

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param damageMultiplier  触发时的整次伤害倍率
     * @param collapsesOnHit    命中后是否施加崩解（仅 T3）
     * @param convertsGunDamage 枪伤是否转虚数（仅 T3）
     */
    private record Profile(String variantId,
                           DoubleSupplier damageMultiplier,
                           boolean collapsesOnHit,
                           boolean convertsGunDamage,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile WANGSHI_DE_HUANMENG = new Profile(VARIANT_WANGSHI_DE_HUANMENG,
            () -> XlvbConfig.WANGSHI_DE_HUANMENG_DAMAGE_MULTIPLIER.get(),
            false,
            false,
            ChatFormatting.GOLD);

    private static final Profile YE_ZHI_TONG = new Profile(VARIANT_YE_ZHI_TONG,
            () -> XlvbConfig.YE_ZHI_TONG_DAMAGE_MULTIPLIER.get(),
            false,
            false,
            ChatFormatting.AQUA);

    private static final Profile LA_ZHI_YAN = new Profile(VARIANT_LA_ZHI_YAN,
            () -> XlvbConfig.LA_ZHI_YAN_DAMAGE_MULTIPLIER.get(),
            true,
            true,
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(WANGSHI_DE_HUANMENG, YE_ZHI_TONG, LA_ZHI_YAN);

    public WangshiDeHuanmeng() {
        super("la_zhi_yan", "wangshi_de_huanmeng", "ye_zhi_tong");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "la_zhi_yan", "wangshi_de_huanmeng", "ye_zhi_tong");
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

    /** 取持有者的档位档案；未装配本物品返回 {@code null}。 */
    @Nullable
    private static Profile profileOfWearer(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> WangshiDeHuanmeng.is(stack));
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    // ================================================================== 属性（声明通道）

    /**
     * 本系列三档在旧工程里都不带持有者属性（旧 {@code declareModifiers} 全空），因此这里不声明任何修饰符。
     * 将来若加属性，必须三档都声明（不生效写 0.0），不能靠 {@code removeModifier}。
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 无属性：三档都不声明任何修饰符
    }

    /** 卸载钩子：没有声明过属性，无 UUID 可摘。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        // 无属性：三档都没有声明过修饰符
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("shotgun");
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * T3 的枪伤转虚数判定 —— 旧 {@code LaZhiYan.onGunHurtPre}（第 82–94 行）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}（HIGH，由
     * {@link ImaginaryConversionHelper} 转伤门统一调用）—— 服务端、攻击者装配 {@code la_zhi_yan} 档。
     * 与旧实现一致，<b>不判枪种</b>（任意枪命中都转伤）。</p>
     *
     * <p>转伤与伤害倍率均按主手安装件判定，枪型仅在安装时检查。</p>
     */
    public static boolean shouldConvert(EntityHurtByGunEvent.Pre event) {
        if (event == null) {
            return false;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide()) {
            return false;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null || !profile.convertsGunDamage()) {
            return false;
        }
        return true;
    }

    /**
     * 触发概率 = 攻击者主手实际安装的同组逐火之蛾「帕朵菲利斯」自身声明的虚数抗性 ÷ 100（权威物品读取，clamp 0..1）。
     * 三档共用同一概率，只差倍率；未实际安装该件时概率为 0。
     */
    public static double triggerChance(@Nullable LivingEntity attacker) {
        if (profileOfWearer(attacker) == null) {
            return 0.0D;
        }
        // 神之键效果：命中事件当下现读实际安装的同组帕朵菲利斯自身声明抗性（权威物品读取，负值按 0），
        // 不读玩家总属性 / NBT 快照 / 缓存；未实际安装该件时按 0。
        return Math.max(0.0D, Math.min(1.0D,
                XlvbFlameMothResonance.installedHostResistance(
                        attacker, WangshiDeHuanmeng.class, PadoPhilipis.class).orElse(0.0D) / 100.0D));
    }

    /** 本档触发时的伤害倍率；未装配返回 1.0（不放大）。 */
    public static double damageMultiplier(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return 1.0D;
        }
        return Math.max(0.0D, profile.damageMultiplier().getAsDouble());
    }

    /**
     * 整次伤害放大：按 {@link #triggerChance} 掷骰，命中则返回 {@code amount × 倍率}，否则原样返回。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingIncomingDamageEvent}（{@code EventPriority.LOWEST}）
     * —— 服务端、攻击者是主动攻击的真实实体、装配本系列。
     * 调用点应把返回值写回 {@code event.setAmount(...)}（旧实现就是直接 setAmount）。</p>
     *
     * <p>注意：本方法<b>含一次随机掷骰</b>，一次命中只应调用一次。</p>
     */
    public static float amplifyDamage(@Nullable LivingEntity attacker, float amount) {
        if (attacker == null || amount <= 0.0F) {
            return amount;
        }
        if (attacker.level().isClientSide()) {
            return amount;
        }
        double chance = triggerChance(attacker);
        if (chance <= 0.0D || attacker.getRandom().nextDouble() >= chance) {
            return amount;
        }
        double multiplier = damageMultiplier(attacker);
        if (multiplier <= 0.0D) {
            return amount;
        }
        return (float) (amount * multiplier);
    }

    /**
     * T3 命中后的崩解 —— 旧 {@code LaZhiYan.onGunHurtPost}（第 96–107 行）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} /
     * {@code EntityKillByGunEvent}（LOWEST）—— 服务端、攻击者装配 {@code la_zhi_yan} 档、
     * 目标是存活的 {@link LivingEntity} 且不是攻击者自己。</p>
     *
     * <p><b>不判枪种</b>：旧 {@code LaZhiYan.onGunHurtPost} 只判「装配 + 目标存活 + 非自己」，
     * 没有任何 {@code isHoldingShotgun} 之类的武器判定，这里与之对齐
     * （本方法原先多出的霰弹枪前置会让步枪 / 手枪 / 冲锋枪命中都不上崩解，属新增行为，已删除）。</p>
     *
     * <p>旧实现用 {@code event.getLogicalSide().isClient()} 过滤，这里统一用
     * {@code level().isClientSide()}（服务端判定口径一致，且对 {@code EntityKillByGunEvent} 同样适用）。</p>
     */
    public static void onGunHurtPost(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        if (attacker == null || target == null || target == attacker) {
            return;
        }
        if (attacker.level().isClientSide() || target.level().isClientSide()) {
            return;
        }
        if (target.isDeadOrDying()) {
            return;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null || !profile.collapsesOnHit()) {
            return;
        }
        XlvbImaginaryHandler.applyCollapse(target, attacker);
    }

    // ================================================================== tooltip

    /**
     * 效果文案逐行对齐 TCC 1.5.7 的 {@code WangshiDeHuanmeng} / {@code YeZhiTong} / {@code LaZhiYan}：
     * 紧跟头部、不加前导空行。三档首行均为金色「概率造成伤害造成 X 倍伤害」+ 亮紫色抗性提示；
     * 仅 T3 拉之眼在抗性提示之前多一行金色「伤害转化为虚数伤害」，其后多一行红色
     * 「枪械攻击必定触发虚数崩解」。
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.line(Component.translatable("item.xlvergilbaubles.dream.key_effect",
                    String.format("%.1f", profile.damageMultiplier().getAsDouble())).withStyle(ChatFormatting.GOLD));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.flame_moth_required",
                    Component.translatable("item.xlvergilbaubles.pado_philipis")).withStyle(ChatFormatting.GRAY));
            if (profile.convertsGunDamage()) {
                builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                        .withStyle(ChatFormatting.GOLD));
            }
            builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            if (profile.collapsesOnHit()) {
                builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_imaginary_collapse")
                        .withStyle(ChatFormatting.RED));
            }
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
