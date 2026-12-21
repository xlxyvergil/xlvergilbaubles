package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.util.AimChargeTracker;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「七雷」系列（{@link #SERIES} = {@code seven_thunders_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档三个类：{@code SevenThunders}（T1）、{@code SevenThundersThunderSeen}（T2）、
 * {@code JudgementKey}（T3）。三者都是<b>狙击枪爆头驱动</b>，只差数值与「额外效果」：</p>
 * <ul>
 *   <li>T1 只有常驻属性：爆头倍率（ADDITION）+ 暴击率/暴击伤害（MULTIPLY_BASE）。</li>
 *   <li>T2 属性相同，另外爆头命中按 {@code procChance} 概率追加
 *       {@code 目标最大生命 × extraHpDamage} 的溅射，溅射量再乘开镜蓄力增幅。</li>
 *   <li>T3 属性只留暴击两条，但枪伤整体转虚数（转伤门），爆头命中按 {@code procChance}
 *       概率溅射 {@code 爆头后单发伤害 × directDamagePercent}，并再按 {@code collapseProcChance}
 *       概率施加虚数崩解。</li>
 * </ul>
 *
 * <p><b>属性声明全档兜底</b>：{@code HEADSHOT_MULTIPLIER} 在 T3 没有（旧工程裁决之键不声明），
 * 但本类仍然对三档都声明该 UUID —— T3 声明 {@code 0.0}。声明引擎只增改、从不删除本次未声明的
 * UUID，用 {@code removeModifier} 表达「这一档没有该属性」在声明收集模式下是空操作，
 * 会把上一档的数值留在属性面板上。</p>
 *
 * <p><b>事件折叠</b>（本类不写任何 {@code @SubscribeEvent}）：</p>
 * <ul>
 *   <li>{@link #shouldConvert(EntityHurtByGunEvent.Pre)}：T3 的 {@code Pre} 转伤门，
 *       已在静态块登记到 {@link ImaginaryConversionHelper#registerConversionGate}。</li>
 *   <li>{@link #shouldProc} / {@link #computeSplashAmount} / {@link #splashRadius} /
 *       {@link #shouldCollapse}：T2/T3 的 {@code Post} + {@code EntityKillByGunEvent} 判定与数值，
 *       由 S5 分派器调用并交给 {@code SplashMagic}。<b>本类不做范围查询与伤害派发</b>。</li>
 *   <li>{@link #computeAimAmp}：开镜蓄力增幅的纯函数（S5 提供连续开镜 tick 数）。</li>
 * </ul>
 */
public class SevenThunders extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "seven_thunders_tdk";

    private static final String VARIANT_SEVEN_THUNDERS = "seven_thunders";
    private static final String VARIANT_THUNDER_SEEN = "seven_thunders_thunder_seen";
    private static final String VARIANT_JUDGEMENT_KEY = "judgement_key";

    static {
        // 旧 JudgementKey.onGunHurtPre：手持狙击枪时把这一发枪伤转成虚数伤害
        ImaginaryConversionHelper.registerConversionGate(SevenThunders::shouldConvert);
    }

    // ------------------------------------------------------------------ 每变体一份档案

    /**
     * 一个档位的全部差异点。没有该效果的档位对应字段为 {@code null}（而不是 0），
     * 便于把「这一档没有这个效果」与「配置成 0」区分开。
     *
     * @param headshotMultiplier  爆头倍率加成，{@code null} 表示本档声明 0.0（T3）
     * @param procChance          额外效果触发概率，{@code null} 表示本档没有概率效果（T1）
     * @param extraHpDamage       生命值比例伤害的占比（仅 T2）
     * @param directDamagePercent 溅射伤害占爆头后单发伤害的比例（仅 T3）
     * @param collapseProcChance  崩解触发概率（仅 T3）
     */
    private record Profile(String variantId,
                           @Nullable DoubleSupplier headshotMultiplier,
                           DoubleSupplier critChance,
                           DoubleSupplier critDamage,
                           @Nullable DoubleSupplier procChance,
                           @Nullable DoubleSupplier extraHpDamage,
                           @Nullable DoubleSupplier directDamagePercent,
                           @Nullable DoubleSupplier collapseProcChance,
                           DoubleSupplier splashRadius,
                           DoubleSupplier aimTimeToMax,
                           DoubleSupplier aimMaxAmp,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile SEVEN_THUNDERS = new Profile(VARIANT_SEVEN_THUNDERS,
            () -> XlvbConfig.SEVEN_THUNDERS_HEADSHOT_MULTIPLIER.get(),
            () -> XlvbConfig.SEVEN_THUNDERS_CRIT_CHANCE.get(),
            () -> XlvbConfig.SEVEN_THUNDERS_CRIT_DAMAGE.get(),
            null,
            null,
            null,
            null,
            () -> 0.0D,
            () -> XlvbConfig.SEVEN_THUNDERS_AIM_TIME_TO_MAX.get(),
            () -> XlvbConfig.SEVEN_THUNDERS_AIM_MAX_AMP.get(),
            ChatFormatting.GOLD);

    private static final Profile THUNDER_SEEN = new Profile(VARIANT_THUNDER_SEEN,
            () -> XlvbConfig.SEVEN_THUNDERS_THUNDER_SEEN_HEADSHOT_MULTIPLIER.get(),
            () -> XlvbConfig.SEVEN_THUNDERS_THUNDER_SEEN_CRIT_CHANCE.get(),
            () -> XlvbConfig.SEVEN_THUNDERS_THUNDER_SEEN_CRIT_DAMAGE.get(),
            () -> XlvbConfig.SEVEN_THUNDERS_THUNDER_SEEN_PROC_CHANCE.get(),
            () -> XlvbConfig.SEVEN_THUNDERS_THUNDER_SEEN_EXTRA_HP_DAMAGE.get(),
            null,
            null,
            () -> XlvbConfig.SEVEN_THUNDERS_THUNDER_SEEN_SPLASH_RADIUS.get(),
            () -> XlvbConfig.SEVEN_THUNDERS_THUNDER_SEEN_AIM_TIME_TO_MAX.get(),
            () -> XlvbConfig.SEVEN_THUNDERS_THUNDER_SEEN_AIM_MAX_AMP.get(),
            ChatFormatting.AQUA);

    private static final Profile JUDGEMENT_KEY = new Profile(VARIANT_JUDGEMENT_KEY,
            null,
            () -> XlvbConfig.JUDGEMENT_KEY_CRIT_CHANCE.get(),
            () -> XlvbConfig.JUDGEMENT_KEY_CRIT_DAMAGE.get(),
            () -> XlvbConfig.JUDGEMENT_KEY_PROC_CHANCE.get(),
            null,
            () -> XlvbConfig.JUDGEMENT_KEY_DIRECT_DAMAGE_PERCENT.get(),
            () -> XlvbConfig.JUDGEMENT_KEY_COLLAPSE_PROC_CHANCE.get(),
            () -> XlvbConfig.JUDGEMENT_KEY_SPLASH_RADIUS.get(),
            () -> XlvbConfig.JUDGEMENT_KEY_AIM_TIME_TO_MAX.get(),
            () -> XlvbConfig.JUDGEMENT_KEY_AIM_MAX_AMP.get(),
            ChatFormatting.RED);

    private static final List<Profile> PROFILES = List.of(SEVEN_THUNDERS, THUNDER_SEEN, JUDGEMENT_KEY);

    public SevenThunders(Properties properties) {
        super(properties, "judgement_key", "seven_thunders", "seven_thunders_thunder_seen");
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

    /** 取佩戴者的档位档案；未佩戴本物品返回 {@code null}。 */
    @Nullable
    private static Profile profileOfWearer(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof SevenThunders);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    // ================================================================== 属性（声明通道）

    /**
     * 三档都声明同样三条属性；不生效的档位声明 {@code 0.0}（见类 javadoc「属性声明全档兜底」）。
     *
     * <p>旧工程里属性只在「手持狙击枪」时生效（{@code matchesRestriction}），这里保持同一语义：
     * 换枪不满足限制时把三条都改写成 0.0，而不是摘掉。</p>
     */
        @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        Profile profile = xlProfileOf(self);
        if (profile == null) {
            return;
        }
        if (profile.headshotMultiplier() != null) {
            sink.add(AttributeHelper.HEADSHOT_MULTIPLIER, AttributeModifier.Operation.ADD_VALUE,
                    profile.headshotMultiplier().getAsDouble(), "headshot_multiplier");
        }
        sink.add(AttributeHelper.CRIT_CHANCE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                profile.critChance().getAsDouble(), "crit_chance");
        sink.add(AttributeHelper.CRIT_DAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                profile.critDamage().getAsDouble(), "crit_damage");
    }

    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, ItemVariantDefinition definition) {
        // 爆头倍率/暴击率/暴击伤害均为常驻配置属性，已交给原生通道。
    }

    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, AttributeHelper.HEADSHOT_MULTIPLIER,
                    uuidFor(profile.variantId(), AttributeHelper.HEADSHOT_MULTIPLIER));
            AttributeHelper.removeModifier(entity, AttributeHelper.CRIT_CHANCE,
                    uuidFor(profile.variantId(), AttributeHelper.CRIT_CHANCE));
            AttributeHelper.removeModifier(entity, AttributeHelper.CRIT_DAMAGE,
                    uuidFor(profile.variantId(), AttributeHelper.CRIT_DAMAGE));
        }
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("sniper");
    }

    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 是否佩戴本系列任一档。
     *
     * <p><b>(调用点, 条件)</b>：两个调用点 —— 服务端 {@code AimChargeTracker#countsFor} 的 tick 短路
     * （不佩戴就不必去读 TACZ 的开镜同步值），与客户端 HUD {@code RavenKeyChargeHud#tick} 的蓄力显示。
     * 其它入口（{@link #shouldConvert} / {@link #shouldProc} / {@link #computeAimAmp} 等）内部已自查档位，
     * 不走本方法。</p>
     *
     * <p>与 {@code HeavenFireJudgment#isSeriesWorn} 同一写法：一次 {@code CurioSearchHelper} 快照查询，
     * 只判「是不是本系列的物品」，不看变体是否有效（无效变体在数值入口里会返回 0）。</p>
     */
    public static boolean isSeriesWorn(@Nullable LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof SevenThunders);
        return worn != null && !worn.isEmpty();
    }

    /**
     * 佩戴者所戴档位的「开镜蓄力到达满增幅所需秒数」（{@code aimTimeToMax}）。
     *
     * <p><b>为什么单独开一个出口</b>：{@link #computeAimAmp} 在客户端直接返回 0
     * （服务端权威的数值不该在客户端算），而 HUD 只需要这个<b>配置值</b>来画条。
     * 本方法不判侧、不判枪种，取不到档位（未佩戴 / 无效变体）返回 0。
     * 数值来源仍是 {@link XlvbConfig} 的文件项，不读不写任何新键。</p>
     */
    public static double aimTimeToMax(@Nullable LivingEntity entity) {
        Profile profile = profileOfWearer(entity);
        if (profile == null) {
            return 0.0D;
        }
        return Math.max(0.0D, profile.aimTimeToMax().getAsDouble());
    }

    /**
     * 佩戴者档位的 {@code aimTimeToMax} 在配置里的 TOML 路径（{@code "judgement_key.aimTimeToMax"}）。
     *
     * <p>变体档案的 {@code variantId} 与配置文件里的段名一致（{@code seven_thunders} /
     * {@code seven_thunders_thunder_seen} / {@code judgement_key}），所以路径可以由档案直接拼出来，
     * 不需要在客户端另抄一张表。未佩戴时返回 {@code null}，调用方据此跳过同步值读取。</p>
     */
    @Nullable
    public static String aimTimeToMaxConfigPath(@Nullable LivingEntity entity) {
        Profile profile = profileOfWearer(entity);
        return profile == null ? null : profile.variantId() + ".aimTimeToMax";
    }

    /**
     * 佩戴者档位的「满蓄力伤害增幅」（{@code aimMaxAmp}）；实际伤害倍率是 {@code 1 + 增幅 × 蓄力比例}。
     * HUD 只读这个配置值来显示与结算一致的倍率，不在客户端自行计算服务端伤害。
     */
    public static double aimMaxAmp(@Nullable LivingEntity entity) {
        Profile profile = profileOfWearer(entity);
        if (profile == null) {
            return 0.0D;
        }
        return Math.max(0.0D, profile.aimMaxAmp().getAsDouble());
    }

    /** 佩戴者档位的 {@code aimMaxAmp} 在已同步 TOML 里的路径，例如 {@code judgement_key.aimMaxAmp}。 */
    @Nullable
    public static String aimMaxAmpConfigPath(@Nullable LivingEntity entity) {
        Profile profile = profileOfWearer(entity);
        return profile == null ? null : profile.variantId() + ".aimMaxAmp";
    }

    /**
     * T3 的枪伤转虚数判定 —— 旧 {@code JudgementKey.onGunHurtPre} 的条件。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}（HIGH，由
     * {@code XlvbImaginaryHandler} 统一调用转伤门）—— 服务端、攻击者佩戴 {@code judgement_key} 档、
     * 手持狙击枪。</p>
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
        if (profile == null || !VARIANT_JUDGEMENT_KEY.equals(profile.variantId())) {
            return false;
        }
        return GunTypeChecker.isHoldingSniper(attacker);
    }

    /**
     * 本次爆头命中是否触发本档的额外效果（T2 的生命值比例溅射 / T3 的范围溅射）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} 与
     * {@code EntityKillByGunEvent}（{@code EventPriority.LOWEST}）—— 服务端、攻击者佩戴本系列、
     * 手持狙击枪、{@code headShot == true}、且随机数落在本档 {@code procChance} 内。
     * T1 没有概率效果，恒返回 {@code false}。</p>
     *
     * <p>注意：本方法<b>含一次随机掷骰</b>，一次命中只应调用一次；随后用
     * {@link #computeSplashAmount} / {@link #splashRadius} 取数值。</p>
     */
    public static boolean shouldProc(@Nullable LivingEntity attacker, @Nullable LivingEntity target,
                                     boolean headshot) {
        if (attacker == null || attacker.level().isClientSide()) {
            return false;
        }
        // 不判 isDeadOrDying：Kill 路径（EntityKillByGunEvent）传进来的目标必然已濒死，
        // 旧实现 T2/T3 都专门为 Kill 挂同一套 handleHit，致死命中同样要结算溅射。
        if (!headshot || target == null) {
            return false;
        }
        if (!GunTypeChecker.isHoldingSniper(attacker)) {
            return false;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null || profile.procChance() == null) {
            return false;
        }
        return attacker.getRandom().nextDouble() < profile.procChance().getAsDouble();
    }

    /**
     * 本档的溅射伤害数值（不含范围查询与派发，交给 S5 的 {@code SplashMagic}）。
     *
     * <p>口径逐条对齐旧实现：</p>
     * <ul>
     *   <li>T2：{@code extra = round(目标最大生命 × extraHpDamage, 4 位)}，溅射量 = {@code extra × (1 + amp)}。</li>
     *   <li>T3：{@code 面板伤害(狙击) × headshotMultiplier × directDamagePercent × (1 + amp)}，
     *       与旧 {@code JudgementKey} 第 98 / 105 行一致。</li>
     * </ul>
     *
     * @param headshotMultiplier 事件的 {@code getHeadshotMultiplier()}（T2 不用，T3 参与计算）
     * @param aimAmp             开镜蓄力增幅，取 {@link #computeAimAmp}（未开镜传 0）
     */
    public static float computeSplashAmount(@Nullable LivingEntity attacker, @Nullable LivingEntity target,
                                            double headshotMultiplier, double aimAmp) {
        if (attacker == null || target == null) {
            return 0.0F;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return 0.0F;
        }
        double amp = Math.max(0.0D, aimAmp);
        if (profile.extraHpDamage() != null) {
            double ratio = Math.max(0.0D, Math.min(1.0D, profile.extraHpDamage().getAsDouble()));
            if (ratio <= 0.0D) {
                return 0.0F;
            }
            double extra = Math.round(target.getMaxHealth() * ratio * 10000.0D) / 10000.0D;
            return (float) (extra * (1.0D + amp));
        }
        if (profile.directDamagePercent() != null) {
            double percent = Math.max(0.0D, Math.min(1.0D, profile.directDamagePercent().getAsDouble()));
            if (percent <= 0.0D) {
                return 0.0F;
            }
            double panel = GunTypeChecker.getMainHandGunDamage(attacker, GunTypeChecker.SNIPER_GUN_TYPES);
            double damage = panel * headshotMultiplier * percent * (1.0D + amp);
            return (float) (Math.round(damage * 10000.0D) / 10000.0D);
        }
        return 0.0F;
    }

    /** 本档的溅射半径（格）；没有溅射的档位（T1）返回 0。 */
    public static double splashRadius(@Nullable LivingEntity attacker) {
        Profile profile = profileOfWearer(attacker);
        if (profile == null || profile.procChance() == null) {
            return 0.0D;
        }
        return Math.max(0.0D, profile.splashRadius().getAsDouble());
    }

    /**
     * T3 的崩解判定 —— 旧 {@code JudgementKey} 第 110–116 行（目标已死则不施加）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post} /
     * {@code EntityKillByGunEvent}（LOWEST），爆头 + 狙击 + 佩戴 {@code judgement_key}、
     * 目标仍存活、随机数落在 {@code collapseProcChance} 内。命中后由 S5 调
     * {@code XlvbImaginaryHandler.applyCollapse(target, attacker)}。</p>
     */
    public static boolean shouldCollapse(@Nullable LivingEntity attacker, @Nullable LivingEntity target,
                                         boolean headshot) {
        if (attacker == null || attacker.level().isClientSide()) {
            return false;
        }
        if (!headshot || target == null || target.isDeadOrDying()) {
            return false;
        }
        if (!GunTypeChecker.isHoldingSniper(attacker)) {
            return false;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null || profile.collapseProcChance() == null) {
            return false;
        }
        return attacker.getRandom().nextDouble() < profile.collapseProcChance().getAsDouble();
    }

    /**
     * 开镜蓄力增幅的纯函数：{@code maxAmp × clamp(整秒开镜时长 ÷ timeToMax, 0, 1)}。
     *
     * <p><b>tick 数的来源</b>：{@code com.xlxyvergil.xlvergilbaubles.util.AimChargeTracker}
     * （服务端权威，每 tick 读 TACZ 的 {@code IGunOperator#getSynIsAiming()} 累加，松镜/命中即清零）。
     * 本方法保持纯函数，不自行计时。</p>
     *
     * <p><b>按整秒跳档</b>：与旧 {@code RavenKeyAimHandler}:105-110 一致，秒数是<b>整数除法</b>
     * {@code ticks / 20}（不足 1 秒按 0 秒算，每满 20 tick 才升一档），再除以 {@code timeToMax}。
     * 不要改成 {@code ticks / 20.0} —— 连续取值会让 0~满蓄之间全程偏高
     * （8 秒档 159 tick：阶梯 0.875 / 连续 0.994）。</p>
     *
     * @param continuousAimTicks 连续开镜的 tick 数（未开镜传 0）
     */
    public static double computeAimAmp(@Nullable LivingEntity attacker, int continuousAimTicks) {
        if (attacker == null || attacker.level().isClientSide() || continuousAimTicks <= 0) {
            return 0.0D;
        }
        if (!GunTypeChecker.isHoldingSniper(attacker)) {
            return 0.0D;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return 0.0D;
        }
        double timeToMax = profile.aimTimeToMax().getAsDouble();
        double maxAmp = profile.aimMaxAmp().getAsDouble();
        if (timeToMax <= 0.0D || maxAmp <= 0.0D) {
            return 0.0D;
        }
        // 按整秒跳档：整数除法，与旧实现一致
        int elapsedSeconds = continuousAimTicks / 20;
        double ratio = Math.max(0.0D, Math.min(1.0D, elapsedSeconds / timeToMax));
        return maxAmp * ratio;
    }

    /**
     * Pre 事件：开镜蓄力增幅作用于本发子弹的基础伤害（旧 {@code RavenKeyAimHandler#onGunHurtPre}）。
     *
     * <p>旧实现三档共用：{@code EntityHurtByGunEvent.Pre} 里 {@code baseAmount × (1 + amp)}。
     * 本方法由 {@code XlvbGunEvents#onGunHurtPreBonuses}（Pre LOW）调用；开镜 tick 从
     * {@link AimChargeTracker} 读取——Pre 先于 Post/Kill 的 {@code dispatchGunAftermath} 清零，
     * 所以读到的是本次命中前的蓄力值。</p>
     *
     * @return 是否改写了伤害
     */
    public static boolean applyAimDamage(@Nullable EntityHurtByGunEvent.Pre event) {
        if (event == null) {
            return false;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide()) {
            return false;
        }
        if (!GunTypeChecker.isHoldingSniper(attacker)) {
            return false;
        }
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return false;
        }
        int aimTicks = attacker instanceof Player player ? AimChargeTracker.chargeTicks(player) : 0;
        double amp = computeAimAmp(attacker, aimTicks);
        if (amp <= 0.0D) {
            return false;
        }
        event.setBaseAmount(event.getBaseAmount() * (float) (1.0D + amp));
        return true;
    }

    // ================================================================== tooltip

    /**
     * 效果文案逐行对齐 TCC 1.5.7 的 {@code SevenThunders} / {@code SevenThundersThunderSeen} /
     * {@code JudgementKey} 三个类的 appendHoverText：句式、占位符、颜色与顺序均照搬上游，
     * 数值仍读本模组同名的配置项。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile != null) {
            TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
            if (profile == SEVEN_THUNDERS) {
                // T1 涤罪七雷：爆头倍率 / 暴击率 / 暴击伤害 + 开镜蓄力，金色。
                builder.blank();
                builder.modifierPercent(profile.headshotMultiplier().getAsDouble(), "%.0f%%",
                        AttributeHelper.HEADSHOT_MULTIPLIER.value().getDescriptionId(), ChatFormatting.GOLD);
                builder.modifierPercent(profile.critChance().getAsDouble(), "%.0f%%",
                        AttributeHelper.CRIT_CHANCE.value().getDescriptionId(), ChatFormatting.GOLD);
                builder.modifierPercent(profile.critDamage().getAsDouble(), "%.0f%%",
                        AttributeHelper.CRIT_DAMAGE.value().getDescriptionId(), ChatFormatting.GOLD);
                appendRavenAimAmp(builder, profile, ChatFormatting.GOLD);
                builder.blank();
            } else if (profile == THUNDER_SEEN) {
                // T2 涤罪七雷·雷鸣见：三条属性 + 爆头概率追加最大生命比例伤害 + 溅射 + 开镜蓄力，白色。
                builder.blank();
                builder.modifierPercent(profile.headshotMultiplier().getAsDouble(), "%.0f%%",
                        AttributeHelper.HEADSHOT_MULTIPLIER.value().getDescriptionId(), ChatFormatting.WHITE);
                builder.modifierPercent(profile.critChance().getAsDouble(), "%.0f%%",
                        AttributeHelper.CRIT_CHANCE.value().getDescriptionId(), ChatFormatting.WHITE);
                builder.modifierPercent(profile.critDamage().getAsDouble(), "%.0f%%",
                        AttributeHelper.CRIT_DAMAGE.value().getDescriptionId(), ChatFormatting.WHITE);
                String headshot = String.format("%.0f", profile.headshotMultiplier().getAsDouble() * 100.0D);
                String critChance = String.format("%.0f", profile.critChance().getAsDouble() * 100.0D);
                String critDamage = String.format("%.0f", profile.critDamage().getAsDouble() * 100.0D);
                String proc = String.format("%.0f", profile.procChance().getAsDouble() * 100.0D);
                String extraHp = String.format("%.0f", profile.extraHpDamage().getAsDouble() * 100.0D);
                builder.line(Component.translatable("item.xlvergilbaubles.seven_thunders_thunder_seen.special.line1",
                        headshot, critChance, critDamage, proc, extraHp).withStyle(ChatFormatting.WHITE));
                builder.line(Component.translatable("item.xlvergilbaubles.seven_thunders_thunder_seen.special.line2",
                        headshot, critChance, critDamage, proc, extraHp).withStyle(ChatFormatting.WHITE));
                builder.line(Component.translatable("item.xlvergilbaubles.seven_thunders_thunder_seen.special.line3",
                        headshot, critChance, critDamage, proc, extraHp).withStyle(ChatFormatting.WHITE));
                appendRavenSplash(builder, profile, ChatFormatting.WHITE);
                appendRavenAimAmp(builder, profile, ChatFormatting.WHITE);
                builder.blank();
            } else if (profile == JUDGEMENT_KEY) {
                // T3 裁决之键：暴击率 / 暴击伤害（红色）+ 转虚数 + 爆头溅射 + 开镜蓄力 + 必定崩解。
                builder.blank();
                builder.modifierPercent(profile.critChance().getAsDouble(), "%.0f%%",
                        AttributeHelper.CRIT_CHANCE.value().getDescriptionId(), ChatFormatting.RED);
                builder.modifierPercent(profile.critDamage().getAsDouble(), "%.0f%%",
                        AttributeHelper.CRIT_DAMAGE.value().getDescriptionId(), ChatFormatting.RED);
                builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("item.xlvergilbaubles.judgement_key.special.line1")
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("item.xlvergilbaubles.judgement_key.special.line2")
                        .withStyle(ChatFormatting.RED));
                builder.line(Component.translatable("item.xlvergilbaubles.judgement_key.special.line3")
                        .withStyle(ChatFormatting.RED));
                appendRavenSplash(builder, profile, ChatFormatting.RED);
                appendRavenAimAmp(builder, profile, ChatFormatting.RED);
                builder.blank();
                builder.line(Component.translatable("tooltip.xlvergilbaubles.always_imaginary_collapse")
                        .withStyle(ChatFormatting.RED));
            }
        }
        // 父类负责「绑定后可卸性」那行（需要崩坏结晶时才加），必须放在最后
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }

    /** 开镜蓄力四行（上游 {@code tcc.tooltip.raven_aim_amp.line1..4}）。 */
    private static void appendRavenAimAmp(TooltipBuilder builder, Profile profile, ChatFormatting style) {
        String time = String.format("%.1f", profile.aimTimeToMax().getAsDouble());
        String amp = String.format("%.0f", profile.aimMaxAmp().getAsDouble() * 100.0D);
        builder.line(Component.translatable("tooltip.xlvergilbaubles.raven_aim_amp.line1", time, amp).withStyle(style));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.raven_aim_amp.line2", time, amp).withStyle(style));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.raven_aim_amp.line3", time, amp).withStyle(style));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.raven_aim_amp.line4", time, amp).withStyle(style));
    }

    /** 爆头溅射三行（上游 {@code tcc.tooltip.raven_splash.line1..3}），半径取档位配置。 */
    private static void appendRavenSplash(TooltipBuilder builder, Profile profile, ChatFormatting style) {
        String radius = String.format("%.0f", profile.splashRadius().getAsDouble());
        builder.line(Component.translatable("tooltip.xlvergilbaubles.raven_splash.line1", radius).withStyle(style));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.raven_splash.line2", radius).withStyle(style));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.raven_splash.line3", radius).withStyle(style));
    }
}
