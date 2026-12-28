package com.xlxyvergil.xlvergilbaubles.items;

import net.neoforged.fml.loading.FMLEnvironment;
import com.google.common.collect.MapMaker;
import java.util.List;
import java.util.Map;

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

/**
 * 神之键「真我」（{@link #SERIES} = {@code finale_3rd}，单变体 {@link #VARIANT_ID}）。
 *
 * <p>这是全 mod 机制最重的一件：结界 + 队友治疗 + 敌对减速 + 虚数光柱伤害 + 负面效果免疫。
 * 本类只做<b>物品侧</b>，边界写在这里，避免同一件事被两处各写一半：</p>
 * <ul>
 *   <li><b>本类负责</b>：三条属性修饰符、{@code tickWeaponMod} 里的抗性续期/伤害吸收保底、
 *       结界内的队友治疗与敌对减速、{@code isInsideActiveBarrier} 判定、{@code activateByKey}
 *       的「开结界」入口、tooltip；</li>
 *   <li><b>事件层负责</b>：{@code MobEffectEvent.Applicable} 的负面效果否决（{@code event.XlvbMiscEvents}）、
 *       {@link #retainFactor} 在伤害链上的分派（旧类是静态
 *       {@code @SubscribeEvent}，折叠后统一由 {@code XlvbMeleeEvents} 的 mitigation 分派器调用，
 *       本类只提供纯函数）；</li>
 *   <li><b>网络与渲染负责</b>：开界 C2S 包 {@code ActivateZhenWoBarrierC2SPacket}、状态广播
 *       {@code XlvbNet#broadcastBarrier} 与客户端 {@code ZhenWoBarrierRenderer} 的结界绘制都已接线。
 *       旧实现里「粉色光柱在第 20 tick 结算」的时序没有回填，光柱那一击仍是<b>瞬时结算</b>
 *       （见 {@link #strikeTarget}），伤害公式与旧实现一致。</li>
 * </ul>
 *
 * <p>按键激活时查主副手武器。剩余时间按激活者实例保存在服务端内存，不写入改装件。</p>
 */
public class ZhenWo extends XlBoundModItem implements IFluidWalk {

    /** 系列 id，与变体 JSON 的 series 一致。 */
    public static final String SERIES = "finale_3rd";
    /** 本类唯一变体 id。 */
    public static final String VARIANT_ID = "zhen_wo";

    /**
     * 真我持有者可在水面与岩浆表面行走（旧 {@code ZhenWo.canStandOnFluid} 无条件 {@code true}）。
     *
     * <p>这条在拆分时被漏掉了：{@code items\ZhenWo} 当时只 {@code extends XlBoundModItem}，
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

    /** 旧版物品计时键，仅保留兼容性。 */
    public static final String BARRIER_KEY = "tcc_zhen_wo_barrier";

    // 弱键按对象身份匹配，不按可复用的实体数字 ID 比较；切枪不结束，重生实例不继承。
    private static final Map<LivingEntity, Barrier> BARRIERS = new MapMaker().weakKeys().makeMap();
    private record Barrier(int expiresAt, float strikeDamage) {
        int remaining(int now) {
            // 用差值支持服务器 tick 计数跨过 Integer.MAX_VALUE。
            return Math.max(0, expiresAt - now);
        }
    }

    public ZhenWo(Properties properties) {
        super(properties, "zhen_wo");
    }

