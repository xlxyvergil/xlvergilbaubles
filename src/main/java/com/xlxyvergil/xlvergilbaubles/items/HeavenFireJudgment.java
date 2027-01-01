package com.xlxyvergil.xlvergilbaubles.items;

import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.effect.HeavenFireApocalypseBuffEffect;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.registry.XlMobEffects;
import com.xlxyvergil.xlvergilbaubles.util.ImaginaryConversionHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbFlameMothResonance;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvergilbaubles.weapon.XlvbModInstallRules;
import com.xlxyvergil.xlvlib.combat.HealthWriteScope;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 神之键「天火」系列（{@link #SERIES} = {@code heaven_fire_tdk}）的三档合一物品类。
 *
 * <p>旧工程里是三档三个类：{@code HeavenFireJudgment}（T1）、{@code HeavenFireApocalypse}（T2）、
 * {@code HeavenFireApocalypseEndless}（special）。三者都<b>只认手枪</b>（{@code pistol}），
 * 差别在于「以生命值换伤害」的三段递进：</p>
 * <ul>
 *   <li>T1 裁决：生命值高于 40% 时枪伤 +50%（<b>事件期判定血量门</b>）、每开一枪单次直接扣当前生命
 *       （强制写血，绕过战斗规则，不再挂流血等持续扣血 buff）。</li>
 *   <li>T2 天启：常驻枪伤 +100%、爆炸伤害 +100%、点燃 +2（<b>属性修饰符</b>），开火后把生命单次直接透支到配置比例
 *       （默认只留 1%，最少留 1 点，强制写血），并给半径内所有玩家（含自己）天启增益。</li>
 *   <li>special 天启·无尽：常驻枪伤（配置值 + 同组「凯文」虚数抗性换算）、爆炸伤害、点燃（<b>属性修饰符</b>），枪伤整体转虚数，
 *       命中必定追加虚数崩解，并给半径内玩家更高等级的天启增益。</li>
 * </ul>
 *
 * <p><b>属性与事件的分工</b>：能静态确定的数值全部走 xlvlib 原生物品属性通道（{@link #collectModifiers}）：</p>
 * <ul>
 *   <li>{@code IGNITE}（+2.0，ADD_VALUE）：三档常驻，TAA 以 &gt;= 2.0 判真后由 TACZ 在命中时按枪械数据点燃目标；</li>
 *   <li>{@code EXPLOSION_DAMAGE}（ADD_MULTIPLIED_BASE）：T2/T3 常驻，TAA 开火计算枪械属性时读取并写进子弹的爆炸当量；</li>
 *   <li>{@code BULLET_GUNDAMAGE}（ADD_MULTIPLIED_BASE）：T2 常驻配置值；T3 常驻配置值 + 同组逐火之蛾「凯文」
 *       实际声明的虚数抗性 × 每点转化率 ÷ 100，两项合并进<b>同一条</b>修饰符。</li>
 * </ul>
 * <p>只有需要<b>事件时刻</b>判定的部分留在事件里：T1 的枪伤（生命值比例 &gt; 40% 才生效，
 * {@link #applyVariantHitBonuses}）、三档对燃烧目标的枪伤加成（{@link #applyBurningBonus}），以及命中后效与转伤门。</p>
 *
 * <p><b>效果在本工程注册</b>：{@code xlvergilbaubles:heaven_fire_apocalypse_buff} 由 {@link XlMobEffects} 注册，
 * 这里只施加。扣血不再依赖任何持续效果，全部是单次强制写血。</p>
 *
 * <p><b>事件折叠</b>（本类不写任何 {@code @SubscribeEvent}）：</p>
 * <ul>
 *   <li>{@link #shouldConvert(EntityHurtByGunEvent.Pre)}：special 档的转伤门，已在静态块登记到
 *       {@link ImaginaryConversionHelper#registerConversionGate}。</li>
 *   <li>{@link #applyBurningBonus(EntityHurtByGunEvent.Pre)}：燃烧目标枪伤加成（旧
 *       {@code HeavenFireBurningBonusHandler}），S5 在 {@code EventPriority.LOW} 调用。</li>
 *   <li>{@link #applyVariantHitBonuses(EntityHurtByGunEvent.Pre)}：T1 的枪伤加成，同一个 {@code LOW} 处理器里
 *       紧接燃烧加成之后调用（现场判定生命值门）；T2/T3 的枪伤已是常驻属性，不在这里再乘一次。</li>
 *   <li>{@link #applyJudgmentAftermath} / {@link #applyApocalypseAftermath} /
 *       {@link #applyEndlessAftermath}：{@code Post} 后的后效，S5 按档位分派。</li>
 * </ul>
 */
public class HeavenFireJudgment extends XlBoundModItem {

    /** 系列 id，与 {@code data/xlvergilbaubles/weapon_mods/*.json} 的 series 一致。 */
    public static final String SERIES = "heaven_fire_tdk";

    private static final String VARIANT_JUDGMENT = "heaven_fire_judgment";
    private static final String VARIANT_APOCALYPSE = "heaven_fire_apocalypse";
    private static final String VARIANT_ENDLESS = "heaven_fire_apocalypse_endless";

    /** 夏日海滩系列 T2「梵天百兽」的变体路径：装配它时天启的扣血比例被减免。 */
    private static final String BRAHMA_BEASTS_VARIANT = "brahma_beasts";

    /**
     * IGNITE 加成硬编码 +2.0（三档常驻，作为属性修饰符声明）：{@code taa:ignitefire} 是 RangedAttribute、
     * 默认 1.0、范围 0.01~3.0，旧三档都写死 2.0（&gt;= 2.0 才点燃），旧实现也没有配置键，故保持一致。
     */
    private static final double IGNITE_BONUS = 2.0D;

    /** T1 生效门：生命值比例 &gt; 0.4（旧 {@code healthPercentage > 0.4F}）。 */
    private static final double JUDGMENT_HEALTH_GATE = 0.4D;

    /** 档位档案：该档没有的曲线传 {@code null}，避免为本批不存在的数值编造配置键。 */
    private record Profile(String variantId,
                           @Nullable DoubleSupplier damageBoost,
                           DoubleSupplier burningDamage,
                           @Nullable DoubleSupplier explosionDamage,
                           @Nullable DoubleSupplier healthCost,
                           @Nullable DoubleSupplier nearbyRadius,
                           @Nullable IntSupplier nearbyPotionAmplifier,
                           @Nullable IntSupplier nearbyDurationSeconds,
                           ChatFormatting tooltipStyle) {
    }

    private static final Profile JUDGMENT = new Profile(VARIANT_JUDGMENT,
            () -> XlvbConfig.HEAVEN_FIRE_JUDGMENT_DAMAGE_BOOST.get(),
            () -> XlvbConfig.HEAVEN_FIRE_JUDGMENT_BURNING_DAMAGE_BONUS.get(),
            null,
            () -> XlvbConfig.HEAVEN_FIRE_JUDGMENT_HEALTH_COST.get(),
            null,
            null,
            null,
            ChatFormatting.GOLD);

    private static final Profile APOCALYPSE = new Profile(VARIANT_APOCALYPSE,
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_DAMAGE_BOOST.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_BURNING_DAMAGE_BONUS.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_EXPLOSION_DAMAGE.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_HEALTH_COST.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_NEARBY_RADIUS.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_NEARBY_POTION_AMPLIFIER.get(),
            () -> XlvbConfig.HEAVEN_FIRE_APOCALYPSE_NEARBY_DURATION_SECONDS.get(),
            ChatFormatting.RED);

    private static final Profile ENDLESS = new Profile(VARIANT_ENDLESS,
            () -> XlvbConfig.HEAVEN_FIRE_ENDLESS_DAMAGE_BOOST.get(),
            () -> XlvbConfig.HEAVEN_FIRE_ENDLESS_BURNING_DAMAGE_BONUS.get(),
            () -> XlvbConfig.HEAVEN_FIRE_ENDLESS_EXPLOSION_DAMAGE.get(),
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

    public HeavenFireJudgment() {
        super("heaven_fire_apocalypse", "heaven_fire_apocalypse_endless", "heaven_fire_judgment");
    }

    public static boolean is(ItemStack stack) {
        return matchesAny(stack, "heaven_fire_apocalypse", "heaven_fire_apocalypse_endless", "heaven_fire_judgment");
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

    /** 取持有者的档位档案；未装配本物品返回 {@code null}。 */
    @Nullable
    private static Profile profileOfWearer(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> HeavenFireJudgment.is(stack));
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

    /**
     * 强制写血：经 xlvlib 的 {@link HealthWriteScope} 标记一次精确写入，绕过共享战斗规则（减伤、受击冷却）
     * 与普通受击流程，把生命值直接写成给定值。自伤（T1 自损、T2 生命透支）用它，避免被自身减伤/受击冷却削减。
     */
    private static void forceWriteHealth(LivingEntity entity, float health) {
        float clamped = Mth.clamp(health, 0.0F, entity.getMaxHealth());
        HealthWriteScope.run(entity, clamped, () -> entity.setHealth(clamped));
    }

    // ================================================================== 属性（原生通道）

    /**
     * 常驻属性修饰符，全部经 xlvlib 原生物品属性通道输出（运行时属性与「武器属性加成」面板同源）：
     * <ul>
     *   <li>{@code IGNITE} +2.0（ADD_VALUE）：三档常驻；</li>
     *   <li>{@code EXPLOSION_DAMAGE}（ADD_MULTIPLIED_BASE）：T2/T3 配置比例；TAA 在开火计算枪械属性时读取，
     *       写进子弹的爆炸当量，命中爆炸时不再需要任何事件；</li>
     *   <li>{@code BULLET_GUNDAMAGE}（ADD_MULTIPLIED_BASE）：T2 配置比例；T3 配置比例 + 同武器上实际安装的
     *       同组逐火之蛾「凯文」自身声明的虚数抗性 × 每点转化率 ÷ 100；T1 需要血量门，不声明属性，
     *       走 {@link #applyVariantHitBonuses} 事件。</li>
     * </ul>
     */
    @Override
    public void collectModifiers(ItemStack self, ItemVariantDefinition definition, WeaponModProfile profile,
                                    ModifierContext ctx, ModifierSink sink) {
        Profile variant = xlProfileOf(self);
        if (variant == null) {
            return;
        }
        sink.add(AttributeHelper.IGNITE, AttributeModifier.Operation.ADD_VALUE,
                IGNITE_BONUS, "ignite");
        if (variant.explosionDamage() != null) {
            sink.add(AttributeHelper.EXPLOSION_DAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                    variant.explosionDamage().getAsDouble(), "explosion_damage");
        }
        if (variant == APOCALYPSE) {
            sink.add(AttributeHelper.BULLET_GUNDAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                    variant.damageBoost().getAsDouble(), "gun_damage");
        } else if (variant == ENDLESS) {
            double boost = variant.damageBoost() == null ? 0.0D : variant.damageBoost().getAsDouble();
            boost += pairedKevinResistance(self, ctx)
                    * XlvbConfig.HEAVEN_FIRE_ENDLESS_IMAGINARY_RESISTANCE_DAMAGE_PER_POINT.get() / 100.0D;
            sink.add(AttributeHelper.BULLET_GUNDAMAGE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                    boost, "gun_damage");
        }
    }

    /**
     * 同武器上实际安装的同组逐火之蛾「凯文」自身声明的虚数抗性（按该安装件自身属性声明读数，不读配置默认值、
     * 不读玩家总属性、不缓存）；未安装同组凯文时返回 0。与 tooltip 的
     * {@link XlvbFlameMothResonance#tooltipHostResistance} 同口径。
     */
    private static double pairedKevinResistance(ItemStack self, @Nullable ModifierContext ctx) {
        if (ctx == null) {
            return 0.0D;
        }
        int group = XlvbModInstallRules.groupOf(self);
        for (InstalledWeaponMod installed : ctx.installedOnSameWeapon()) {
            ItemStack host = installed.stack();
            if (SummerBeach.is(host) && XlvbModInstallRules.groupOf(host) == group) {
                return XlvbFlameMothResonance.declaredHostResistance(host).orElse(0.0D);
            }
        }
        return 0.0D;
    }

    /** 当前生效的天火系列改装件栈；未装配返回 {@code null}。 */
    @Nullable
    private static ItemStack wornStack(LivingEntity entity) {
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity,
                stack -> HeavenFireJudgment.is(stack));
        return worn == null || worn.isEmpty() ? null : worn;
    }

    @Override
    public List<String> getWeaponTypeRestriction() {
        return List.of("pistol");
    }

    // ================================================================== 事件入口（S5 调用）

    /**
     * 是否装配本系列任一档。
     *
     * <p><b>(调用点, 条件)</b>：各入口内部已自查，S5 只在需要「系列装备」这一独立判断时使用。</p>
     */
    public static boolean isSeriesWorn(@Nullable LivingEntity entity) {
        return profileOfWearer(entity) != null;
    }

    /**
     * 燃烧目标枪伤加成（旧 {@code HeavenFireBurningBonusHandler} 的折叠）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}，
     * {@code EventPriority.LOW} —— 攻击者非空且非客户端、被命中的目标在<b>命中前</b>已经处于燃烧
     * 状态、攻击者装配天火系列任一档、配置的加成 &gt; 0。</p>
     *
     * <p>放在 {@code Pre} 而不是 {@code Post} 的理由（沿用旧实现的判据）：{@code Pre} 在子弹点燃
     * 目标之前发布，因此只吃「命中前已存在的火」；三把天火同时装配也只结算一次，不会逐件叠乘。</p>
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
        Profile profile = profileOfWearer(attacker);
        if (profile == null) {
            return false;
        }
        double bonus = profile.burningDamage().getAsDouble();
        if (bonus <= 0.0D) {
            return false;
        }
        event.setBaseAmount(event.getBaseAmount() * (float) (1.0D + bonus));
        return true;
    }

    /**
     * T1 裁决的枪伤加成（血量门在事件时刻现场判定）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}，{@code EventPriority.LOW} ——
     * S5 的 {@code XlvbGunEvents} 在燃烧加成之后调用；只处理 T1：攻击者非空且非客户端、主手安装件为
     * {@code heaven_fire_judgment} 档、<b>本事件发生这一刻</b>的生命值比例 &gt; 40%（{@link #healthGateSatisfied}）。</p>
     *
     * <p>T2/T3 的枪伤、三档的点燃、T2/T3 的爆炸伤害都是常驻属性修饰符（见 {@link #collectModifiers}），
     * 不在这里再乘一次。T1 的点燃同样是常驻 IGNITE 属性，由 TAA/TACZ 在命中时按枪械数据点燃。</p>
     *
     * @return 是否改写了伤害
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
        if (worn == null || !(HeavenFireJudgment.is(worn))) {
            return false;
        }
        Profile profile = xlProfileOf(worn);
        if (profile != JUDGMENT) {
            return false;
        }
        if (!healthGateSatisfied(profile, attacker)) {
            return false;
        }
        double boost = profile.damageBoost() == null ? 0.0D : profile.damageBoost().getAsDouble();
        if (boost != 0.0D) {
            event.setBaseAmount(event.getBaseAmount() * (float) (1.0D + boost));
        }
        return true;
    }

    /**
     * special 档的转伤门（旧 {@code HeavenFireApocalypseEndless.onGunHurtPre}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Pre}，由
     * {@link ImaginaryConversionHelper} 的分派器调用 —— 装配 special 档、服务端。</p>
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
        return true;
    }

    /**
     * T1 裁决的开火后效：单次直接扣当前生命（{@link #forceWriteHealth}，旧
     * {@code HeavenFireJudgment.onGunHurt}）；不再挂天火流血等持续扣血 buff。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post}，默认优先级 ——
     * 装配 T1、服务端、生命值比例 &gt; 40%、配置扣血比例 &lt; 0 且当前生命足够扣。</p>
     */
    public static void applyJudgmentAftermath(LivingEntity attacker) {
        Profile profile = activeProfile(attacker, JUDGMENT);
        if (profile == null) {
            return;
        }
        if (healthRatio(attacker) <= JUDGMENT_HEALTH_GATE) {
            return;
        }

        double healthCost = profile.healthCost() == null ? 0.0D : profile.healthCost().getAsDouble();
        float currentHealth = attacker.getHealth();
        float healthToDeduct = (float) (currentHealth * (-healthCost));
        if (healthToDeduct > 0.0F && currentHealth > healthToDeduct) {
            forceWriteHealth(attacker, currentHealth - healthToDeduct);
        }
    }

    /**
     * T2 天启的开火后效：单次直接透支生命到配置比例（{@link #forceWriteHealth}，旧 -1.0 → 只留 1%，
     * 最少留 1 点）、并给近周玩家天启增益（旧 {@code HeavenFireApocalypse.onGunHurt}）；
     * 不再挂天启延迟/流血 buff。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post}，默认优先级 ——
     * 装配 T2、服务端、<b>满血</b>。</p>
     */
    public static void applyApocalypseAftermath(LivingEntity attacker) {
        Profile profile = activeProfile(attacker, APOCALYPSE);
        if (profile == null) {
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
        forceWriteHealth(attacker, newHealth);

        grantNearbyBuff(attacker, profile);
    }

    /**
     * special 档的开火后效：命中必定追加虚数崩解 + 近周玩家天启增益（旧
     * {@code HeavenFireApocalypseEndless.onGunHurt}）。
     *
     * <p><b>(事件, 优先级, 触发条件)</b>：{@code EntityHurtByGunEvent.Post}，默认优先级 ——
     * 装配 special 档、服务端、被命中实体是未濒死的 {@code LivingEntity}。</p>
     *
     * <p><b>与旧实现的差异</b>：旧实现由自己调 {@code applyInfection} 施加侵染，
     * 本工程由 {@code XlvbImaginaryHandler} 的 LOWEST 观察者对一切虚数伤害自动按档位施加
     * （special → 9 级），所以这里只负责崩解。</p>
     */
    public static void applyEndlessAftermath(LivingEntity attacker, @Nullable Entity hurtEntity) {
        Profile profile = activeProfile(attacker, ENDLESS);
        if (profile == null) {
            return;
        }
        if (hurtEntity instanceof LivingEntity target && !target.isDeadOrDying()) {
            XlvbImaginaryHandler.applyCollapse(target, attacker);
        }
        grantNearbyBuff(attacker, profile);
    }

    // ================================================================== 内部工具

    /** 持有者装配的正是指定档位、且处于服务端时返回该档位档案，否则 {@code null}。 */
    @Nullable
    private static Profile activeProfile(@Nullable LivingEntity attacker, Profile expected) {
        if (attacker == null || attacker.level().isClientSide()) {
            return null;
        }
        Profile profile = profileOfWearer(attacker);
        return profile == expected ? profile : null;
    }

    /** 旧 {@code BrahmaBeasts.isEquipped(attacker)}：装配「梵天百兽」（夏日海滩系列 T2）时减免扣血。 */
    private static boolean isBrahmaBeastsWorn(LivingEntity entity) {
        ItemStack worn = XlvbModLookup.findFirstEquippedStack(entity, stack -> {
            if (!(SummerBeach.is(stack))) {
                return false;
            }
            ItemVariantDefinition definition = definitionOf(stack);
            return definition != null && BRAHMA_BEASTS_VARIANT.equals(definition.id().getPath());
        });
        return worn != null && !worn.isEmpty();
    }

    /** 给半径内的所有玩家（含持有者自己，旧实现的 inflate 列表包含自己）施加天启增益。 */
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
            player.addEffect(new MobEffectInstance(XlMobEffects.HEAVEN_FIRE_APOCALYPSE_BUFF,
                    durationSeconds * 20, amplifier, false, false, true));
        }
    }

    // ================================================================== tooltip

    /**
     * 效果文案：常驻的数值一律用属性修饰符行（{@code TooltipBuilder#modifier}）显示——三档点燃、
     * T2 的枪伤/爆炸伤害、T3 的枪伤/爆炸伤害；其中 T3 的枪伤把「配置值 + 同组「凯文」虚数抗性 × 每点转化率」
     * 先算成总值再显示，不再写「每点加多少」的公式句。只有 T1 的枪伤需要血量门、由命中事件结算，
     * 保持行为文案（「血量比例高于40%时生效」）。燃烧加成、各档 special 文案、转虚数与崩解行沿用
     * TCC 1.5.7 上游的句式、参数格式、颜色与顺序。
     */
    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        Profile profile = xlProfileOf(stack);
        if (profile == null) {
            super.appendTooltip(stack, level, tooltip, flag, definition);
            return;
        }

        TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
        String burningBonus = String.format("%.0f", profile.burningDamage().getAsDouble() * 100.0D);
        if (profile == JUDGMENT) {
            // T1 天火圣裁（白）：枪械伤害（事件期血量门，行为文案）、+2 点燃（属性）、对燃烧目标加伤、自损当前生命。
            builder.blank();
            builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_judgment.damage",
                    String.format("%.0f", profile.damageBoost().getAsDouble() * 100.0D))
                    .withStyle(ChatFormatting.WHITE));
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
            // T2 天火劫灭（红）：枪械伤害 / 爆炸伤害 / 点燃都是常驻属性修饰符；燃烧加成（金）、special（红）。
            builder.blank();
            builder.modifierPercent(profile.damageBoost().getAsDouble(), "%.0f%%",
                    AttributeHelper.BULLET_GUNDAMAGE.value().getDescriptionId(), ChatFormatting.RED);
            builder.modifierPercent(profile.explosionDamage().getAsDouble(), "%.0f%%",
                    AttributeHelper.EXPLOSION_DAMAGE.value().getDescriptionId(), ChatFormatting.RED);
            builder.modifier(IGNITE_BONUS, "%.0f",
                    AttributeHelper.IGNITE.value().getDescriptionId(), ChatFormatting.GOLD);
            builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_burning_bonus", burningBonus)
                    .withStyle(ChatFormatting.GOLD));
            // 同上：显示自损的最大生命值百分比（100），不带负号。
            String healthCost = String.format("%.0f", Math.abs(profile.healthCost().getAsDouble()) * 100.0D);
            String radius = String.format("%.0f", profile.nearbyRadius().getAsDouble());
            int totalNearbyBoost = (int) (HeavenFireApocalypseBuffEffect.DEFAULT_VALUE_PER_LEVEL
                    * 100.0D * (profile.nearbyPotionAmplifier().getAsInt() + 1));
            String nearbyBoost = String.format("%+d", totalNearbyBoost);
            String duration = String.format("%d", profile.nearbyDurationSeconds().getAsInt());
            builder.line(Component.translatable("item.xlvergilbaubles.heaven_fire_apocalypse.special",
                    healthCost, radius, nearbyBoost, duration).withStyle(ChatFormatting.RED));
            builder.blank();
        } else if (profile == ENDLESS) {
            // special 天火劫灭·无烬终焉（红字正文）：枪伤总值 = 配置基础值 + 同组「凯文」虚数抗性 × 每点转化率 ÷ 100，
            // 与 collectModifiers 里声明的 BULLET_GUNDAMAGE 同口径，合并成一条属性修饰符行显示。
            double pairedResistance = XlvbFlameMothResonance.tooltipHostResistance(stack, SummerBeach.class,
                    XlvbFlameMothResonance.Series.SUMMER_BEACH);
            double gunDamage = profile.damageBoost().getAsDouble()
                    + pairedResistance * XlvbConfig.HEAVEN_FIRE_ENDLESS_IMAGINARY_RESISTANCE_DAMAGE_PER_POINT.get()
                    / 100.0D;
            builder.blank();
            builder.modifierPercent(gunDamage, "%.0f%%",
                    AttributeHelper.BULLET_GUNDAMAGE.value().getDescriptionId(), ChatFormatting.RED);
            builder.modifierPercent(profile.explosionDamage().getAsDouble(), "%.0f%%",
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
        super.appendTooltip(stack, level, tooltip, flag, definition);
    }
}
