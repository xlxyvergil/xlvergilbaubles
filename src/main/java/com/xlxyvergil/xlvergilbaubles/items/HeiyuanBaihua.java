package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryInfectionHelper;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「黑渊白花」（系列 {@link #SERIES} = {@code finale_tdk}，唯一一档 special）—— 终章件。
 *
 * <p>旧 {@code HeiyuanBaihua} 没有任何佩戴属性，只在<b>近战命中</b>与<b>枪械命中</b>两条路径上追加
 * 一次虚数伤害，伤害量 = {@code 攻击者最大生命 × 虚数抗性% × imaginaryDamageScale}
 * （旧默认倍率 1.0）。枪械路径还会追加虚数崩解。</p>
 *
 * <p><b>与旧实现的差异（有意）</b>：</p>
 * <ul>
 *   <li><b>侵染由本类显式施加</b>：旧实现在近战与枪击两条路径上都调
 *       {@code applyInfection(target, attacker, maxLevel)}（层数上限 = special 档的
 *       {@code SPECIAL_MAX_LEVEL}，默认 9）。本工程曾有一个
 *       {@code LivingIncomingDamageEvent} 全局观察者代劳，但它已被删除（它会连带让支配之键、
 *       羽渡尘这类旧版根本不施侵染的饰品凭空叠层），所以<b>枪击路径恢复显式调用</b>
 *       {@link XlvbImaginaryHandler#applyInfection}：崩解与侵染一样<b>不受</b>
 *       {@code damage > 0} 门控 —— 虚数抗性为 0 时旧版照样上侵染，只有虚数伤害本身被跳过。</li>
 *   <li>旧实现同时订阅 {@code LivingIncomingDamageEvent}（LOWEST）与 {@code EntityHurtByGunEvent.Post}
 *       （LOWEST）。两条入口都保留，但都折叠成 {@code public static} 纯入口，由 S5 分派；
 *       旧实现的 {@code IMAGINARY_DAMAGE_TAG} 跳过（防自激）与
 *       {@code isActiveAttackSource} 前置条件由分派器负责，见各方法 javadoc。</li>
 * </ul>
 */
public class HeiyuanBaihua extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "finale_tdk";

    /** 唯一变体 id。 */
    public static final String VARIANT_ID = "heiyuan_baihua";

    public HeiyuanBaihua(Properties properties) {
        super(properties, "heiyuan_baihua");
    }

    // ================================================================== 属性（声明通道）

    /**
     * 本系列没有佩戴属性（旧 {@code declareModifiers} 全空），因此不声明任何修饰符。
     *
     * <p>将来若加属性，必须所有档位都声明（不生效写 {@code 0.0}），不能靠 {@code removeModifier}。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 无属性：不声明任何修饰符
    }

    /** 卸载钩子：没有声明过属性，无 UUID 可摘。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        // 无属性：没有声明过修饰符
    }

    /**
     * 旧实现没有武器类型限制（{@code getWeaponTypeRestriction()} 返回 {@code null}），
     * 近战与枪械两条路径都吃，因此这里不覆写。
     */
    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 是否佩戴本物品（旧 {@code isEquipped}）。
     *
     * <p><b>(调用点, 条件)</b>：各入口内部已自查，S5 只在需要独立判断时使用。</p>
     */
    public static boolean isEquipped(@Nullable LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof HeiyuanBaihua);
        return worn != null && !worn.isEmpty();
    }

    /**
     * 近战命中后追加一次虚数伤害（旧 {@code HeiyuanBaihua.onLivingHurt}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingIncomingDamageEvent}（{@code EventPriority.LOWEST}）——
     * 伤害<b>不是</b>虚数伤害（分派器需先跳过 {@code XlDamageSources.IMAGINARY_DAMAGE_TAG}，
     * 否则会自激）、是生效中的攻击源（旧 {@code isActiveAttackSource}）、服务端、目标存活、
     * 攻击者是玩家或女仆、攻击者佩戴本物品、目标不是攻击者自己。</p>
     *
     * <p><b>侵染范围</b>：近战路径与旧实现一致 —— 只在 {@code damage > 0} 时补一次
     * {@code applyInfection}（旧 {@code HeiyuanBaihua.onLivingHurt:87-88} 在 {@code damage <= 0}
     * 就整体 return，侵染也在守卫内）；枪击路径的侵染则在守卫之外无条件施加，见
     * {@link #onGunHurt}。</p>
     *
     * @param attacker 攻击者（佩戴者）
     * @param target   被命中的目标
     */
    public static void onMeleeHurt(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        if (attacker == null || target == null) {
            return;
        }
        if (attacker.level().isClientSide() || target.level().isClientSide()) {
            return;
        }
        if (target.isDeadOrDying() || target == attacker) {
            return;
        }
        if (!isValidWearer(attacker)) {
            return;
        }
        float damage = imaginaryDamage(attacker);
        if (damage <= 0.0F) {
            return;
        }
        XlvbImaginaryHandler.applyImaginaryDamage(target,
                XlDamageSources.imaginaryDamageMelee(target.level(), attacker), damage);
        // 旧版：近战路径只施侵染（崩解仅枪械命中时施加）
        XlvbImaginaryHandler.applyInfection(target, attacker,
                ImaginaryInfectionHelper.resolveMaxLevel(attacker));
    }

    /**
     * 枪械命中后追加一次虚数伤害，并必定施加虚数侵染与虚数崩解（旧
     * {@code HeiyuanBaihua.onGunHurtPost}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post}
     * （{@code EventPriority.LOWEST}）—— 逻辑端为服务端、被命中实体是未濒死的 {@code LivingEntity}、
     * 攻击者非空且是玩家或女仆、佩戴本物品、目标不是攻击者自己。</p>
     *
     * <p>顺序与旧实现一致：追加虚数伤害 → 侵染 → 崩解。旧版的 {@code damage > 0}
     * 只包住<b>虚数伤害</b>那一笔，侵染与崩解在守卫之外<b>无条件</b>施加；这里同构 ——
     * 否则虚数抗性为 0 时目标既不吃伤害也不吃侵染，整整少一条效果。</p>
     */
    public static void onGunHurt(@Nullable LivingEntity attacker, @Nullable Entity hurtEntity) {
        if (attacker == null || attacker.level().isClientSide()) {
            return;
        }
        if (!(hurtEntity instanceof LivingEntity target) || target.isDeadOrDying() || target == attacker) {
            return;
        }
        if (!isValidWearer(attacker)) {
            return;
        }
        float damage = imaginaryDamage(attacker);
        if (damage > 0.0F) {
            XlvbImaginaryHandler.applyImaginaryDamage(target,
                    XlDamageSources.imaginaryDamage(target.level(), attacker), damage);
        }
        // 侵染与崩解一样无条件：先侵染、再崩解（崩解结算时目标已带侵染层）。
        XlvbImaginaryHandler.applyInfection(target, attacker, ImaginaryInfectionHelper.resolveMaxLevel(attacker));
        XlvbImaginaryHandler.applyCollapse(target, attacker);
    }

    // ================================================================== 内部工具

    /**
     * 佩戴本物品、且攻击者是玩家或女仆（旧实现的两个前置：{@code isEquipped} +
     * {@code Player || MaidCompat.isMaid}）。
     */
    private static boolean isValidWearer(LivingEntity attacker) {
        if (!(attacker instanceof Player) && !MaidCompat.isMaid(attacker)) {
            return false;
        }
        return isEquipped(attacker);
    }

    /**
     * 本次追加的虚数伤害：{@code 攻击者最大生命 × 虚数抗性% × imaginaryDamageScale}。
     *
     * <p>旧实现把抗性当百分比用（{@code imaginaryResistance / 100.0}），抗性 30 点 = 30% 最大生命，
     * 本类沿用；读数走 {@link ImaginaryResistanceHelper#getResistanceValue}（负值按 0）。</p>
     */
    private static float imaginaryDamage(LivingEntity attacker) {
        double resistance = ImaginaryResistanceHelper.getResistanceValue(attacker);
        double scale = XlvbConfig.HEIYUAN_BAIHUA_IMAGINARY_DAMAGE_SCALE.get();
        return (float) (attacker.getMaxHealth() * (resistance / 100.0D) * scale);
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 附加虚数伤害（按当前虚数抗性换算）→ 受虚数抗性影响 → 枪械命中崩解 →
     * 绑定提示（由父类追加）。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
        builder.blank();
        // 文案逐行对齐 TCC 1.5.7 的 HeiyuanBaihua.appendHoverText：红色三行（百分比 = 虚数抗性 × 倍率，
        // 取整，与上游同为 int 截断）→ 亮紫色抗性提示 → 空行 → 红色枪械崩解。
        double resistancePercent = 0.0D;
        if (level != null && level.isClientSide()) {
            LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
            if (wearer != null) {
                resistancePercent = ImaginaryResistanceHelper.getResistanceValue(wearer);
            }
        }
        double damageScale = XlvbConfig.HEIYUAN_BAIHUA_IMAGINARY_DAMAGE_SCALE.get();
        int imaginaryPercent = (int) (resistancePercent * damageScale);
        builder.line(Component.translatable("item.xlvergilbaubles.heiyuan_baihua.effect.line1",
                imaginaryPercent).withStyle(ChatFormatting.RED));
        builder.line(Component.translatable("item.xlvergilbaubles.heiyuan_baihua.effect.line2",
                imaginaryPercent).withStyle(ChatFormatting.RED));
        builder.line(Component.translatable("item.xlvergilbaubles.heiyuan_baihua.effect.line3",
                imaginaryPercent).withStyle(ChatFormatting.RED));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        builder.blank();
        builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_imaginary_collapse")
                .withStyle(ChatFormatting.RED));
        builder.blank();
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
