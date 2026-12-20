package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import top.theillusivec4.curios.api.SlotContext;

/**
 * 神之键「往事·哭泣」系列（{@link #SERIES} = {@code kuqiu_tdk}）的三档合一物品类。
 *
 * <p>本系列<b>没有 T3</b>：{@code wangshi_de_kuqiu}（T1）→ {@code wangshi_de_kuqiu_mingzhiqi}（T2）
 * → {@code shenen_jiejie}（special）。旧工程里同样是三个类，三档<b>都没有佩戴者属性</b>，
 * 都是<b>霰弹枪</b>限制的「虚数侵染光环」：</p>
 * <ul>
 *   <li>T1 / T2 / special 都每 20 tick 给半径内的敌对生物施加一次虚数侵染
 *       （T1 3 层 / T2 6 层 / special 9 层，持续 15 秒）。</li>
 *   <li>special「神恩结界」额外把这一发霰弹枪伤转成虚数伤害（转伤门）。</li>
 * </ul>
 *
 * <p><b>关于「死亡 / 濒死保命逻辑」</b>：旧 {@code ShenenJiejie} <b>没有</b>
 * {@code LivingDeathEvent} / {@code LivingDamageEvent} 订阅，也没有任何免死、复活、血量兜底代码
 * —— 作为 kuqiu 线终章，它只有「更大范围的光环 + 转伤」，所以本类不实现免死或复活机制。</p>
 */
public class WangshiDeKuqiu extends XlBoundCurioItem {

    /** 系列 id：对应 data/xlvergilbaubles/curio_variants/*.json 里的 series 字段。 */
    public static final String SERIES = "kuqiu_tdk";

    private static final String VARIANT_WANGSHI_DE_KUQIU = "wangshi_de_kuqiu";
    private static final String VARIANT_WANGSHI_DE_KUQIU_MINGZHIQI = "wangshi_de_kuqiu_mingzhiqi";
    private static final String VARIANT_SHENEN_JIEJIE = "shenen_jiejie";

    /** 光环间隔：旧三档都是 {@code host.tickCount % 20 == 0}。 */
    private static final int AURA_INTERVAL_TICKS = 20;

