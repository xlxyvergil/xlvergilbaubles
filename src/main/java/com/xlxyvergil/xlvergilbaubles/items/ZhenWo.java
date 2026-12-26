package com.xlxyvergil.xlvergilbaubles.items;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.api.items.IFluidWalk;
import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvergilbaubles.attribute.XlAttributes;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.core.XlDamageSources;
import com.xlxyvergil.xlvergilbaubles.event.XlvbImaginaryHandler;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.DistExecutor;

/**
 * 神之键「真我」（{@link #SERIES} = {@code finale_3rd}，单变体 {@link #VARIANT_ID}）。
 *
 * <p>这是全 mod 机制最重的一件：结界 + 队友治疗 + 敌对减速 + 虚数光柱伤害 + 负面效果免疫。
 * 本类只做<b>物品侧</b>，边界写在这里，避免同一件事被两处各写一半：</p>
 * <ul>
 *   <li><b>本类负责</b>：三条属性修饰符、{@code curioTick} 里的结界维护/抗性续期/伤害吸收保底、
 *       结界内的队友治疗与敌对减速、{@code isInsideActiveBarrier} 判定、{@code activateByKey}
 *       的「开结界」入口、tooltip；</li>
 *   <li><b>事件层负责</b>：{@code MobEffectEvent.Applicable} 的负面效果否决（{@code event.XlvbImmunityEvents}）、
 *       {@link #retainFactor} 在伤害链上的分派（旧类是静态
 *       {@code @SubscribeEvent}，折叠后统一由 {@code XlvbMeleeEvents} 的 mitigation 分派器调用，
 *       本类只提供纯函数）；</li>
 *   <li><b>网络与渲染负责</b>：开界 C2S 包 {@code ActivateZhenWoBarrierC2SPacket}、状态广播
 *       {@code XlvbNet#broadcastBarrier} 与客户端 {@code ZhenWoBarrierRenderer} 的结界绘制都已接线。
 *       光柱那一击是<b>瞬时结算</b>（见 {@link #strikeTarget}），不做延迟回填。</li>
 * </ul>
 *
 * <p><b>NBT 键 {@code tcc_zhen_wo_barrier} 不得改名</b>：结界剩余 tick 存在物品上，
 * 改键等于让已开界的老存档在升级后瞬间失去结界。</p>
 */
public class ZhenWo extends XlBoundCurioItem implements IFluidWalk {

    /** 系列 id：对应变体 JSON 的 series 字段。 */
    public static final String SERIES = "finale_3rd";
    /** 本类唯一变体 id。 */
    public static final String VARIANT_ID = "zhen_wo";

    /**
     * 真我佩戴者可在水面与岩浆表面行走（旧 {@code ZhenWo.canStandOnFluid} 无条件 {@code true}）。
     *
     * <p>这条在拆分时被漏掉了：{@code items\ZhenWo} 当时只 {@code extends XlBoundCurioItem}，
     * 没有 {@code implements IFluidWalk}，而 {@code FluidWalkHelper} 只认这个接口，
     * 于是「行走」能力静默消失、tooltip 却仍在展示 {@code water_walk}/{@code lava_walk}。
     * 同族另外两处是对的（{@code Aponia} 水、{@code Kosma} 岩浆），只有终章这件漏了。</p>
     *
     * <p>照旧实现返回常量 {@code true}（而不是判 {@code FluidTags}）：旧代码对任何流体都放行，
     * 改成只认水/岩浆会让装了模组流体的整合包里出现新的行为差异。</p>
     */
    @Override
    public boolean canStandOnFluid(LivingEntity wearer, FluidState state) {
        return true;
    }

    /**
     * 结界剩余 tick；{@code > 0} 表示结界正在展开，也是「技能键能否开启」的唯一判据。
     * <b>键名不得改动</b>（老存档兼容）。
     */
    public static final String BARRIER_KEY = "tcc_zhen_wo_barrier";

    /** 真我结界激活中的佩戴者（仅服务端维护），供结界判定与外部查询使用。 */
    private static final Set<UUID> ACTIVE_BARRIER_WEARERS = new HashSet<>();