    /** 主手武器是否装有真我。 */
    public static boolean isEquipped(LivingEntity entity) {
        return entity != null && !XlvbModLookup.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof ZhenWo).isEmpty();
    }

    // ================================================================== 原生属性（tcclib 统一施加与展示）

    /**
     * 虚数抗性、击退抗性、全属性百分比都由 tcclib 原生物品属性通道输出。
     * 全属性按配置固定比例对每个非黑名单属性施加 ADD_MULTIPLIED_BASE（旧 MULTIPLY_BASE）。
     */
    @Override
    protected void collectNativeModifiers(ItemStack self, ItemVariantDefinition definition, ModifierSink sink) {
        sink.add(XlAttributes.imaginaryDamageResistance(), AttributeModifier.Operation.ADD_VALUE,
                XlvbConfig.ZHEN_WO_IMAGINARY_RESISTANCE.get(), "imaginary_resistance");
        sink.add(Attributes.KNOCKBACK_RESISTANCE, AttributeModifier.Operation.ADD_VALUE,
                1.0D, "knockback_resistance");
        double bonus = XlvbConfig.ZHEN_WO_ALL_ATTRIBUTES_PERCENT.get();
        if (bonus == 0.0D || !Double.isFinite(bonus)) {
            return;
        }
        for (var entry : net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.entrySet()) {
            net.minecraft.world.entity.ai.attributes.Attribute attribute = entry.getValue();
            if (com.xlxyvergil.tcclib.util.LibAttributeBonus.isBlacklisted(attribute)) {
                continue;
            }
            var holder = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getHolder(entry.getKey());
            if (holder.isPresent()) {
                sink.add(holder.get(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE, bonus,
                        "all_attributes/" + entry.getKey().location());
            }
        }
    }

    // ================================================================== 减伤（S5 分派用）

    /**
     * 装配时的伤害保留比例（{@code 1.0} = 不减伤，{@code 0.0} = 完全免伤）。
     *
     * <p>旧的 {@code IDamageMitigation} 接口在 xlvb 与 tcclib 里都不存在，
     * 折叠后由 S5 的 mitigation 分派器统一调用本方法 —— 所以这里是静态纯函数，
     * 不实现任何接口。仅对主手武器装有真我的活体返回倍率，结界激活时返回 0。</p>
     */
    @Nullable
    public static Float retainFactor(LivingEntity wearer, DamageSource source, float amount) {
        if (wearer == null) {
            return null;
        }
        ItemStack stack = XlvbModLookup.findFirstEquippedStack(wearer,
                s -> s.getItem() instanceof ZhenWo);
        ItemVariantDefinition definition = stack.isEmpty() ? null : definitionOf(stack);
        if (definition == null || !VARIANT_ID.equals(definition.id().getPath())) {
            return null;
        }
        if (isBarrierActiveWearer(wearer)) {
            return 0.0F;
        }
        return (float) (1.0D - XlvbConfig.ZHEN_WO_DAMAGE_TAKEN_FACTOR.get());
    }

    // ================================================================== 周期维持（tick 通道）

    /** 主手被动仅负责抗性续期和吸收保底，主动结界独立计时。 */
    @Override
    public void tickWeaponMod(LivingEntity entity, ItemStack stack) {
        if (entity == null || entity.level().isClientSide() || entity.isDeadOrDying()) {
            return;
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
    }

    /** 由服务端玩家 tick 唯一驱动，不依赖当前主副手或装备刷新。 */
    public static void tickBarrier(ServerPlayer player) {
        Barrier barrier = BARRIERS.get(player);
        if (barrier == null) return;
        if (!player.isAlive() || barrierTicksOf(player) == 0) {
            forgetBarrier(player);
            XlvbNet.broadcastBarrier(player, 0, XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get());
            return;
        }
        if (player.getHealth() < player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        applyBarrierEffects(player, barrier.strikeDamage());
    }

    public static void forgetBarrier(LivingEntity entity) {
        BARRIERS.remove(entity);
    }

    public static void clearBarriers() {
        BARRIERS.clear();
    }

    /**
     * 结界内每 20 tick 结算一次：治疗友军、给敌对目标减速、并对每个敌对目标打一发虚数伤害。
     *
     * <p>整体按 20 tick 周期执行（旧实现同）：半径范围查询很贵，不能每 tick 做。
     * 治疗与减速参数全部来自配置。</p>
     */
    private static void applyBarrierEffects(LivingEntity owner, float damage) {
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
            strikeTarget(owner, target, damage);
        }
    }

    /**
     * 某一个敌对目标是否属于结界打击对象：天生敌对、正在攻击持有者、或最近伤害过持有者。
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
    private static void strikeTarget(LivingEntity owner, LivingEntity target, float damage) {
        XlvbImaginaryHandler.applyImaginaryDamage(target,
                XlDamageSources.imaginaryDamageMelee(owner.level(), owner), damage);
    }

    /** 治疗结界内的友军：玩家回满血与饱食度/饱和度，女仆回满血。 */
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

    /** 该实体当前是否为结界激活中的持有者（不校验距离，仅服务端有意义）。 */
    public static boolean isBarrierActiveWearer(LivingEntity entity) {
        return barrierTicksOf(entity) > 0;
    }

    /** 范围判定只查实际开界者。范围内的友军不会继承开界者的无敌状态。 */
    public static boolean isInsideActiveBarrier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide() || BARRIERS.isEmpty()) return false;
        double radius = XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get();
        for (Player owner : entity.level().players()) {
            if (owner.isAlive() && isBarrierActiveWearer(owner) && owner.distanceToSqr(entity) <= radius * radius) {
                return true;
            }
        }
        return false;
    }

    // ================================================================== 开结界

    /** 双手仅在激活时校验。重复按键不续时；切换武器不改变光柱伤害。 */
    public static void activateByKey(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.hasDisconnected() || isBarrierActiveWearer(player)) return;
        ItemStack stack = XlvbModLookup.findFirstHeldStack(player, s -> s.getItem() instanceof ZhenWo);
        ItemVariantDefinition definition = stack.isEmpty() ? null : definitionOf(stack);
        if (definition == null || !VARIANT_ID.equals(definition.id().getPath())) return;
        int duration = XlvbConfig.ZHEN_WO_BARRIER_DURATION_SECONDS.get() * 20;
        if (duration <= 0) return;
        float damage = ((float) XlvbBoundAttributeSnapshots.inputResistance(stack) / 100.0F)
                * (float) XlvbBoundAttributeSnapshots.inputMaxHealth(stack);
        BARRIERS.put(player, new Barrier(player.getServer().getTickCount() + duration, damage));
        player.setHealth(player.getMaxHealth());
    }

    /** 到期判定使用服务端时钟，即使本 tick 尚未执行玩家回调也不会多保护一击。 */
    public static int barrierTicksOf(@Nullable LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return 0;
        Barrier barrier = BARRIERS.get(entity);
        if (barrier == null || entity.getServer() == null) return 0;
        return barrier.remaining(entity.getServer().getTickCount());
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
                XlAttributes.imaginaryDamageResistance().value().getDescriptionId());
        builder.line(Component.translatable("item.xlvergilbaubles.zhen_wo.all_attributes",
                String.format("%.0f", XlvbConfig.ZHEN_WO_ALL_ATTRIBUTES_PERCENT.get() * 100))
                .withStyle(ChatFormatting.GOLD));
        builder.modifier(1.0D, "%.0f", Attributes.KNOCKBACK_RESISTANCE.value().getDescriptionId());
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
     * 持有者当前的虚数伤害预览（光柱一击的伤害）；非本地/无持有者时为 0。
     *
     * <p>旧实现直接调 {@code TaczCuriosClientTooltip.resolveWearer(stack)}；这里等价地取
     * 「本地玩家是否手持装有真我的武器」，客户端专属的 {@code Minecraft} 访问被封在
     * {@code client.ZhenWoTooltipPreview} 里，经物理端判定延迟解析，
     * 服务端永远不会触碰那个类。</p>
     */
    private static double resolveImaginaryDamage(ItemStack stack, @Nullable Level level) {
        return (XlvbBoundAttributeSnapshots.inputResistance(stack) / 100.0D)
                * XlvbBoundAttributeSnapshots.inputMaxHealth(stack);
    }
}
