package com.xlxyvergil.xlvergilbaubles.items;

import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.config.common.AmmoConfig;
import com.tacz.guns.entity.EntityKineticBullet;
import com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.registry.LibMobEffects;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.util.LibEffectValues;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 神之键「天火」系列（{@link #SERIES} = {@code heaven_fire_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档三个类：{@code HeavenFireJudgment}（T1）、{@code HeavenFireApocalypse}（T2）、
 * {@code HeavenFireApocalypseEndless}（special）。三者都<b>只认手枪</b>（{@code pistol}），
 * 差别在于「以生命值换伤害」的三段递进：</p>
 * <ul>
 *   <li>T1 裁决：生命值高于 40% 时常驻枪伤、每开一枪扣当前生命并给<b>自己</b>挂天火流血
 *       （旧实现的流血施加在攻击者身上，不是目标 —— 已按旧实现保留）。</li>
 *   <li>T2 天启：<b>满血</b>时常驻枪伤 + 爆伤，开火后把生命透支到配置比例（默认只留 1%，
 *       最少留 1 点）、施加天启延迟，并给半径内所有玩家（含自己）天启增益。</li>
 *   <li>special 天启·无尽：只要拿手枪就常驻枪伤（另加虚数抗性转化）+ 爆伤，枪伤整体转虚数，
 *       命中必定追加虚数崩解，并给半径内玩家更高等级的天启增益。</li>
 * </ul>
 *
 * <p><b>与旧实现的关键差异（有意）</b>：旧 T1/T2 用 {@code removeModifiers} 表达「生命值不满足条件，
 * 这一档没有属性」，并要求外部 {@code HeavenFireHealthListener} 在受伤/回血时重新判定。
 * 但生命值每 tick 都在变，属性却只在装备变更时重算：掉血后本应消失的加成会一直留着，回满也不会
 * 自动恢复。所以「跟随生命值变化」的那部分<b>完全不走属性通道</b> —— 本类不再声明
 * {@code BULLET_GUNDAMAGE} / {@code EXPLOSION_DAMAGE} / {@code IGNITE} 这三条属性，改为在命中事件里
 * 用<b>事件时刻</b>的生命值现场判定（{@link #applyVariantHitBonuses} / {@link #applyVariantExplosionBonus}），
 * 不再依赖任何属性缓存或 tick 轮询。</p>
 *
 * <p><b>效果不在本工程注册</b>：{@code heaven_fire_bleeding} / {@code heaven_fire_apocalypse_buff} /
 * {@code heaven_fire_apocalypse_delay} 已搬进 tcclib（{@link LibMobEffects}），这里只施加、不定义。</p>
 *
 * <p><b>事件折叠</b>（本类不写任何 {@code @SubscribeEvent}）：</p>
 * <ul>
 *   <li>{@link #shouldConvert(EntityHurtByGunEvent.Pre)}：special 档的转伤门，已在静态块登记到
 *       {@link ImaginaryConversionHelper#registerConversionGate}。</li>
 *   <li>{@link #applyBurningBonus(EntityHurtByGunEvent.Pre)}：燃烧目标枪伤加成（旧
 *       {@code HeavenFireBurningBonusHandler}），S5 在 {@code EventPriority.LOW} 调用。</li>
 *   <li>{@link #applyVariantHitBonuses(EntityHurtByGunEvent.Pre)}：三档的枪伤 / 点燃加成，
 *       同一个 {@code LOW} 处理器里紧接燃烧加成之后调用（现场判定生命值门）。</li>
 *   <li>{@link #applyVariantExplosionBonus(LivingIncomingDamageEvent)}：三档的爆伤加成。TACZ 的弹药爆炸
 *       不经过枪械事件，只能在这里改（S5 的 {@code XlvbGunEvents} 里有对应入口）。</li>
 *   <li>{@link #applyJudgmentAftermath} / {@link #applyApocalypseAftermath} /
 *       {@link #applyEndlessAftermath}：{@code Post} 后的后效，S5 按档位分派。</li>
 * </ul>
 */
public class HeavenFireJudgment extends XlBoundCurioItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/curio_variants/*.json} 的 series 一致。 */
    public static final String SERIES = "heaven_fire_tdk";

    private static final String VARIANT_JUDGMENT = "heaven_fire_judgment";
    private static final String VARIANT_APOCALYPSE = "heaven_fire_apocalypse";
    private static final String VARIANT_ENDLESS = "heaven_fire_apocalypse_endless";

    /** 夏日海滩系列 T2「梵天百兽」的变体路径：佩戴它时天启的扣血比例被减免。 */
    private static final String BRAHMA_BEASTS_VARIANT = "brahma_beasts";

    /**
     * IGNITE 加成硬编码 +2.0：{@code taa:ignitefire} 是 RangedAttribute、默认 1.0、范围 0.01~3.0，
     * 旧三档都写死 2.0（&gt;= 2.0 才点燃），旧实现也没有配置键，故保持一致。
     *
     * <p>属性删除后本常量<b>不再参与任何判定</b>，只作为 {@link #igniteSeconds} 等价推导里的历史值保留
     * （旧的「+2 点燃效果」tooltip 行已改成行为文案）。</p>
     */
    private static final double IGNITE_BONUS = 2.0D;

    /** T1 生效门：生命值比例 &gt; 0.4（旧 {@code healthPercentage > 0.4F}）。 */
    private static final double JUDGMENT_HEALTH_GATE = 0.4D;

    /** 档位档案：该档没有的曲线传 {@code null}，避免为本批不存在的数值编造配置键。 */
    private record Profile(String variantId,
                           @Nullable DoubleSupplier damageBoost,
                           @Nullable DoubleSupplier explosionDamage,
                           @Nullable DoubleSupplier healthCost,
                           @Nullable IntSupplier bleedingSeconds,
                           @Nullable DoubleSupplier nearbyRadius,
                           @Nullable IntSupplier nearbyPotionAmplifier,
                           @Nullable IntSupplier nearbyDurationSeconds,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile JUDGMENT = new Profile(VARIANT_JUDGMENT,
            () -> XlvbConfig.HEAVEN_FIRE_JUDGMENT_DAMAGE_BOOST.get(),
            null,
            () -> XlvbConfig.HEAVEN_FIRE_JUDGMENT_HEALTH_COST.get(),
            () -> XlvbConfig.HEAVEN_FIRE_JUDGMENT_BLEEDING_DURATION_SECONDS.get(),
            null,
            null,
            null,
            ChatFormatting.GOLD);

    private static final Profile APOCALYPSE = new Profile(VARIANT_APOCALYPSE,
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_DAMAGE_BOOST.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_EXPLOSION_DAMAGE.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_HEALTH_COST.get(),
            null,
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_NEARBY_RADIUS.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_NEARBY_POTION_AMPLIFIER.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_NEARBY_DURATION_SECONDS.get(),
            ChatFormatting.RED);

    private static final Profile ENDLESS = new Profile(VARIANT_ENDLESS,
            () -> XlvbConfig.HEAVEN_FIRE_ENDLESS_DAMAGE_BOOST.get(),
            () -> XlvbConfig.HEAVEN_FIRE_ENDLESS_EXPLOSION_DAMAGE.get(),
            null,
            null,
            () -> XlvbConfig.HEAVEN_FIRE_ENDLESS_NEARBY_RADIUS.get(),
            () -> XlvbConfig.HEAVEN_FIRE_ENDLESS_NEARBY_POTION_AMPLIFIER.get(),
            () -> XlvbConfig.HEAVEN_FIRE_ENDLESS_NEARBY_DURATION_SECONDS.get(),
            ChatFormatting.LIGHT_PURPLE);

    private static final List<Profile> PROFILES = List.of(JUDGMENT, APOCALYPSE, ENDLESS);

    static {
        // special 档的枪伤转虚数门：命中前把两段枪伤源换成虚数伤害（旧 onGunHurtPre 的等价折叠）
        ImaginaryConversionHelper.registerConversionGate(HeavenFireJudgment::shouldConvert);
    }

    public HeavenFireJudgment(Properties properties) {
        super(properties, "heaven_fire_apocalypse", "heaven_fire_apocalypse_endless", "heaven_fire_judgment");
    }

    // ================================================================== 档位解析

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
                stack -> stack.getItem() instanceof HeavenFireJudgment);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return xlProfileOf(worn);
    }

    /** 修饰符名用的键，例如 {@code xlvergilbaubles.heaven_fire_judgment.damage_boost}。 */
    private static String nameOf(Profile profile, String suffix) {
        return "xlvergilbaubles." + profile.variantId() + "." + suffix;
    }

    private static String fmtPercent(double ratio) {
        return String.format("%.0f", ratio * 100.0D);
    }

    /** 生命值比例（满血 = 1.0）；最大生命非正时按 1.0 处理（避免除零）。 */
    private static double healthRatio(LivingEntity entity) {
        float maxHealth = entity.getMaxHealth();
        if (maxHealth <= 0.0F) {
            return 1.0D;
        }
        return entity.getHealth() / (double) maxHealth;
    }

    /** 逐档的生命值门：T1 &gt; 40%，T2 满血，special 无门。 */
    private static boolean healthGateSatisfied(Profile profile, LivingEntity entity) {
        if (profile == JUDGMENT) {
            return healthRatio(entity) > JUDGMENT_HEALTH_GATE;
        }
        if (profile == APOCALYPSE) {
            return healthRatio(entity) >= 1.0D;
        }
        return true;
    }

    // ================================================================== 属性（事件期现场判定）

    /**
     * 三档的枪伤加成倍率（{@code damageBoost}，special 档再加「虚数抗性 × 每点转化率」）。
     *
     * <p><b>与旧属性的等价推导</b>：旧实现在 {@code BULLET_GUNDAMAGE} 上挂
     * {@code AttributeModifier.Operation.ADD_MULTIPLIED_BASE}（值记为 {@code x}），TAA 的
     * {@code PropertyCalculator.calculateDamage} 把它折进每段伤害，即</p>
     * <pre>{@code damage' = damage × (1 + x)}</pre>
     * <p>本方法供 {@link #applyVariantHitBonuses} 在 {@code EntityHurtByGunEvent.Pre} 里改
     * {@code setBaseAmount(base × (1 + x))}：TACZ 只有在 Pre 之后才把 {@code baseAmount} 交给
     * {@code tacAttackEntity}（先按距离分段、再乘爆头倍率），两侧的 {@code (1 + x)} 都乘在同一个
     * 基数的<b>最前面</b>，与后续分段/爆头的乘法可交换，故结果与旧属性版一致
     * （差异仅剩 {@code double → float} 的截断）。</p>
     */
    private static double gunDamageBonus(Profile profile, LivingEntity attacker) {
        double boost = profile.damageBoost() == null ? 0.0D : profile.damageBoost().getAsDouble();
        if (profile == ENDLESS) {
            boost += ImaginaryResistanceHelper.getResistanceValue(attacker)
                    * XlvbConfig.HEAVEN_FIRE_ENDLESS_IMAGINARY_RESISTANCE_DAMAGE_PER_POINT.get() / 100.0D;
        }
        return boost;
    }

    /**
     * 这一枪的点燃时长（秒），取 TACZ 枪数据里的 {@code bullet.ignite_entity_time}。
     *
     * <p><b>旧属性 → 事件的语义换算</b>：{@code taa:ignitefire} 是个开关，TAA 的
     * {@code EntityAttributeHelper.convertDoubleToBoolean} 以 {@code value >= 2.0} 判真
     * （旧值 {@link #IGNITE_BONUS} = 2.0），为真时 TACZ 把子弹的 {@code igniteEntity} 打开，
     * 命中时自己用弹药数据里的时长点燃。这里直接做「命中时点燃」，
     * 时长取同一份枪数据，等价。</p>
     *
     * <p><b>已知差异（有意）</b>：TAA 还能按属性改 {@code IGNITE_ENTITY_TIME}（附件
     * {@code IgniteModifier}），本实现不叠加该项，时长恒等于枪数据原值。</p>
     */
    private static int igniteSeconds(EntityHurtByGunEvent.Pre event) {
        ResourceLocation gunId = event.getGunId();
        if (gunId == null) {
            return 0;
        }
        return TimelessAPI.getCommonGunIndex(gunId)
                .map(index -> index.getBulletData())
                .map(bulletData -> bulletData.getIgniteEntityTime())
                .orElse(0);
    }

    /** 佩戴中的天火系列饰品栈；没戴返回 {@code null}。 */
    @Nullable
    private static ItemStack wornStack(LivingEntity entity) {
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof HeavenFireJudgment);
        return worn == null || worn.isEmpty() ? null : worn;
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("pistol");
    }

    /**
     * 仍走事件驱动刷新：本类已不声明任何属性，但槽位变更时仍要让 TAA 的 TACZ 缓存失效一次
     * （{@code BaseCurioItem#refreshEffects} 的第二步），避免换装瞬间读到旧的枪械属性快照。
     */
    @Override
    public boolean isEventDriven() {
        return true;
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 是否佩戴本系列任一档。
     *
     * <p><b>(调用点, 条件)</b>：各入口内部已自查，S5 只在需要「系列装备」这一独立判断时使用。</p>
     */
    public static boolean isSeriesWorn(@Nullable LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof HeavenFireJudgment);
        return worn != null && !worn.isEmpty();
    }

    /**
     * 燃烧目标枪伤加成（旧 {@code HeavenFireBurningBonusHandler} 的折叠）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}，
     * {@code EventPriority.LOW} —— 攻击者非空且非客户端、被命中的目标在<b>命中前</b>已经处于燃烧
     * 状态、攻击者佩戴天火系列任一档且手持手枪、配置的加成 &gt; 0。</p>
     *
     * <p>放在 {@code Pre} 而不是 {@code Post} 的理由（沿用旧实现的判据）：{@code Pre} 在子弹点燃
     * 目标之前发布，因此只吃「命中前已存在的火」；三把天火同时佩戴也只结算一次，不会逐件叠乘。</p>
     *
     * @return 是否改写了伤害
     */
    public static boolean applyBurningBonus(EntityHurtByGunEvent.Pre event) {
        if (event == null) {
            return false;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide()) {
            return false;
        }
        Entity target = event.getHurtEntity();
        if (target == null || !target.isOnFire()) {
            return false;
        }
        double bonus = XlvbConfig.HEAVEN_FIRE_BURNING_DAMAGE_BONUS.get();
        if (bonus <= 0.0D) {
            return false;
        }
        if (!isSeriesWorn(attacker) || !GunTypeChecker.isHoldingPistol(attacker)) {
            return false;
        }
        event.setBaseAmount(event.getBaseAmount() * (float) (1.0D + bonus));
        return true;
    }

    /**
     * 三档的枪伤 / 点燃加成（现场判定版，替代旧的三条属性声明）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}，
     * {@code EventPriority.LOW} —— S5 的 {@code XlvbGunEvents} 把它与燃烧加成串在同一个处理器里
     * （燃烧先读、点燃后写，与 TACZ 原生「先判伤害、再点燃目标」的时序一致）；攻击者非空且非客户端、
     * 佩戴本系列任一档、主手枪械类型符合 {@link #getWeaponTypeRestriction()}、
     * 且<b>本事件发生这一刻</b>的生命值满足该档的门（{@link #healthGateSatisfied}）。</p>
     *
     * <p><b>为什么必须在事件里</b>：生命值每 tick 都在变，属性只在装备变更时重算 ——
     * 掉血后本应消失的加成会一直留着，回满也不会自动恢复。</p>
     *
     * <p><b>同一发子弹只改一次</b>：TACZ 对每一发子弹的每一次命中只发一次 {@code Pre}，
     * 且只有 {@code Pre} 有 {@code setBaseAmount}。致死命中的路径同样是
     * Pre →（伤害致死）→ {@code Kill}，而 {@code EntityKillByGunEvent} 没有任何 setter、
     * 也不会再发 {@code Post}，所以这里改完就同时覆盖了致死与非致死两条路径，
     * 不需要（也不应该）在 Post / Kill 里补一次。</p>
     *
     * @return 是否命中了本系列的档位
     */
    public static boolean applyVariantHitBonuses(EntityHurtByGunEvent.Pre event) {
        if (event == null) {
            return false;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide()) {
            return false;
        }
        ItemStack worn = wornStack(attacker);
        if (worn == null || !(worn.getItem() instanceof HeavenFireJudgment item)) {
            return false;
        }
        Profile profile = xlProfileOf(worn);
        if (profile == null || !item.matchesRestriction(attacker)) {
            return false;
        }
        if (!healthGateSatisfied(profile, attacker)) {
            return false;
        }

        double boost = gunDamageBonus(profile, attacker);
        if (boost != 0.0D) {
            event.setBaseAmount(event.getBaseAmount() * (float) (1.0D + boost));
        }

        int seconds = igniteSeconds(event);
        if (seconds > 0 && AmmoConfig.IGNITE_ENTITY.get()) {
            Entity target = event.getHurtEntity();
            if (target != null && target.isAlive()) {
                target.igniteForSeconds((float) (seconds));
            }
        }
        return true;
    }

    /**
     * 三档的爆伤加成（现场判定版）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingIncomingDamageEvent}，{@code EventPriority.NORMAL}
     * —— 伤害源带 {@code minecraft:is_explosion} 标签、<b>直接实体是 TACZ 子弹</b>
     * （{@code ProjectileExplosion} 构造时把 {@code DamageSource} 传了 {@code null}，于是
     * {@code Explosion.getDirectSourceEntity()} 就是子弹本身，射手只能经
     * {@link EntityKineticBullet#getOwner()} 取）、佩戴本系列、主手枪械类型符合、
     * 且<b>本事件这一刻</b>的生命值满足该档的门。</p>
     *
     * <p><b>为什么不能走枪械事件</b>：TACZ 的弹药爆炸在 {@code ProjectileExplosion.explode} 里
     * 逐实体 {@code entity.hurt(...)}，根本不经过 {@code EntityHurtByGunEvent}；爆炸当量
     * {@code power} 是 private final、没有 setter，{@code ExplosionEvent} 也只能取消或改受影响
     * 实体列表。既便宜又能改数值的拦截点只有 {@code LivingIncomingDamageEvent}。</p>
     *
     * <p><b>等价推导</b>：旧 {@code EXPLOSION_DAMAGE} 的 {@code MULTIPLY_BASE x} 让 TAA 把子弹的
     * 爆炸 {@code power} 乘 {@code (1 + x)}；爆炸对单个实体的伤害是 {@code (1 - strength) × power}
     * （{@code ProjectileExplosion}:{@code double damage = 1.0D - strength}）的线性函数，
     * 对 {@code power} 乘 {@code (1 + x)} 与对本笔伤害乘 {@code (1 + x)} 完全等价。</p>
     *
     * <p><b>唯一已知差异（有意）</b>：属性版对爆炸范围内的非生物实体（船、矿车、盔甲架等）同样
     * 生效；事件版只覆盖 {@code LivingEntity}（非生物受伤不发 {@code LivingIncomingDamageEvent}），
     * 对实际玩法无影响。</p>
     *
     * @return 是否改写了伤害
     */
    public static boolean applyVariantExplosionBonus(LivingIncomingDamageEvent event) {
        if (event == null) {
            return false;
        }
        DamageSource source = event.getSource();
        if (source == null || !source.is(DamageTypeTags.IS_EXPLOSION)) {
            return false;
        }
        if (!(source.getDirectEntity() instanceof EntityKineticBullet bullet)
                || !(bullet.getOwner() instanceof LivingEntity owner)
                || owner.level().isClientSide()) {
            return false;
        }
        ItemStack worn = wornStack(owner);
        if (worn == null || !(worn.getItem() instanceof HeavenFireJudgment item)) {
            return false;
        }
        Profile profile = xlProfileOf(worn);
        if (profile == null || profile.explosionDamage() == null || !item.matchesRestriction(owner)) {
            return false;
        }
        if (!healthGateSatisfied(profile, owner)) {
            return false;
        }
        double boost = profile.explosionDamage().getAsDouble();
        if (boost == 0.0D) {
            return false;
        }
        event.setAmount(event.getAmount() * (float) (1.0D + boost));
        return true;
    }

    /**
     * special 档的转伤门（旧 {@code HeavenFireApocalypseEndless.onGunHurtPre}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}，由
     * {@link ImaginaryConversionHelper} 的分派器调用 —— 佩戴 special 档、手持手枪、服务端。</p>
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
        if (profile != ENDLESS) {
            return false;
        }
        return GunTypeChecker.isHoldingPistol(attacker);
    }

    /**
     * T1 裁决的开火后效：扣当前生命 + 给<b>自己</b>挂天火流血（旧
     * {@code HeavenFireJudgment.onGunHurt}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post}，默认优先级 ——
     * 佩戴 T1、手持手枪、服务端、生命值比例 &gt; 40%、配置扣血比例 &lt; 0 且当前生命足够扣。</p>
     */
    public static void applyJudgmentAftermath(LivingEntity attacker) {
        Profile profile = activeProfile(attacker, JUDGMENT);
        if (profile == null || !GunTypeChecker.isHoldingPistol(attacker)) {
            return;
        }
        if (healthRatio(attacker) <= JUDGMENT_HEALTH_GATE) {
            return;
        }

        double healthCost = profile.healthCost() == null ? 0.0D : profile.healthCost().getAsDouble();
        float currentHealth = attacker.getHealth();
        float healthToDeduct = (float) (currentHealth * (-healthCost));
        if (healthToDeduct > 0.0F && currentHealth > healthToDeduct) {
            attacker.setHealth(currentHealth - healthToDeduct);
        }

        int bleedingSeconds = profile.bleedingSeconds() == null ? 0 : profile.bleedingSeconds().getAsInt();
        if (bleedingSeconds > 0) {
            attacker.addEffect(new MobEffectInstance(LibMobEffects.HEAVEN_FIRE_BLEEDING,
                    bleedingSeconds * 20, 0, false, false, true));
        }
    }

    /**
     * T2 天启的开火后效：把生命透支到配置比例（旧 -1.0 → 只留 1%，最少留 1 点）、
     * 施加天启延迟、并给近周玩家天启增益（旧 {@code HeavenFireApocalypse.onGunHurt}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post}，默认优先级 ——
     * 佩戴 T2、手持手枪、服务端、<b>满血</b>。</p>
     */
    public static void applyApocalypseAftermath(LivingEntity attacker) {
        Profile profile = activeProfile(attacker, APOCALYPSE);
        if (profile == null || !GunTypeChecker.isHoldingPistol(attacker)) {
            return;
        }
        if (healthRatio(attacker) < 1.0D) {
            return;
        }

        double healthCost = profile.healthCost() == null ? 0.0D : profile.healthCost().getAsDouble();
        if (isBrahmaBeastsWorn(attacker)) {
            healthCost += XlvbConfig.HEAVEN_FIRE_APOCALYPSE_BRAHMA_BEASTS_HEALTH_COST_REDUCTION.get();
        }
        // 旧实现：clamped = min(-healthCost, 0.99)，剩余比例 = 1 - clamped（最少留 1%）
        double clampedHealthCost = Math.min(-healthCost, 0.99D);
        double remainingHealthRatio = 1.0D - clampedHealthCost;
        float newHealth = (float) (Math.round(attacker.getMaxHealth() * remainingHealthRatio * 10000.0D) / 10000.0D);
        if (newHealth < 1.0F) {
            newHealth = 1.0F;
        }
        attacker.setHealth(newHealth);

        int delaySeconds = XlvbConfig.HEAVEN_FIRE_APOCALYPSE_DELAY_SECONDS.get();
        attacker.addEffect(new MobEffectInstance(LibMobEffects.HEAVEN_FIRE_APOCALYPSE_DELAY,
                delaySeconds * 20, 0, false, false, true));

        grantNearbyBuff(attacker, profile);
    }

    /**
     * special 档的开火后效：命中必定追加虚数崩解 + 近周玩家天启增益（旧
     * {@code HeavenFireApocalypseEndless.onGunHurt}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post}，默认优先级 ——
     * 佩戴 special 档、手持手枪、服务端、被命中实体是未濒死的 {@code LivingEntity}。</p>
     *
     * <p><b>与旧实现的差异</b>：旧实现由自己调 {@code applyInfection} 施加侵染，
     * 本工程由 {@code XlvbImaginaryHandler} 的 LOWEST 观察者对一切虚数伤害自动按档位施加
     * （special → 9 级），所以这里只负责崩解。</p>
     */
    public static void applyEndlessAftermath(LivingEntity attacker, @Nullable Entity hurtEntity) {
        Profile profile = activeProfile(attacker, ENDLESS);
        if (profile == null || !GunTypeChecker.isHoldingPistol(attacker)) {
            return;
        }
        if (hurtEntity instanceof LivingEntity target && !target.isDeadOrDying()) {
            XlvbImaginaryHandler.applyCollapse(target, attacker);
        }
        grantNearbyBuff(attacker, profile);
    }

    // ================================================================== 内部工具

    /** 佩戴者佩戴的正是指定档位、且处于服务端时返回该档位档案，否则 {@code null}。 */
    @Nullable
    private static Profile activeProfile(@Nullable LivingEntity attacker, Profile expected) {
        if (attacker == null || attacker.level().isClientSide()) {
            return null;
        }
        Profile profile = profileOfWearer(attacker);
        return profile == expected ? profile : null;
    }

    /** 旧 {@code BrahmaBeasts.isEquipped(attacker)}：佩戴「梵天百兽」（夏日海滩系列 T2）时减免扣血。 */
    private static boolean isBrahmaBeastsWorn(LivingEntity entity) {
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity, stack -> {
            if (!(stack.getItem() instanceof SummerBeach)) {
                return false;
            }
            ItemVariantDefinition definition = definitionOf(stack);
            return definition != null && BRAHMA_BEASTS_VARIANT.equals(definition.id().getPath());
        });
        return worn != null && !worn.isEmpty();
    }

    /** 给半径内的所有玩家（含佩戴者自己，旧实现的 inflate 列表包含自己）施加天启增益。 */
    private static void grantNearbyBuff(LivingEntity attacker, Profile profile) {
        if (profile.nearbyRadius() == null || profile.nearbyPotionAmplifier() == null
                || profile.nearbyDurationSeconds() == null) {
            return;
        }
        double radius = profile.nearbyRadius().getAsDouble();
        int amplifier = profile.nearbyPotionAmplifier().getAsInt();
        int durationSeconds = profile.nearbyDurationSeconds().getAsInt();
        if (radius <= 0.0D || durationSeconds <= 0) {
            return;
        }
        double radiusSq = radius * radius;
        List<Player> nearbyPlayers = attacker.level().getEntitiesOfClass(Player.class,
                attacker.getBoundingBox().inflate(radius),
                candidate -> candidate.isAlive() && candidate.distanceToSqr(attacker) <= radiusSq);
        for (Player player : nearbyPlayers) {
            player.addEffect(new MobEffectInstance(LibMobEffects.HEAVEN_FIRE_APOCALYPSE_BUFF,
                    durationSeconds * 20, amplifier, false, false, true));
        }
    }

    // ================================================================== tooltip

    /**
     * 效果文案逐行对齐 TCC 1.5.7 的 {@code HeavenFireJudgment} / {@code HeavenFireApocalypse} /
     * {@code HeavenFireApocalypseEndless} 三个类的 appendHoverText：属性修饰符行（枪械伤害 / 爆炸伤害 /
     * 点燃）、燃烧加成、各档 special 文案、转虚数与崩解行均照搬上游的句式、参数格式、颜色与顺序。
     * 数值读本模组同名配置项（默认值与 TCC 1.5.7 一致）；无尽档的枪械伤害加成按上游口径把
     * 「每点虚数抗性转化」并入首行总加成。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile == null) {
            super.appendVariantTooltip(stack, level, tooltip, flag, definition);
            return;
        }

        TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
        String burningBonus = String.format("%.0f", XlvbConfig.HEAVEN_FIRE_BURNING_DAMAGE_BONUS.get() * 100.0D);
        if (profile == JUDGMENT) {
            // T1 天火圣裁（白）：+枪械伤害、+点燃、对燃烧目标加伤、自损当前生命。
            builder.blank();
            builder.modifier(profile.damageBoost().getAsDouble() * 100.0D, "%.0f%%",
                    AttributeHelper.BULLET_GUNDAMAGE.value().getDescriptionId(), ChatFormatting.WHITE);
            builder.modifier(IGNITE_BONUS, "%.0f",
                    AttributeHelper.IGNITE.value().getDescriptionId(), ChatFormatting.GOLD);
            builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_burning_bonus", burningBonus)
                    .withStyle(ChatFormatting.GOLD));
            // 文案「自损 X%」写损失量本身：配置用负数表示扣血，这里取绝对值显示 30，而不是「自损 -30%」。
            String healthCost = String.format("%.0f", Math.abs(profile.healthCost().getAsDouble()) * 100.0D);
            builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_judgment.special", healthCost)
                    .withStyle(ChatFormatting.WHITE));
            builder.blank();
        } else if (profile == APOCALYPSE) {
            // T2 天火劫灭（红）：+枪械伤害、+爆炸伤害、+点燃（金）、燃烧加成（金）、special（红）。
            builder.blank();
            builder.modifier(profile.damageBoost().getAsDouble() * 100.0D, "%.0f%%",
                    AttributeHelper.BULLET_GUNDAMAGE.value().getDescriptionId(), ChatFormatting.RED);
            builder.modifier(profile.explosionDamage().getAsDouble() * 100.0D, "%.0f%%",
                    AttributeHelper.EXPLOSION_DAMAGE.value().getDescriptionId(), ChatFormatting.RED);
            builder.modifier(IGNITE_BONUS, "%.0f",
                    AttributeHelper.IGNITE.value().getDescriptionId(), ChatFormatting.GOLD);
            builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_burning_bonus", burningBonus)
                    .withStyle(ChatFormatting.GOLD));
            // 同上：显示自损的最大生命值百分比（100），不带负号。
            String healthCost = String.format("%.0f", Math.abs(profile.healthCost().getAsDouble()) * 100.0D);
            String radius = String.format("%.0f", profile.nearbyRadius().getAsDouble());
            int totalNearbyBoost = (int) (LibEffectValues.value(LibEffectValues.KEY_HEAVEN_FIRE_APOCALYPSE_BUFF)
                    * 100.0D * (profile.nearbyPotionAmplifier().getAsInt() + 1));
            String nearbyBoost = String.format("%+d", totalNearbyBoost);
            String duration = String.format("%d", profile.nearbyDurationSeconds().getAsInt());
            builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_apocalypse.special",
                    healthCost, radius, nearbyBoost, duration).withStyle(ChatFormatting.RED));
            builder.blank();
        } else if (profile == ENDLESS) {
            // special 天火劫灭·无烬终焉（红字正文）：枪伤总加成 = 配置倍率 + 佩戴者虚数抗性 × 每点转化率。
            builder.blank();
            double resistanceBonus = 0.0D;
            if (level != null && level.isClientSide()) {
                LivingEntity wearer = LibClientTooltip.resolveWearer(stack);
                if (wearer != null) {
                    double imaginaryResistance = ImaginaryResistanceHelper.getResistanceValue(wearer);
                    resistanceBonus = imaginaryResistance
                            * XlvbConfig.HEAVEN_FIRE_ENDLESS_IMAGINARY_RESISTANCE_DAMAGE_PER_POINT.get();
                }
            }
            double totalDamageBoost = profile.damageBoost().getAsDouble() * 100.0D + resistanceBonus;
            builder.modifier(totalDamageBoost, "%.0f%%",
                    AttributeHelper.BULLET_GUNDAMAGE.value().getDescriptionId(), ChatFormatting.RED);
            builder.modifier(profile.explosionDamage().getAsDouble() * 100.0D, "%.0f%%",
                    AttributeHelper.EXPLOSION_DAMAGE.value().getDescriptionId(), ChatFormatting.RED);
            builder.modifier(IGNITE_BONUS, "%.0f",
                    AttributeHelper.IGNITE.value().getDescriptionId(), ChatFormatting.GOLD);
            builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_burning_bonus", burningBonus)
                    .withStyle(ChatFormatting.GOLD));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                    .withStyle(ChatFormatting.RED));
            // 上游文本只有两个占位符（半径、持续时间）；强化数值不写进这行，按占位符语义填半径与时长。
            String radius = String.format("%.0f", profile.nearbyRadius().getAsDouble());
            String duration = String.format("%d", profile.nearbyDurationSeconds().getAsInt());
            builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_apocalypse_endless.special",
                    radius, duration).withStyle(ChatFormatting.RED));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            builder.blank();
            builder.line(Component.translatable("tooltip.xlvergilbaubles.always_imaginary_collapse")
                    .withStyle(ChatFormatting.RED));
        }
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
