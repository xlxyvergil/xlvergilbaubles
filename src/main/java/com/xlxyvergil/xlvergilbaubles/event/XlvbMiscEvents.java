package com.xlxyvergil.xlvergilbaubles.event;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.items.EdenStar;
import com.xlxyvergil.xlvergilbaubles.items.HeavenFireJudgment;
import com.xlxyvergil.xlvergilbaubles.items.Mebius;
import com.xlxyvergil.xlvergilbaubles.items.PadoPhilipis;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * S5 的杂项事件分派器：治疗、死亡、效果否决、钓鱼、掉落、传送。
 *
 * <p><b>优先级理由</b>：</p>
 * <ul>
 *   <li>{@code LivingHealEvent} 取 NORMAL：{@link XlvbImaginaryHandler#onLivingHeal}
 *       已在 LOWEST 做「禁自然回血」的否决，天火审判的血量刷新必须在它之前跑，
 *       否则被否决的治疗会让刷新结果失真。</li>
 *   <li>{@code LivingDeathEvent} 取 LOWEST（§2.0 把死亡事件定为观察类）。</li>
 *   <li>{@code MobEffectEvent.Applicable} 取 HIGHEST：§2.0 里 LOWEST 已被
 *       {@link XlvbImaginaryHandler#onEffectApplicable} 占用（它「放行」本 mod 的虚数效果）。
 *       结界否决必须比它更早：戴结界者连虚数侵染也不该吃。</li>
 *   <li>钓鱼 / 掉落 / 传送取 NORMAL：纯增量逻辑，不与他人同事件同档竞争。</li>
 * </ul>
 */
public final class XlvbMiscEvents {

    private XlvbMiscEvents() {
    }

    // ------------------------------------------------------------------ 治疗

    /** 天火审判：任何治疗结算前先按当前血量刷一次档位效果。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        HeavenFireJudgment.onHealthChanged(entity);
    }

    // ------------------------------------------------------------------ 死亡

    /** 梅比乌斯：记一次击杀（内部按狙击门槛与已记录种类上限过滤）。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity killed = event.getEntity();
        if (killed.level().isClientSide) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof LivingEntity killer)) {
            return;
        }
        if (killer == killed) {
            return;
        }
        Mebius.recordKill(killer, killed);
    }

    // ------------------------------------------------------------------ 效果否决

    /**
     * 藏地的结界（ZhenWo）：结界激活期间否决一切负面效果。
     *
     * <p>该行为在 {@link ZhenWo} 的类 javadoc 里明确划给 S5，且物品侧没有对应入口，
     * 因此这里直接读 {@link ZhenWo#isBarrierActiveWearer} 的公开状态判定。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (event.getResult() == Event.Result.DENY) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        if (!(entity instanceof Player player)) {
            return;
        }
        if (!ZhenWo.isBarrierActiveWearer(player)) {
            return;
        }
        MobEffectInstance instance = event.getEffectInstance();
        if (instance == null) {
            return;
        }
        if (instance.getEffect().isBeneficial()) {
            return;
        }
        event.setResult(Event.Result.DENY);
    }

    // ------------------------------------------------------------------ 钓鱼 / 掉落

    /** 帕多菲利斯：钓到特殊物品（内部按霰弹枪与概率过滤）。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onItemFished(ItemFishedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        PadoPhilipis.rollFishingBonus(player);
    }

    /**
     * 帕多菲利斯：击杀掉落翻倍。
     *
     * <p>{@code LivingDropsEvent#getDrops()} 返回 {@code Collection<ItemEntity>}，而入口要求
     * {@code List<ItemEntity>}；不可强转时做一个浅拷贝——入口只对 {@link ItemEntity} 本身
     * 调 {@code stack.grow(...)}，不改动列表结构，拷贝不会丢效果。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        Collection<ItemEntity> drops = event.getDrops();
        if (drops == null || drops.isEmpty()) {
            return;
        }
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        List<ItemEntity> dropList = drops instanceof List<ItemEntity> existing
                ? existing
                : new ArrayList<>(drops);
        PadoPhilipis.applyDropDoubling(attacker, dropList);
    }

    // ------------------------------------------------------------------ 传送拦截

    /** 末影生物的传送（{@code EntityTeleportEvent.EnderEntity}）。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEnderEntityTeleport(EntityTeleportEvent.EnderEntity event) {
        blockTeleport(event, event.getEntityLiving());
    }

    /** 末影珍珠的落点传送。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onEnderPearlTeleport(EntityTeleportEvent.EnderPearl event) {
        blockTeleport(event, event.getPlayer());
    }

    /** 紫颂果传送。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onChorusFruitTeleport(EntityTeleportEvent.ChorusFruit event) {
        blockTeleport(event, event.getEntityLiving());
    }

    /** {@code /tp} 指令传送。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onTeleportCommand(EntityTeleportEvent.TeleportCommand event) {
        blockTeleport(event, event.getEntity());
    }

    /** {@code /spreadplayers} 指令传送。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onSpreadPlayersCommand(EntityTeleportEvent.SpreadPlayersCommand event) {
        blockTeleport(event, event.getEntity());
    }

    /**
     * 伊甸之星：范围内有佩戴者手持手枪时，禁止目标传送。
     *
     * <p>{@link EdenStar#blocksTeleport} 内部已做「服务端 + 玩家或女仆」过滤，
     * 这里只补一层空值保护；返回 true 时取消事件（Forge 的传送事件被取消即不传送）。</p>
     */
    private static void blockTeleport(EntityTeleportEvent event, @Nullable Entity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        if (EdenStar.blocksTeleport(entity)) {
            event.setCanceled(true);
        }
    }
}
