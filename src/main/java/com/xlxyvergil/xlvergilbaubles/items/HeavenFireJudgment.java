package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.tcclib.registry.LibMobEffects;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.util.LibEffectValues;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryResistanceHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import top.theillusivec4.curios.api.SlotContext;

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
 * 本类的声明通道只增改、从不删除本次未声明的 UUID，因此改成<b>三档始终声明、条件不满足时写 0.0</b>，
 * 门由 {@link #curioTick} 每 20 tick 重算，并保留 {@link #onHealthChanged} 供 S5 在受伤/回血时补一次
 * {@code refreshEffects}。</p>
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
 *   <li>{@link #applyJudgmentAftermath} / {@link #applyApocalypseAftermath} /
 *       {@link #applyEndlessAftermath}：{@code Post} 后的后效，S5 按档位分派。</li>
 *   <li>{@link #onHealthChanged}：替代旧 {@code HeavenFireHealthListener}，S5 在
 *       {@code LivingHurtEvent} / {@code LivingHealEvent} 默认优先级调用。</li>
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
     */
    private static final double IGNITE_BONUS = 2.0D;

    /** T1 生效门：生命值比例 &gt; 0.4（旧 {@code healthPercentage > 0.4F}）。 */
    private static final double JUDGMENT_HEALTH_GATE = 0.4D;

    /** 生命值门重算间隔（tick）。 */
    private static final int HEALTH_GATE_INTERVAL_TICKS = 20;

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
        super(properties);
    }

    // ================================================================== 档位解析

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
                stack -> stack.getItem() instanceof HeavenFireJudgment);
        if (worn == null || worn.isEmpty()) {
            return null;
        }
        return profileOf(worn);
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

    // ================================================================== 属性（声明通道）

    /**
     * 三档始终声明同三条属性：{@code BULLET_GUNDAMAGE}（MULTIPLY_BASE）、{@code EXPLOSION_DAMAGE}
     * （MULTIPLY_BASE）、{@code IGNITE}（ADDITION）。门不满足时写 {@code 0.0}，<b>绝不 removeModifier</b>。
     *
     * <p>special 档的枪伤在配置值之外再叠加「虚数抗性 × 每点转化率 ÷ 100」（旧
     * {@code endlessImaginaryResistanceDamagePerPoint}，默认每点 +1%）。</p>
     */
    @Override
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile == null) {
            return;
        }

        boolean active = matchesRestriction(entity) && healthGateSatisfied(profile, entity);

        double damageBoost = 0.0D;
        double explosionDamage = 0.0D;
        double igniteBonus = 0.0D;
        if (active) {
            damageBoost = profile.damageBoost() == null ? 0.0D : profile.damageBoost().getAsDouble();
            if (profile == ENDLESS) {
                damageBoost += ImaginaryResistanceHelper.getResistanceValue(entity)
                        * XlvbConfig.HEAVEN_FIRE_ENDLESS_IMAGINARY_RESISTANCE_DAMAGE_PER_POINT.get() / 100.0D;
            }
            explosionDamage = profile.explosionDamage() == null ? 0.0D : profile.explosionDamage().getAsDouble();
            igniteBonus = IGNITE_BONUS;
        }

        apply(entity, profile, AttributeHelper.BULLET_GUNDAMAGE, damageBoost,
                "damage_boost", AttributeModifier.Operation.MULTIPLY_BASE);
        apply(entity, profile, AttributeHelper.EXPLOSION_DAMAGE, explosionDamage,
                "explosion_damage", AttributeModifier.Operation.MULTIPLY_BASE);
        apply(entity, profile, AttributeHelper.IGNITE, igniteBonus,
                "ignite", AttributeModifier.Operation.ADDITION);
    }

    private static void apply(LivingEntity entity, Profile profile, Attribute attribute, double value,
                              String suffix, AttributeModifier.Operation operation) {
        AttributeHelper.applyModifier(entity, attribute, value, uuidFor(profile.variantId(), attribute),
                nameOf(profile, suffix), operation);
    }

    /** 卸载钩子：三档三条属性的 UUID 全摘（UUID 由变体 id 派生，与声明时一致）。 */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        for (Profile profile : PROFILES) {
            AttributeHelper.removeModifier(entity, AttributeHelper.BULLET_GUNDAMAGE,
                    uuidFor(profile.variantId(), AttributeHelper.BULLET_GUNDAMAGE));
            AttributeHelper.removeModifier(entity, AttributeHelper.EXPLOSION_DAMAGE,
                    uuidFor(profile.variantId(), AttributeHelper.EXPLOSION_DAMAGE));
            AttributeHelper.removeModifier(entity, AttributeHelper.IGNITE,
                    uuidFor(profile.variantId(), AttributeHelper.IGNITE));
        }
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("pistol");
    }

    @Override
    public boolean isEventDriven() {
        return true;
    }

    /**
     * 三档都依赖自身其他属性：special 的枪伤随虚数抗性变化，T1/T2 的生效门随生命值变化，
     * 因此这里声明依赖，属性变更后会重算。
     */
    @Override
    public boolean dependsOnOtherAttributes() {
        return true;
    }

    // ================================================================== 生命值门（Curios 驱动）

    /**
     * 每 20 tick 重算一次生命值门 —— 替代旧 {@code HeavenFireHealthListener} 的「受伤/回血时
     * 重新判定并摘/挂属性」。走 {@code refreshEffects}（重建声明 + 失效 TACZ 缓存），
     * 不调用 TACZ 内部的 {@code AttachmentPropertyManager}。
     */
    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
        LivingEntity entity = slotContext == null ? null : slotContext.entity();
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        if (entity.tickCount % HEALTH_GATE_INTERVAL_TICKS != 0) {
            return;
        }
        if (profileOf(stack) == null) {
            return;
        }
        refreshEffects(entity, stack);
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
        ItemStack worn = CurioSearchHelper.findFirstEquippedStack(entity,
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
            attacker.addEffect(new MobEffectInstance(LibMobEffects.HEAVEN_FIRE_BLEEDING.get(),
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
        attacker.addEffect(new MobEffectInstance(LibMobEffects.HEAVEN_FIRE_APOCALYPSE_DELAY.get(),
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

    /**
     * 生命值变化时的门重算（替代旧 {@code HeavenFireHealthListener}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code LivingHurtEvent} / {@code LivingHealEvent}，
     * 默认优先级 —— 实体是玩家或女仆、非客户端、佩戴本系列。</p>
     *
     * <p>只重建一次声明：{@code applyDeclaredEffects} 会按 UUID 比对，值未变即跳过，
     * 因此这些事件里高频调用也不会产生额外写入。</p>
     */
    public static void onHealthChanged(@Nullable LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return;
        }
        ItemStack worn = CurioSearchHelper.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof HeavenFireJudgment);
        if (worn != null && !worn.isEmpty() && worn.getItem() instanceof HeavenFireJudgment item) {
            item.refreshEffects(entity, worn);
        }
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
        ItemStack worn = CurioSearchHelper.findFirstEquippedStack(entity, stack -> {
            if (!(stack.getItem() instanceof SummerBeach)) {
                return false;
            }
            VariantDefinition definition = definitionOf(stack);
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
            player.addEffect(new MobEffectInstance(LibMobEffects.HEAVEN_FIRE_APOCALYPSE_BUFF.get(),
                    durationSeconds * 20, amplifier, false, false, true));
        }
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 枪伤%（有爆伤的档位再来一行）→ IGNITE +2 → 燃烧加成（系列共用）→
     * 各档专属行（扣血/流血/延迟/近周增益/转伤/崩解）→ 绑定提示（由父类追加）。
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        Profile profile = profileOf(stack);
        if (profile == null) {
            super.appendVariantTooltip(stack, level, tooltip, flag, definition);
            return;
        }

        ChatFormatting style = profile.tooltipStyle();
        TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
        builder.blank();

        if (profile.damageBoost() != null) {
            builder.modifierPercent(profile.damageBoost().getAsDouble(), "%.0f%%",
                    AttributeHelper.BULLET_GUNDAMAGE.getDescriptionId(), style);
        }
        if (profile.explosionDamage() != null) {
            builder.modifierPercent(profile.explosionDamage().getAsDouble(), "%.0f%%",
                    AttributeHelper.EXPLOSION_DAMAGE.getDescriptionId(), style);
        }
        builder.line(formatModifierTooltip(IGNITE_BONUS, "%.0f",
                Component.translatable(AttributeHelper.IGNITE.getDescriptionId())).withStyle(ChatFormatting.GOLD));

        // 天火系列共用：目标燃烧时的枪伤加成
        builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_tdk.burning_bonus",
                fmtPercent(XlvbConfig.HEAVEN_FIRE_BURNING_DAMAGE_BONUS.get())).withStyle(style));

        if (profile == JUDGMENT) {
            builder.line(Component.translatable("item.xlvergilbaubles." + profile.variantId() + ".health_cost",
                    fmtPercent(Math.abs(profile.healthCost().getAsDouble()))).withStyle(style));
            builder.line(Component.translatable("item.xlvergilbaubles." + profile.variantId() + ".bleeding",
                    profile.bleedingSeconds().getAsInt()).withStyle(style));
        } else if (profile == APOCALYPSE) {
            builder.line(Component.translatable("item.xlvergilbaubles." + profile.variantId() + ".health_cost",
                    fmtPercent(Math.min(-profile.healthCost().getAsDouble(), 0.99D))).withStyle(style));
            builder.line(Component.translatable("item.xlvergilbaubles." + profile.variantId() + ".delay",
                    XlvbConfig.HEAVEN_FIRE_APOCALYPSE_DELAY_SECONDS.get()).withStyle(style));
            builder.line(Component.translatable("item.xlvergilbaubles." + profile.variantId() + ".nearby",
                    fmtPercent(LibEffectValues.value(LibEffectValues.KEY_HEAVEN_FIRE_APOCALYPSE_BUFF)
                            * (profile.nearbyPotionAmplifier().getAsInt() + 1)),
                    String.format("%.0f", profile.nearbyRadius().getAsDouble()),
                    profile.nearbyDurationSeconds().getAsInt()).withStyle(style));
        } else {
            builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_to_imaginary")
                    .withStyle(ChatFormatting.AQUA));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                    .withStyle(ChatFormatting.AQUA));
            builder.line(Component.translatable("tooltip.xlvergilbaubles.gun_imaginary_collapse")
                    .withStyle(ChatFormatting.AQUA));
            builder.line(Component.translatable("item.xlvergilbaubles." + profile.variantId() + ".nearby",
                    fmtPercent(LibEffectValues.value(LibEffectValues.KEY_HEAVEN_FIRE_APOCALYPSE_BUFF)
                            * (profile.nearbyPotionAmplifier().getAsInt() + 1)),
                    String.format("%.0f", profile.nearbyRadius().getAsDouble()),
                    profile.nearbyDurationSeconds().getAsInt()).withStyle(style));
        }

        builder.blank();
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }
}