    static {
        // 旧 ShenenJiejie.onGunHurtPre：把手枪枪伤转成虚数伤害
        ImaginaryConversionHelper.registerConversionGate(WangshiDeKuqiu::shouldConvert);
    }

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。
     *
     * @param auraRadius                光环半径（格）
     * @param infectionLevel            施加的虚数侵染层数（1 级 = amplifier 0）
     * @param infectionDurationSeconds  侵染持续时间（秒）
     * @param convertsGunDamage         枪伤是否转虚数（仅 special）
     */
    private record Profile(String variantId,
                           DoubleSupplier auraRadius,
                           DoubleSupplier infectionLevel,
                           DoubleSupplier infectionDurationSeconds,
                           boolean convertsGunDamage,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile WANGSHI_DE_KUQIU = new Profile(VARIANT_WANGSHI_DE_KUQIU,
            () -> XlvbConfig.WANGSHI_DE_KUQIU_AURA_RADIUS.get(),
            () -> XlvbConfig.WANGSHI_DE_KUQIU_INFECTION_LEVEL.get(),
            () -> XlvbConfig.WANGSHI_DE_KUQIU_INFECTION_DURATION_SECONDS.get(),
            false,
            ChatFormatting.GOLD);

    private static final Profile WANGSHI_DE_KUQIU_MINGZHIQI = new Profile(VARIANT_WANGSHI_DE_KUQIU_MINGZHIQI,
            () -> XlvbConfig.WANGSHI_DE_KUQIU_MINGZHIQI_AURA_RADIUS.get(),
            () -> XlvbConfig.WANGSHI_DE_KUQIU_MINGZHIQI_INFECTION_LEVEL.get(),
            () -> XlvbConfig.WANGSHI_DE_KUQIU_MINGZHIQI_INFECTION_DURATION_SECONDS.get(),
            false,
            ChatFormatting.AQUA);

    private static final Profile SHENEN_JIEJIE = new Profile(VARIANT_SHENEN_JIEJIE,
            () -> XlvbConfig.SHENEN_JIEJIE_AURA_RADIUS.get(),
            () -> XlvbConfig.SHENEN_JIEJIE_INFECTION_LEVEL.get(),
            () -> XlvbConfig.SHENEN_JIEJIE_INFECTION_DURATION_SECONDS.get(),
            true,
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(WANGSHI_DE_KUQIU, WANGSHI_DE_KUQIU_MINGZHIQI, SHENEN_JIEJIE);

    public WangshiDeKuqiu(Properties properties) {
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

    /** 取佩戴者的档位档案；未佩戴本物品返回 {@code null}。 */
    @Nullable
    private static Profile profileOfWearer(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = CurioSearchHelper.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof WangshiDeKuqiu);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return profileOf(worn);
    }

    // ================================================================== 属性（声明通道）

    /**
     * 本系列三档在旧工程里都不带佩戴者属性（旧 {@code declareModifiers} 全空），因此这里不声明任何修饰符。
     * 将来若加属性，必须三档都声明（不生效写 {@code 0.0}），不能靠 {@code removeModifier}。
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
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

    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 周期光环（Curios 驱动）

    /**
     * 每 20 tick 施放一次虚数侵染光环 —— 旧 {@code WangshiDeKuqiu.curioTick} /
     * {@code WangshiDeKuqiuMingzhiqi.curioTick} / {@code ShenenJiejie.curioTick}（三者同构）。
     *
     * <p>Curios 的 {@code curioTick} 本身就是框架回调（不是 Forge 事件订阅），
     * 这里只是把「判定 + 扫描」抽成静态入口 {@link #applyInfectionAura(LivingEntity, ItemStack)}，
     * 方便 S5 在需要时手动补一次。</p>
     */
    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
        LivingEntity entity = slotContext == null ? null : slotContext.entity();
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        if (entity.tickCount % AURA_INTERVAL_TICKS != 0) {
            return;
        }
        Profile profile = profileOf(stack);
        if (profile == null || !matchesRestriction(entity)) {
            return;
        }
        applyAura(entity, profile);
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 虚数侵染光环（纯效果，无派发）。
     *
     * <p><b>(调用点, 触发条件)</b>：Curios {@code curioTick} 每 20 tick 一次（本类已接）；
     * 也可由 S5 在任意「佩戴者需要补光环」的时机手动调用（服务端、佩戴者存活、手持霰弹枪）。
     * 本方法自身只做服务端与存活检查。</p>
     *
     * <p>扫描 {@code AABB(host.blockPosition()).inflate(radius)} 内的 {@link LivingEntity}，
     * 排除自己、玩家、非玩家佩戴者、已死亡实体，再做一次真实距离判定
     * （方块 AABB 会覆盖严格半径外的边角）。施加走
     * {@link ImaginaryConversionHelper#applyInfection(LivingEntity, LivingEntity, int, int)}。</p>
     */
    public static void applyInfectionAura(@Nullable LivingEntity host, @Nullable ItemStack stack) {
        if (host == null || stack == null || stack.isEmpty()) {
            return;
        }
        if (host.level().isClientSide() || host.isDeadOrDying()) {
            return;
        }
        Profile profile = profileOf(stack);
        if (profile == null) {
            return;
        }
        applyAura(host, profile);
    }

    private static void applyAura(LivingEntity host, Profile profile) {
        double radius = Math.max(0.0D, profile.auraRadius().getAsDouble());
        if (radius <= 0.0D) {
            return;
        }
        int level = Math.max(1, (int) Math.round(profile.infectionLevel().getAsDouble()));
        int duration = Math.max(1, (int) Math.round(profile.infectionDurationSeconds().getAsDouble()));
        double radiusSq = radius * radius;
        List<LivingEntity> targets = host.level().getEntitiesOfClass(LivingEntity.class,
                new AABB(host.blockPosition()).inflate(radius),
                candidate -> candidate != host
                        && !(candidate instanceof Player)
                        && !MaidCompat.isMaid(candidate)
                        && candidate.isAlive()
                        && candidate.distanceToSqr(host) <= radiusSq);
        for (LivingEntity target : targets) {
            ImaginaryConversionHelper.applyInfection(target, host, level, duration);
        }
    }

    /**
     * special 档的枪伤转虚数判定 —— 旧 {@code ShenenJiejie.onGunHurtPre}。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}（HIGH，由
     * {@link ImaginaryConversionHelper} 的转伤门统一调用）—— 服务端、攻击者佩戴
     * {@code shenen_jiejie} 档。</p>
     *
     * <p><b>不判枪种</b>：旧 {@code ShenenJiejie.onGunHurtPre} 只判「佩戴」，本实现一致 ——
     * 本方法里<b>没有</b>任何武器判定（{@code getWeaponTypeRestriction()} 只约束属性声明通道）。</p>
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

    // ================================================================== tooltip

    /**
     * 效果文案对齐 TCC 1.5.7 的 {@code WangshiDeKuqiu} / {@code WangshiDeKuqiuMingzhiqi} /
     * {@code ShenenJiejie}：紧跟头部、不加前导空行；三档共用金色「范围内非玩家实体每秒受到虚数侵染」，
     * 仅 T3 神恩结界多一行金色「伤害转化为虚数伤害」。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            builder.line(Component.translatable("item.xlvergilbaubles.discipline.key_effect",
                    (int) profile.auraRadius().getAsDouble(),
                    (int) profile.infectionLevel().getAsDouble()).withStyle(ChatFormatting.GOLD));
            if (profile.convertsGunDamage()) {
                builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                        .withStyle(ChatFormatting.GOLD));
            }
            builder.blank();
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
