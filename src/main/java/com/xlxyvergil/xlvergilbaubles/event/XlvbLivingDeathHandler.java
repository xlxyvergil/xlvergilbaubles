package com.xlxyvergil.xlvergilbaubles.event;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.raid.Raider;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * 通用击杀计数：{@code kill} 与它的三个旧别名（{@code kill_undead} / {@code kill_arthropod} /
 * {@code kill_illager}），外加体型差两项（{@code kill_taller} / {@code kill_shorter}）。
 *
 * <p>对应旧版的 {@code LivingDeathEventHandler}：挂在 {@link LivingDeathEvent} 上，
 * 只关心「击杀者是谁」，不要求是枪。枪械那一类由 {@link XlvbGunKillHandler} 单独处理 ——
 * 两者是两条独立的监听器，各自持有自己的去重表，所以同一次死亡在两边都能各计一次。</p>
 *
 * <p>击杀者解析先取伤害源的责任实体（弹射物给出的是它的发射者），
 * 为空时回退到原版的击杀信用 —— 凋灵之首在没有 owner 时走 magic 伤害，
 * {@code getEntity()} 是 null，只有 {@code getKillCredit()} 还记着是谁打的。</p>
 *
 * <p><b>1.21.1 迁移点（实体类别枚举已删除）</b>：{@code LivingEntity#getMobType()} 与那个枚举
 * 在 1.20.5 被移除，改由实体类型标签表达同一语义
 * （见 {@code EntityTypeTags#UNDEAD} / {@code #ARTHROPOD}）。掠夺者一类没有原版标签，
 * 仍旧按 {@link Raider} 基类判定，与源侧完全一致。</p>
 */
public final class XlvbLivingDeathHandler {

    /** 同一被击杀实体的重复死亡去重（复活类模组 / 异常重入时兜底）。本类独占一个实例。 */
    private static final long DEDUP_WINDOW_TICKS = 40L;
    private static final int DEDUP_SWEEP_EVERY = 256;
    private static final Map<UUID, Long> RECENT_DEATHS = new ConcurrentHashMap<>();
    private static int sweepCounter;

    private static final double HEIGHT_EPSILON = 1.0E-3;

    private XlvbLivingDeathHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }

        Entity killerEntity = event.getSource().getEntity();
        if (killerEntity == null) {
            killerEntity = victim.getKillCredit();
        }
        if (!(killerEntity instanceof ServerPlayer killer)) {
            return;
        }
        if (killer == victim) {
            return;
        }
        if (isDuplicate(victim)) {
            return;
        }

        // 通用击杀：由每个变体自己的 eventTarget 决定收不收这一记。
        // eventTarget 为空的变体（"任意击杀"）在这里恒为 true。
        XlvbEventCounter.addFiltered(killer, XlvbEventCurioEvents.EVENT_KILL, 1,
                (def, tag) -> XlvbEventCurioEvents.matchesTarget(def.effectiveTarget(tag), victim)
                        && def.effectiveCondition(tag).matches(killer, victim),
                XlEventWitness.ofKill(killer, victim, null));

        // 旧类型保留为兼容别名：这些变体的 eventType 本身就带着筛选语义，不再看 eventTarget。
        if (victim.getType().is(EntityTypeTags.UNDEAD)) {
            XlvbEventCounter.add(killer, XlvbEventCurioEvents.EVENT_KILL_UNDEAD, 1);
        }
        if (victim.getType().is(EntityTypeTags.ARTHROPOD)) {
            XlvbEventCounter.add(killer, XlvbEventCurioEvents.EVENT_KILL_ARTHROPOD, 1);
        }
        // 原版没有 illager 标签，用 Raider 基类判定（掠夺者/卫道士/唤魔者/幻术师/劫掠兽）。
        if (victim instanceof Raider) {
            XlvbEventCounter.add(killer, XlvbEventCurioEvents.EVENT_KILL_ILLAGER, 1);
        }

        // 体型差：拿碰撞箱高度比。玩家的 1.8 格是所有生物尺寸表里的基准线，
        // 用 getBbHeight() 而不是模型 JSON，才能把蜘蛛（0.9）、末影人（2.9）这类
        // 碰撞箱与外观一致的实体和坐着/游泳等姿态变化一起算对。
        if (victim.getBbHeight() > killer.getBbHeight() + HEIGHT_EPSILON) {
            XlvbEventCounter.add(killer, XlvbEventCurioEvents.EVENT_KILL_TALLER, 1);
        } else if (victim.getBbHeight() < killer.getBbHeight() - HEIGHT_EPSILON) {
            XlvbEventCounter.add(killer, XlvbEventCurioEvents.EVENT_KILL_SHORTER, 1);
        }
    }

    private static boolean isDuplicate(LivingEntity victim) {
        long gameTime = victim.level().getGameTime();
        UUID id = victim.getUUID();
        Long previous = RECENT_DEATHS.put(id, gameTime);
        if (previous != null && gameTime - previous <= DEDUP_WINDOW_TICKS) {
            return true;
        }
        if (++sweepCounter % DEDUP_SWEEP_EVERY == 0) {
            RECENT_DEATHS.entrySet().removeIf(entry -> gameTime - entry.getValue() > DEDUP_WINDOW_TICKS);
        }
        return false;
    }
}
