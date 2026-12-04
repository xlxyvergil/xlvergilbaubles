package com.xlxyvergil.xlvergilbaubles.event;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.event.HeavenFireBleedingSettlementEvent;
import com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementHandler;
import com.xlxyvergil.xlvergilbaubles.items.EdenStar;
import com.xlxyvergil.xlvergilbaubles.items.HeavenFireJudgment;
import com.xlxyvergil.xlvergilbaubles.items.Mebius;
import com.xlxyvergil.xlvergilbaubles.items.PadoPhilipis;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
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
        // S6：成就结算先于「击杀者必须是生物」这条守卫 —— 玩家自身死亡（playerKilled 视角）
        // 同样要结算，且原版末影龙这类目标的致死伤害责任实体常为空，被守卫挡掉就永远拿不到成就。
        XlAchievementHandler.onLivingDeath(event);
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
        // S6：griseo→huishi_zhijuan 主链要求钓 200 条鱼
        XlAchievementHandler.onItemFished(player);
    }

    // ------------------------------------------------------------------ S6 成就计数

    /**
     * 天火流血结算：{@code bleeding_settlement} 触发器的唯一入口。
     *
     * <p>旧工程在同一位置（tcclib 的结算事件、实体为未死亡玩家）挂了监听器，但函数体是空的，
     * 这条成就的授予逻辑实际从未生效；本工程按旧挂点的守卫语义（只认未死亡的玩家）补上授予。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onBleedingSettlement(HeavenFireBleedingSettlementEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        if (event.isDead()) {
            return;
        }
        if (entity instanceof ServerPlayer player) {
            XlAchievementHandler.onBleedingSettlement(player);
        }
    }

    /** 吃鱼：{@code fish_food_eaten} 计数（只认鱼类，不认其它食物）。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onItemUseFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack stack = event.getItem();
        if (stack.isEmpty() || !stack.is(ItemTags.FISHES)) {
            return;
        }
        XlAchievementHandler.onFishEaten(player);
    }

    /** 合成物品：{@code items_crafted} 计数。 */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            XlAchievementHandler.onItemsCrafted(player);
        }
    }

    /**
     * 治愈僵尸村民：{@code zombie_villager_cured} 计数。
     *
     * <p>挂在「喂金苹果」这一次交互上而不是转换完成时：{@code LivingConversionEvent.Post} 不带
     * 施治者信息（{@code ZombieVillager.conversionStarter} 是私有字段且无 getter），
     * 而玩家手持金苹果对虚弱僵尸村民右键即必定开始转换，计数点在这里既准确又不依赖反射。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onCureZombieVillager(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(event.getTarget() instanceof ZombieVillager zombieVillager)) {
            return;
        }
        if (!zombieVillager.hasEffect(MobEffects.WEAKNESS)) {
            return;
        }
        ItemStack held = player.getItemInHand(event.getHand());
        if (!held.is(Items.GOLDEN_APPLE)) {
            return;
        }
        XlAchievementHandler.onZombieVillagerCured(player);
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
     * 玩家达成成就（{@link AdvancementEvent.AdvancementEarnEvent}）→ 进化链结算 + 自动成就回授。
     *
     * <p>这是整条 S6 进化链的<b>唯一入口</b>：旧工程在同一个事件上由
     * {@code AchievementEventListener} 承担同样职责（{@code AchievementRewards.execute} +
     * {@code autoAchievements} + 真我兜底）。本类只做「服务端 + 玩家」守卫后转调
     * {@link XlAchievementHandler#onAdvancementEarned}。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onAdvancementEarned(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            XlAchievementHandler.onAdvancementEarned(player, event.getAdvancement().getId());
        }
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