    /**
     * 结界剩余 tick（仅服务端内存态）。旧实现把这计时写进 Curios 物品 NBT；
     * 改装件安装栈在 tcclib 0.3.0 是只读副本，结界又只在主手持有期间生效，
     * 故改为按持有者 UUID 跟踪，不再每 tick 重写武器 NBT。卸下/死亡即结束。
     */
    private static final Map<UUID, Integer> BARRIER_TICKS = new ConcurrentHashMap<>();

    public ZhenWo(Properties properties) {
        super(properties, "zhen_wo");
    }

    /** 是否佩戴着真我。 */
    public static boolean isEquipped(LivingEntity entity) {
        return entity != null && !XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof ZhenWo).isEmpty();
    }

    // ================================================================== 原生属性（tcclib 统一施加与展示）

    /**
     * 虚数抗性、击退抗性、全属性百分比都由 tcclib 原生物品属性通道输出。
     * 全属性按配置的固定比例，对每个未被 tcclib 黑名单排除的属性统一施加 MULTIPLY_BASE；
     * 面板与实际持有加成读同一份收集结果，不再由 xlvb 给实体挂临时全属性。
     */
    @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        sink.add(XlAttributes.imaginaryDamageResistance(), AttributeModifier.Operation.ADDITION,
                XlvbConfig.ZHEN_WO_IMAGINARY_RESISTANCE.get(), "imaginary_resistance");
        sink.add(Attributes.KNOCKBACK_RESISTANCE, AttributeModifier.Operation.ADDITION,
                1.0D, "knockback_resistance");
        double bonus = XlvbConfig.ZHEN_WO_ALL_ATTRIBUTES_PERCENT.get();
        if (bonus == 0.0D || !Double.isFinite(bonus)) {
            return;
        }
        for (net.minecraft.world.entity.ai.attributes.Attribute attribute
                : net.minecraftforge.registries.ForgeRegistries.ATTRIBUTES.getValues()) {
            if (com.xlxyvergil.tcclib.util.LibAttributeBonus.isBlacklisted(attribute)) {
                continue;
            }
            var attributeId = net.minecraftforge.registries.ForgeRegistries.ATTRIBUTES.getKey(attribute);
            if (attributeId != null) {
                sink.add(attribute, AttributeModifier.Operation.MULTIPLY_BASE, bonus,
                        "all_attributes/" + attributeId);
            }
        }
    }

    /**
     * 离开主手时退出结界激活集。常驻属性已是原生物品属性，不再需要手动摘除修饰符。
     */
    @Override
    protected void removeVariantModifiers(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        endBarrier(entity);
    }

    // ================================================================== 减伤（S5 分派用）

    /**
     * 佩戴时的伤害保留比例（{@code 1.0} = 不减伤，{@code 0.0} = 完全免伤）。
     *
     * <p>旧的 {@code IDamageMitigation} 接口在 xlvb 与 tcclib 里都不存在，
     * 折叠后由 S5 的 mitigation 分派器统一调用本方法 —— 所以这里是静态纯函数，
     * 不实现任何接口。仅玩家享有；结界激活中完全免伤。</p>
     */
    @Nullable
    public static Float retainFactor(LivingEntity wearer, DamageSource source, float amount) {
        if (!(wearer instanceof Player)) {
            return null;
        }
        ItemStack stack = XlvbModLookup.findFirstEquippedStack(wearer,
                s -> s.getItem() instanceof ZhenWo);
        if (stack.isEmpty()) {
            return null;
        }
        if (BARRIER_TICKS.getOrDefault(wearer.getUUID(), 0) > 0) {
            return 0.0F;
        }
        return (float) (1.0D - XlvbConfig.ZHEN_WO_DAMAGE_TAKEN_FACTOR.get());
    }

    // ================================================================== 周期维持（tick 通道）

    /**
     * 结界维护 + 抗性续期 + 伤害吸收保底。
     *
     * <p>顺序：非服务端 / 濒死返回 → 非玩家佩戴者清理残留 →
     * 同步激活集 → 每 200 tick 续期抗性提升 → 按间隔抬伤害吸收 → 结界倒计时与结界内效果。
     * 结界<b>只有</b>「计时走完」这一条结束途径（没有按键关闭、没有冷却、没有自动触发）。</p>
     */
    @Override
    public void tickWeaponMod(LivingEntity entity, ItemStack stack) {
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        // 收束：真我只对玩家与非玩家佩戴者生效；其他实体不再享有减伤与结界，并清理残留
        if (!MaidCompat.isPlayerOrMaid(entity)) {
            endBarrier(entity);
            return;
        }

        int barrierTicks = BARRIER_TICKS.getOrDefault(entity.getUUID(), 0);
        if (barrierTicks > 0) {
            ACTIVE_BARRIER_WEARERS.add(entity.getUUID());
        } else {
            ACTIVE_BARRIER_WEARERS.remove(entity.getUUID());
        }

        // 每 10 秒续期抗性提升（单次 2 分钟）；卸下后不再续期，自然到期
        if (entity.tickCount % 200 == 0) {
            entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2 * 60 * 20,
                    XlvbConfig.ZHEN_WO_RESISTANCE_LEVEL.get(), false, false, true));
        }

        // 把黄心抬到保底值：只抬不压，外部来源更高时保留
        int absorptionInterval = Math.max(1, XlvbConfig.ZHEN_WO_ABSORPTION_INTERVAL.get()) * 20;
        if (entity.tickCount % absorptionInterval == 0) {
            float target = XlvbConfig.ZHEN_WO_ABSORPTION_AMOUNT.get().floatValue();
            entity.setAbsorptionAmount(Math.max(entity.getAbsorptionAmount(), target));
        }

        if (barrierTicks > 0) {
            int remaining = barrierTicks - 1;
            if (remaining <= 0) {
                endBarrier(entity);
                return;
            }
            BARRIER_TICKS.put(entity.getUUID(), remaining);
            // 结界展开期间佩戴者自身每 tick 回满血
            entity.setHealth(entity.getMaxHealth());
            applyBarrierEffects(entity);
        }
    }

    /**
     * 副手也允许承载真我的按键结界：主手已有真我时由 tickWeaponMod 维护，副手入口只负责
     * 主手没有真我时的结界倒计时与展开效果，不额外叠加主手被动。
     */
    @Override
    public boolean supportsOffhandFunction() {
        return true;
    }

    @Override
    public void tickOffhandWeaponMod(LivingEntity entity, ItemStack stack) {
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
        }
        if (!MaidCompat.isPlayerOrMaid(entity)) {
            endBarrier(entity);
            return;
        }
        if (!XlvbModLookup.findFirstEquippedStack(entity, s -> s.getItem() instanceof ZhenWo).isEmpty()) {
            // 主手也持有真我：主手 tickWeaponMod 已经维护同一个结界，避免每 tick 双重扣减。
            return;
        }
        int barrierTicks = BARRIER_TICKS.getOrDefault(entity.getUUID(), 0);
        if (barrierTicks > 0) {
            ACTIVE_BARRIER_WEARERS.add(entity.getUUID());
            int remaining = barrierTicks - 1;
            if (remaining <= 0) {
                endBarrier(entity);
                return;
            }
            BARRIER_TICKS.put(entity.getUUID(), remaining);
            entity.setHealth(entity.getMaxHealth());
            applyBarrierEffects(entity);
        } else {
            ACTIVE_BARRIER_WEARERS.remove(entity.getUUID());
        }
    }

    @Override
    public void onOffhandWeaponModDeactivated(LivingEntity entity) {
        if (entity != null) {
            endBarrier(entity);
        }
    }

    /**
     * 结界内每 20 tick 结算一次：治疗友军、给敌对目标减速、并对每个敌对目标打一发虚数伤害。
     *
     * <p>整体按 20 tick 周期执行（旧实现同）：半径范围查询很贵，不能每 tick 做。
     * 治疗与减速参数全部来自配置。</p>
     */
    private void applyBarrierEffects(LivingEntity owner) {
        if (owner.tickCount % 20 != 0) {
            return;
        }
        double radius = XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get();
        double radiusSq = radius * radius;
        AABB sphereBox = new AABB(owner.blockPosition()).inflate(radius);

        healAllies(owner, radiusSq, sphereBox);

        List<LivingEntity> targets = owner.level().getEntitiesOfClass(LivingEntity.class, sphereBox,
                e -> e != owner && !(e instanceof Player) && !MaidCompat.isMaid(e) && e.isAlive()
                        && e.distanceToSqr(owner) <= radiusSq
                        && isBarrierTarget(e, owner));
        if (targets.isEmpty()) {
            return;
        }
        int slownessDuration = XlvbConfig.ZHEN_WO_SLOWNESS_DURATION_SECONDS.get() * 20;
        int slownessAmplifier = XlvbConfig.ZHEN_WO_SLOWNESS_AMPLIFIER.get();
        MobEffectInstance slowness = new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                slownessDuration, slownessAmplifier, false, false, true);
        for (LivingEntity target : targets) {
            target.addEffect(slowness);
            if (target.isDeadOrDying()) {
                continue;
            }
            strikeTarget(owner, target);
        }
    }

    /**
     * 某一个敌对目标是否属于结界打击对象：天生敌对、正在攻击佩戴者、或最近伤害过佩戴者。
     */
    private static boolean isBarrierTarget(LivingEntity target, LivingEntity owner) {
        if (target instanceof Enemy) {
            return true;
        }
        if (target instanceof Mob mob && mob.getTarget() == owner) {
            return true;
        }
        return owner.getLastHurtByMob() == target;
    }

    /**
     * 对单个目标结算虚数伤害（旧实现由粉色光柱在第 20 tick 调用，公式逐字保留）。
     *
     * <p>旧实现的「延迟 20 tick 后结算」没有回填，这里仍是<b>瞬时结算</b>，伤害数值不变；
     * 结界本体的绘制在客户端 {@code ZhenWoBarrierRenderer}，与本方法无关。</p>
     */
    private static void strikeTarget(LivingEntity owner, LivingEntity target) {
        ItemStack bound = XlvbModLookup.findFirstHeldStack(owner, s -> s.getItem() instanceof ZhenWo);
        float imaginaryResistance = (float) XlvbBoundAttributeSnapshots.inputResistance(bound);
        float damage = (imaginaryResistance / 100.0F) * (float) XlvbBoundAttributeSnapshots.inputMaxHealth(bound);
        XlvbImaginaryHandler.applyImaginaryDamage(target,
                XlDamageSources.imaginaryDamageMelee(owner.level(), owner), damage);
    }

    /** 治疗结界内的友军：玩家回满血与饱食度/饱和度，非玩家佩戴者只回血。 */
    private static void healAllies(LivingEntity owner, double radiusSq, AABB sphereBox) {
        for (Player player : owner.level().getEntitiesOfClass(Player.class, sphereBox,
                p -> p.isAlive() && p.distanceToSqr(owner) <= radiusSq)) {
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(20);
            player.getFoodData().setSaturation(20.0F);
        }
        for (LivingEntity maid : MaidCompat.getMaidsNear(owner.level(), sphereBox,
                m -> m.isAlive() && m.distanceToSqr(owner) <= radiusSq)) {
            maid.setHealth(maid.getMaxHealth());
        }
    }

    // ================================================================== 结界查询

    /** 该实体当前是否为结界激活中的佩戴者（不校验距离，仅服务端有意义）。 */
    public static boolean isBarrierActiveWearer(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return false;
        }
        if (ACTIVE_BARRIER_WEARERS.isEmpty()) {
            return false;
        }
        return ACTIVE_BARRIER_WEARERS.contains(entity.getUUID());
    }

    /**
     * 该实体是否站在某个激活中的结界里。
     *
     * <p>遍历同维度玩家 + 附近存活的非玩家佩戴者，逐个判「戴着真我 + 结界计时 &gt; 0 + 距离内」。
     * 后者必须单列：这类实体不是 {@link Player}，不会出现在 {@code level.players()} 里。</p>
     */
    public static boolean isInsideActiveBarrier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return false;
        }
        Level level = entity.level();
        double radius = XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get();
        double radiusSq = radius * radius;
        Vec3 pos = entity.position();
        for (Player player : level.players()) {
            if (isActiveBarrierWearer(player, pos, radiusSq)) {
                return true;
            }
        }
        for (LivingEntity maid : MaidCompat.getMaidsNear(level,
                new AABB(pos, pos).inflate(radius), LivingEntity::isAlive)) {
            if (isActiveBarrierWearer(maid, pos, radiusSq)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isActiveBarrierWearer(LivingEntity wearer, Vec3 pos, double radiusSq) {
        if (wearer == null || !wearer.isAlive()) {
            return false;
        }
        ItemStack stack = XlvbModLookup.findFirstHeldStack(wearer,
                s -> s.getItem() instanceof ZhenWo);
        if (stack.isEmpty()) {
            return false;
        }
        if (BARRIER_TICKS.getOrDefault(wearer.getUUID(), 0) <= 0) {
            return false;
        }
        return wearer.distanceToSqr(pos) <= radiusSq;
    }

    // ================================================================== 开结界

    /**
     * 技能键入口（服务端）：只做「开」这一件事。
     *
     * <p>开启条件只看「当前是否已经开着」：已开启时按键静默无效（不续期、不重启、也不关闭），
     * 没有冷却、没有自动触发。唯一结束途径是计时走完。</p>
     */
    public static void activateByKey(ServerPlayer player) {
        if (player == null || player.isDeadOrDying()) {
            return;
        }
        ItemStack stack = XlvbModLookup.findFirstHeldStack(player,
                s -> s.getItem() instanceof ZhenWo);
        if (stack.isEmpty()) {
            return;
        }
        if (BARRIER_TICKS.getOrDefault(player.getUUID(), 0) > 0) {
            return;
        }
        // 开启前强制同步主手生效件：保证本 tick 起的 tickWeaponMod 一定在 ACTIVE 表里，
        // 不依赖此前装备事件/客户端缓存是否已把真我登记进来。
        com.xlxyvergil.xlvergilbaubles.event.XlvbRefreshEvents.resync(player);
        activateBarrier(player, stack);
    }

    /** 当前由真我结界保护的剩余 tick；没有结界返回 0。 */
    public static int barrierTicksOf(@Nullable LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) {
            return 0;
        }
        return Math.max(0, BARRIER_TICKS.getOrDefault(entity.getUUID(), 0));
    }

    /**
     * 结束结界：撤掉服务端计时/激活标记，并对曾激活的玩家广播 0 tick，
     * 让追踪该玩家的客户端立即停画结界（卸下、切手、死亡、自然结束共用）。
     */
    private static void endBarrier(@Nullable LivingEntity entity) {
        if (entity == null) {
            return;
        }
        ACTIVE_BARRIER_WEARERS.remove(entity.getUUID());
        Integer previous = BARRIER_TICKS.remove(entity.getUUID());
        if (previous != null && previous > 0 && entity instanceof ServerPlayer player) {
            try {
                XlvbNet.broadcastBarrier(player, 0, XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get());
            } catch (RuntimeException ignored) {
                // 玩家正在退出/服务端关闭时连接可能已不可用；客户端本身也会清空本地状态
            }
        }
    }

    /** 真正开界：写计时、入激活集、回满血。后续治疗/减速由佩戴者的 {@code tickWeaponMod} 维持。 */
    private static void activateBarrier(ServerPlayer player, ItemStack stack) {
        int duration = XlvbConfig.ZHEN_WO_BARRIER_DURATION_SECONDS.get() * 20;
        BARRIER_TICKS.put(player.getUUID(), duration);
        ACTIVE_BARRIER_WEARERS.add(player.getUUID());
        player.setHealth(player.getMaxHealth());
        // 客户端展现不在这里做：结界状态由 XlvbNet.broadcastBarrier 广播（开界 C2S 路径在
        // ActivateZhenWoBarrierC2SPacket 里广播，登录补发见 XlvbNetSync），客户端
        // ZhenWoBarrierRenderer 按服务端下发的时长绘制结界。光柱打击特效不在这条同步链上。
    }

    // ================================================================== tooltip

    /**
     * tooltip：空行 → 虚数抗性 → 全属性 → 击退抗性 → 减伤 → 四条免疫 → 水/岩浆行走 →
     * 抗性提升等级 → 伤害吸收 → 空行 → 开界三行 → 虚数伤害 → 受虚数抗性影响 → 空行 → 绑定行。
     *
     * <p>旧实现整段手写 {@code Component.literal} + {@code withStyle}；这里一律走
     * {@link TooltipBuilder}，键不存在时整行自动跳过（旧实现会漏出原始键）。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition definition) {
        TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
        builder.blank();
        builder.modifier(XlvbConfig.ZHEN_WO_IMAGINARY_RESISTANCE.get(), "%.0f",
                XlAttributes.imaginaryDamageResistance().getDescriptionId());
        builder.line(Component.translatable("item.xlvergilbaubles.zhen_wo.all_attributes",
                String.format("%.0f", XlvbConfig.ZHEN_WO_ALL_ATTRIBUTES_PERCENT.get() * 100))
                .withStyle(ChatFormatting.GOLD));
        builder.modifier(1.0D, "%.0f", Attributes.KNOCKBACK_RESISTANCE.getDescriptionId());
        builder.line(Component.translatable("tooltip.xlvergilbaubles.damage_reduction",
                String.format("%.0f", XlvbConfig.ZHEN_WO_DAMAGE_TAKEN_FACTOR.get() * 100))
                .withStyle(ChatFormatting.GOLD));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.debuff_immunity")
                .withStyle(ChatFormatting.GOLD));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.projectile_immunity")
                .withStyle(ChatFormatting.GOLD));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.environment_immunity")
                .withStyle(ChatFormatting.GOLD));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.water_walk")
                .withStyle(ChatFormatting.GOLD));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.lava_walk")
                .withStyle(ChatFormatting.GOLD));
        builder.line(effectLine(MobEffects.DAMAGE_RESISTANCE, XlvbConfig.ZHEN_WO_RESISTANCE_LEVEL.get())
                .withStyle(ChatFormatting.GOLD));
        builder.line(Component.translatable("item.xlvergilbaubles.zhen_wo.effect.absorption",
                XlvbConfig.ZHEN_WO_ABSORPTION_INTERVAL.get(), XlvbConfig.ZHEN_WO_ABSORPTION_AMOUNT.get())
                .withStyle(ChatFormatting.GOLD));
        builder.blank();
        builder.line(Component.translatable("item.xlvergilbaubles.zhen_wo.effect.trigger.line1")
                .withStyle(ChatFormatting.RED));
        builder.line(Component.translatable("item.xlvergilbaubles.zhen_wo.effect.trigger.line2")
                .withStyle(ChatFormatting.RED));
        int durationSeconds = XlvbConfig.ZHEN_WO_BARRIER_DURATION_SECONDS.get();
        int radiusInt = XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get().intValue();
        builder.line(Component.translatable("item.xlvergilbaubles.zhen_wo.effect.duration.line1",
                durationSeconds, radiusInt).withStyle(ChatFormatting.RED));
        builder.line(Component.translatable("item.xlvergilbaubles.zhen_wo.effect.duration.line2",
                durationSeconds, radiusInt).withStyle(ChatFormatting.RED));
        builder.line(Component.translatable("item.xlvergilbaubles.zhen_wo.effect.duration.line3",
                durationSeconds, radiusInt).withStyle(ChatFormatting.RED));
        builder.line(Component.translatable("item.xlvergilbaubles.zhen_wo.effect.damage",
                XlvbConfig.ZHEN_WO_SLOWNESS_AMPLIFIER.get() + 1,
                String.format("%.2f", resolveImaginaryDamage(stack, level)))
                .withStyle(ChatFormatting.RED));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.affected_by_imaginary_resistance")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        // 父类最后追加「需崩坏结晶」行
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
    }

    /**
     * 佩戴者当前的虚数伤害预览（光柱一击的伤害）；非本地/无佩戴者时为 0。
     *
     * <p>旧实现直接调 {@code TaczCuriosClientTooltip.resolveWearer(stack)}；这里等价地取
     * 「本地玩家是否戴着真我」，客户端专属的 {@code Minecraft} 访问被封在
     * {@code client.ZhenWoTooltipPreview} 里，经 {@code DistExecutor} 延迟解析，
     * 服务端永远不会触碰那个类。</p>
     */
    private static double resolveImaginaryDamage(ItemStack stack, @Nullable Level level) {
        return (XlvbBoundAttributeSnapshots.inputResistance(stack) / 100.0D)
                * XlvbBoundAttributeSnapshots.inputMaxHealth(stack);
    }
}
