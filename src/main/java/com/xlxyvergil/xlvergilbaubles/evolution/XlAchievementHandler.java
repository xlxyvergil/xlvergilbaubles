package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/**
 * 成就触发入口：把「游戏里发生了什么」翻译成「哪条成就该加进度」。
 *
 * <p><b>分层约定</b>：本类只做「按 trigger 取定义 → 条件匹配 → 记账/授予」，
 * 不注册任何 {@code @SubscribeEvent}。事件分派留在 {@code event} 包的分派类里，
 * 分派类只负责守卫（客户端/空值/去重）然后转调本类的静态方法——与 S5 的既有约定一致。</p>
 *
 * <p><b>去重</b>：同一次击杀可能同时命中 {@code LivingDeathEvent} 与 TACZ 的
 * {@code EntityKillByGunEvent}，旧工程用 {@code KillEventDedupe(entityUUID, gameTime)} 保证只算一次，
 * 本类用同口径的小表实现（按 gameTime 判定，40 tick 后自然失效）。</p>
 */
public final class XlAchievementHandler {

    /** 终章「真我」的成就 id：任何成就达成后都试一次，前置全完成才真正授予（旧 {@code AchievementEventListener} 同款兜底）。 */
    public static final ResourceLocation ZHEN_WO_ACHIEVEMENT = Xlvergilbaubles.id("zhen_wo");

    /** 击杀去重表：被击杀实体 → 处理时的 gameTime（{@code gun_kill} / 死亡视角共用）。 */
    private static final Map<UUID, Long> COUNTED_KILLS = new HashMap<>();

    /**
     * 爆头击杀去重表：与 {@link #COUNTED_KILLS} <b>完全独立</b>。
     *
     * <p>TACZ 的致死顺序是「先 {@code hurt()} 致死 → 死亡事件 → 之后才 post
     * {@code EntityKillByGunEvent}」，若两张表共用，死亡事件那一跳会先把
     * {@code (UUID, gameTime)} 写进去，随后的枪械击杀事件必定被判为重复而整段 return，
     * {@code gun_headshot_kill} 就永远加不到进度。旧工程本来就是
     * {@code GUN_KILL_DEDUPE} / {@code HEADSHOT_KILL_DEDUPE} 两张表，这里回归同口径。</p>
     */
    private static final Map<UUID, Long> COUNTED_HEADSHOT_KILLS = new HashMap<>();

    /**
     * 运行时调试开关：{@code -Dxlvb.debug=true} 才输出成就记账日志，默认关闭。
     *
     * <p>只读系统属性，不影响游戏行为；正式环境不传该参数即为全静默。</p>
     */
    private static final boolean DEBUG = Boolean.getBoolean("xlvb.debug");

    private XlAchievementHandler() {
    }

    // ------------------------------------------------------------------ 成就达成

    /**
     * 玩家达成某个 advancement 后的结算：发放奖励 + 联动自动成就。
     *
     * <p><b>这里不做进化</b>：旧工程 {@code AchievementRewards.execute} 的 {@code evolve} 分支是
     * 注释 + {@code return false}，成就不负责改物品；真正的进化是玩家把<b>已绑定的源饰品</b>和
     * <b>崩坏结晶</b>放进铁砧手动合成，由 {@link XlEvolutionExecutor#onAnvilUpdate}
     * （注册于 {@code event/XlvbAnvilEvents}）结算。</p>
     *
     * <p>成就在这里只负责两件事：① {@code grant} 类奖励发货；② 结算该成就的
     * {@code autoAchievements}——旧 {@code AchievementEventListener.onAdvancementEarned} 是在达成时
     * 无条件授予的，与进化是否真的发生无关，故保持同一时点。</p>
     *
     * @param player        达成者
     * @param advancementId 成就 id
     */
    public static void onAdvancementEarned(ServerPlayer player, ResourceLocation advancementId) {
        if (player == null || advancementId == null) {
            return;
        }
        // 1) grant 奖励（旧 AchievementRewards.executeGrant 的正位）
        XlAchievementDefinition definition = XlAchievementDefinitions.get(advancementId);
        if (definition != null && definition.isEnabled()) {
            XlEvolutionExecutor.grant(player, definition);
        }
        // 2) 联动自动成就（旧 AchievementEventListener 同款：达成即授，不看物品有没有变）
        for (XlEvolutionDefinition edge : XlEvolutionRegistry.forAchievement(advancementId)) {
            XlEvolutionExecutor.awardAutoAchievements(player, edge.autoAchievements());
        }
        // 3) 终章兜底：12 个系列的终局成就全部完成时授予「真我」
        XlEvolutionExecutor.awardAutoAchievements(player, List.of(ZHEN_WO_ACHIEVEMENT));
    }

    // ------------------------------------------------------------------ 击杀类

    /**
     * 死亡事件的完整结算：击杀者视角（{@code living_death} + 子弹击杀的 {@code gun_kill}），
     * 以及被击杀者是玩家时的「自身死亡」视角。
     *
     * <p><b>为什么枪械击杀也挂在这里</b>：原版末影龙被压到 0 血会走 DYING 而不是直接死亡，
     * TACZ 的 {@code EntityKillByGunEvent} 在这种目标上不会触发；而数据里两条终局链都要求
     * 「用狙击枪击杀末影龙」。旧工程同样是在死亡事件里用 {@code source.getDirectEntity()}
     * 是否为 {@code tacz:bullet} 反查枪械，本类保持同一口径。</p>
     */
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity killed = event.getEntity();
        if (killed == null || killed.level().isClientSide) {
            return;
        }
        Entity killerEntity = resolveKillerEntity(event.getSource(), killed);
        if (isDuplicate(killed)) {
            if (DEBUG) {
                Xlvergilbaubles.LOGGER.info(
                        "[XLVB][achievements][debug] onLivingDeath -> 同实体同 tick 已结算，跳过 killed={} tick={}",
                        killed.getUUID(), killed.level().getGameTime());
            }
            return;
        }
        ServerPlayer killerPlayer = killerEntity instanceof ServerPlayer serverPlayer ? serverPlayer : null;
        if (killerPlayer != null) {
            if (DEBUG) {
                Xlvergilbaubles.LOGGER.info(
                        "[XLVB][achievements][debug] onLivingDeath -> living_death 记账 player={} killed={} tick={}",
                        killerPlayer.getGameProfile().getName(), killed.getUUID(), killed.level().getGameTime());
            }
            runTrigger(killerPlayer, XlAchievementDefinition.TRIGGER_LIVING_DEATH, false, killed, killerEntity, null);
            ResourceLocation gunId = resolveGunId(event.getSource());
            if (gunId != null) {
                if (DEBUG) {
                    Xlvergilbaubles.LOGGER.info(
                            "[XLVB][achievements][debug] onLivingDeath -> gun_kill 记账 player={} killed={} gun={} tick={}",
                            killerPlayer.getGameProfile().getName(), killed.getUUID(), gunId,
                            killed.level().getGameTime());
                }
                runTrigger(killerPlayer, XlAchievementDefinition.TRIGGER_GUN_KILL, false, killed, killerEntity, gunId);
            }
        }
        if (killed instanceof ServerPlayer victim) {
            runTrigger(victim, XlAchievementDefinition.TRIGGER_LIVING_DEATH, true, killed, killerEntity, null);
        }
    }

    /**
     * TACZ 的「枪械击杀」事件（带了爆头信息），用于 {@code gun_kill} 与 {@code gun_headshot_kill}。
     *
     * <p><b>两张去重表分开记账</b>：{@code gun_kill} 与死亡事件共用 {@link #COUNTED_KILLS}
     * （死亡事件里已经用 {@code resolveGunId} 反查过一次子弹击杀，这里不能重复加），
     * 而 {@code gun_headshot_kill} 只用 {@link #COUNTED_HEADSHOT_KILLS}——死亡事件永远不碰这张表，
     * 所以同一次击杀在「死亡事件已经记过 gun_kill」之后仍然能记一次爆头击杀。</p>
     */
    public static void onGunKill(@Nullable LivingEntity attacker, @Nullable LivingEntity killed,
            @Nullable ResourceLocation gunId, boolean headshot) {
        if (!(attacker instanceof ServerPlayer player) || killed == null || gunId == null) {
            return;
        }
        if (killed.level().isClientSide) {
            return;
        }
        if (!isDuplicate(killed)) {
            if (DEBUG) {
                Xlvergilbaubles.LOGGER.info(
                        "[XLVB][achievements][debug] onGunKill -> gun_kill 记账 player={} killed={} gun={} tick={}",
                        player.getGameProfile().getName(), killed.getUUID(), gunId,
                        killed.level().getGameTime());
            }
            runTrigger(player, XlAchievementDefinition.TRIGGER_GUN_KILL, false, killed, attacker, gunId);
        } else if (DEBUG) {
            Xlvergilbaubles.LOGGER.info(
                    "[XLVB][achievements][debug] onGunKill -> gun_kill 被判重复，跳过（死亡事件已记）killed={} tick={}",
                    killed.getUUID(), killed.level().getGameTime());
        }
        if (headshot && !isDuplicateHeadshot(killed)) {
            if (DEBUG) {
                Xlvergilbaubles.LOGGER.info(
                        "[XLVB][achievements][debug] onGunKill -> gun_headshot_kill 记账 player={} killed={} gun={} tick={}",
                        player.getGameProfile().getName(), killed.getUUID(), gunId,
                        killed.level().getGameTime());
            }
            runTrigger(player, XlAchievementDefinition.TRIGGER_GUN_HEADSHOT_KILL, false, killed, attacker, gunId);
        } else if (headshot && DEBUG) {
            Xlvergilbaubles.LOGGER.info(
                    "[XLVB][achievements][debug] onGunKill -> gun_headshot_kill 被判重复，跳过 killed={} tick={}",
                    killed.getUUID(), killed.level().getGameTime());
        }
    }

    // ------------------------------------------------------------------ 计数类

    /** 钓到鱼：计数器 +1 后即时结算 {@code fish_caught}。 */
    public static void onItemFished(ServerPlayer player) {
        bumpAndCheck(player, XlAchievementDefinition.TRIGGER_FISH_CAUGHT, customStatKey("fish_caught"));
    }

    /** 吃鱼：计数器 +1 后即时结算 {@code fish_food_eaten}。 */
    public static void onFishEaten(ServerPlayer player) {
        bumpAndCheck(player, XlAchievementDefinition.TRIGGER_FISH_FOOD_EATEN, customStatKey("fish_food_eaten"));
    }

    /** 合成物品：计数器 +1 后即时结算 {@code items_crafted}。 */
    public static void onItemsCrafted(ServerPlayer player) {
        bumpAndCheck(player, XlAchievementDefinition.TRIGGER_ITEMS_CRAFTED, customStatKey("items_crafted"));
    }

    /** 治愈僵尸村民：计数器 +1 后即时结算 {@code zombie_villager_cured}。 */
    public static void onZombieVillagerCured(ServerPlayer player) {
        bumpAndCheck(player, XlAchievementDefinition.TRIGGER_ZOMBIE_VILLAGER_CURED,
                customStatKey("zombie_villager_cured"));
    }

    /** 天火流血结算：{@code bleeding_settlement}。 */
    public static void onBleedingSettlement(ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (XlAchievementDefinition def : XlAchievementDefinitions.byTrigger(
                XlAchievementDefinition.TRIGGER_BLEEDING_SETTLEMENT)) {
            if (!canAward(player, def)) {
                continue;
            }
            if (!XlAchievementMatcher.matchesStatBiomeConditions(player, def)) {
                continue;
            }
            XlAchievementMachine.awardAll(player, def.id(), def.targetCount());
        }
    }

    /**
     * 袭击胜利：每次 +1 步（旧工程 Mixin 口径：参与玩家各记一次）。
     *
     * <p><b>唯一调用方是 {@code mixin/RaidMixin}</b>：原版「村庄英雄」成就每位玩家只能拿一次，
     * 不能当作多次袭击的信号源；mixin 在每次 {@code Raid} 胜利时直接调本方法。</p>
     */
    public static void handleRaidVictory(ServerPlayer player) {
        if (player == null || player.isSpectator()) {
            return;
        }
        for (XlAchievementDefinition def : XlAchievementDefinitions.byTrigger(
                XlAchievementDefinition.TRIGGER_RAID_VICTORY)) {
            if (!canAward(player, def)) {
                continue;
            }
            if (!XlAchievementMatcher.matchesStatBiomeConditions(player, def)) {
                continue;
            }
            XlAchievementMachine.awardSteps(player, def.id(), def.targetCount(), 1);
        }
    }

    // ------------------------------------------------------------------ 轮询类

    /**
     * 玩家 tick 轮询：{@code stat_polling} / {@code play_time} 每 20 tick 评一次，
     * {@code biome_visit} 每 20 tick 记一次到访并评一次。
     *
     * <p>调用方已保证只在服务端、非旁观、且做了 tick 取模。</p>
     */
    public static void onPlayerTick(ServerPlayer player) {
        if (player == null) {
            return;
        }
        XlAchievementMachine.recordCurrentBiome(player);
        pollTrigger(player, XlAchievementDefinition.TRIGGER_STAT_POLLING);
        pollTrigger(player, XlAchievementDefinition.TRIGGER_PLAY_TIME);
        pollBiomeTrigger(player);
    }

    private static void pollTrigger(ServerPlayer player, String trigger) {
        for (XlAchievementDefinition def : XlAchievementDefinitions.byTrigger(trigger)) {
            if (!canAward(player, def)) {
                continue;
            }
            if (!XlAchievementMatcher.matchesStatBiomeConditions(player, def)) {
                continue;
            }
            String stat = def.conditions() == null ? null : def.conditions().stat();
            if (stat == null) {
                continue;
            }
            if (XlAchievementMachine.statValue(player, stat) < def.targetCount()) {
                continue;
            }
            XlAchievementMachine.awardAll(player, def.id(), def.targetCount());
        }
    }

    /**
     * {@code biome_visit}：数据里两种写法都出现过——写 {@code biome} 的查群系到访表，
     * 只写 {@code dimension} 的查维度到访表（旧工程同款）。
     */
    private static void pollBiomeTrigger(ServerPlayer player) {
        for (XlAchievementDefinition def : XlAchievementDefinitions.byTrigger(
                XlAchievementDefinition.TRIGGER_BIOME_VISIT)) {
            if (!canAward(player, def)) {
                continue;
            }
            XlAchievementDefinition.Conditions conditions = def.conditions();
            if (conditions == null) {
                continue;
            }
            for (String curio : conditions.equippedCurios()) {
                if (!XlAchievementMatcher.hasEquipped(player, curio)) {
                    continue;
                }
            }
            if (!XlAchievementMatcher.matchesStatBiomeConditions(player, def)) {
                // 维度条件写成「已到访」而不是「当前就在」：数据里 biome_visit 的维度指的是目的地
                if (conditions.dimension() == null
                        || !XlAchievementMachine.hasVisitedDimension(player, conditions.dimension())) {
                    continue;
                }
            }
            boolean matched;
            if (conditions.biome() != null) {
                matched = XlAchievementMachine.hasVisitedBiome(player, conditions.biome());
            } else if (conditions.dimension() != null) {
                matched = XlAchievementMachine.hasVisitedDimension(player, conditions.dimension());
            } else {
                matched = false;
            }
            if (matched) {
                XlAchievementMachine.awardAll(player, def.id(), def.targetCount());
            }
        }
    }

    // ------------------------------------------------------------------ 内部

    /**
     * 跑一遍某 trigger 下的全部定义。
     *
     * @param player      目标玩家
     * @param trigger     触发类型
     * @param playerKilled {@code living_death} 专用视角
     * @param killed      被击杀实体（可为 null）
     * @param otherEntity 击杀者实体（可为 null）
     * @param gunId       枪械 id（击杀类才有）
     */
    private static void runTrigger(ServerPlayer player, String trigger, boolean playerKilled,
            @Nullable LivingEntity killed, @Nullable Entity otherEntity, @Nullable ResourceLocation gunId) {
        for (XlAchievementDefinition def : XlAchievementDefinitions.byTrigger(trigger)) {
            if (!canAward(player, def)) {
                continue;
            }
            if (!XlAchievementDefinition.TRIGGER_LIVING_DEATH.equals(trigger)
                    && !playerKilled == def.playerKilled()) {
                continue;
            }
            boolean matched = switch (trigger) {
                case XlAchievementDefinition.TRIGGER_GUN_KILL,
                     XlAchievementDefinition.TRIGGER_GUN_HEADSHOT_KILL ->
                        XlAchievementMatcher.matchesKillConditions(player, killed, gunId, def);
                case XlAchievementDefinition.TRIGGER_LIVING_DEATH ->
                        XlAchievementMatcher.matchesDeathConditions(player, killed, otherEntity, def);
                default -> XlAchievementMatcher.matchesStatBiomeConditions(player, def);
            };
            if (!matched) {
                continue;
            }
            // 分派条件与旧工程两条击杀事件处理器一致：kills 多于一条就逐目标计数，
            // 与 mode 无关（旧 isMultiTypeKill() 全工程无调用点，是死代码）。
            if (def.hasMultipleKillTargets() && killed != null) {
                XlAchievementMachine.awardMultiTypeKill(player, def, killed);
            } else {
                XlAchievementMachine.awardSteps(player, def.id(), def.targetCount(), 1);
            }
        }
    }

    /** 通用「计数器 +1 → 结算」流程。 */
    private static void bumpAndCheck(ServerPlayer player, String trigger, String counterKey) {
        if (player == null) {
            return;
        }
        XlAchievementMachine.addCounter(player, counterKey, 1);
        for (XlAchievementDefinition def : XlAchievementDefinitions.byTrigger(trigger)) {
            if (!canAward(player, def)) {
                continue;
            }
            if (!XlAchievementMatcher.matchesStatBiomeConditions(player, def)) {
                continue;
            }
            String stat = def.conditions() != null && def.conditions().stat() != null
                    ? def.conditions().stat()
                    : counterKey;
            if (XlAchievementMachine.statValue(player, stat) < def.targetCount()) {
                continue;
            }
            XlAchievementMachine.awardAll(player, def.id(), def.targetCount());
        }
    }

    /** 是否还能授予：启用 → 有奖励 → 未达成 → 前置满足。 */
    private static boolean canAward(ServerPlayer player, XlAchievementDefinition def) {
        if (def == null || !def.isEnabled() || def.reward() == null) {
            return false;
        }
        if (XlAchievementMachine.isDone(player, def.id())) {
            return false;
        }
        return XlAchievementMachine.arePrerequisitesMet(player, def);
    }

    /** 击杀者解析：伤害源的责任实体，为空时回退 {@code getKillCredit()}（对应「被凋灵杀死」这类无 owner 情况）。 */
    @Nullable
    private static Entity resolveKillerEntity(net.minecraft.world.damagesource.DamageSource source,
            LivingEntity killed) {
        Entity entity = source.getEntity();
        return entity != null ? entity : killed.getKillCredit();
    }

    /**
     * 致死伤害是否由子弹造成；是则反查枪械 id。
     *
     * <p>用类名判定而不是硬依赖 {@code EntityKineticBullet} 类型：TACZ 的弹体类在不同版本里
     * 有过改名，类名字符串判定不会因为缺类而抛 {@code NoClassDefFoundError}。</p>
     */
    @Nullable
    private static ResourceLocation resolveGunId(net.minecraft.world.damagesource.DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct == null) {
            return null;
        }
        String className = direct.getClass().getName();
        if (!"com.tacz.guns.entity.EntityKineticBullet".equals(className)) {
            return null;
        }
        try {
            var method = direct.getClass().getMethod("getGunId");
            Object value = method.invoke(direct);
            return value instanceof ResourceLocation id ? id : null;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            Xlvergilbaubles.LOGGER.debug("[XLVB][achievements] 读取子弹枪械 id 失败：{}", exception.toString());
            return null;
        }
    }

    /** 同一次击杀的 {@code gun_kill} / 死亡视角只结算一次（同实体 + 同 gameTime）。 */
    private static boolean isDuplicate(LivingEntity killed) {
        return countOnce(COUNTED_KILLS, killed);
    }

    /**
     * 同一次击杀的 {@code gun_headshot_kill} 只结算一次（同实体 + 同 gameTime）。
     *
     * <p>独立于 {@link #isDuplicate}：死亡事件不会写这张表，所以「死亡事件已经记过 gun_kill」
     * 不会把随后枪械击杀事件里的爆头分支一起吞掉；同一 tick 里多颗弹丸打同一目标仍只算一次。</p>
     */
    private static boolean isDuplicateHeadshot(LivingEntity killed) {
        return countOnce(COUNTED_HEADSHOT_KILLS, killed);
    }

    /**
     * 「按 UUID + gameTime 只算一次」的统一实现：检查时顺手写入，容量超 256 时清掉 40 tick 前的旧记录。
     *
     * @return {@code true} 表示这次是重复（调用方应跳过记账）
     */
    private static boolean countOnce(Map<UUID, Long> table, LivingEntity killed) {
        long gameTime = killed.level().getGameTime();
        UUID uuid = killed.getUUID();
        Long previous = table.get(uuid);
        if (previous != null && previous == gameTime) {
            return true;
        }
        table.put(uuid, gameTime);
        if (table.size() > 256) {
            table.entrySet().removeIf(entry -> gameTime - entry.getValue() > 40L);
        }
        return false;
    }

    /** 本模组命名空间的自定义计数键。 */
    public static String customStatKey(String path) {
        return Xlvergilbaubles.MODID + ":" + path;
    }

    /** 玩家是否佩戴了某变体（对外暴露给数据校验/调试）。 */
    public static boolean hasEquipped(Player player, String variantId) {
        return XlAchievementMatcher.hasEquipped(player, variantId);
    }

    /** 发放饰品（grant 奖励的公共入口）。 */
    public static void grantItem(ServerPlayer player, ItemStack stack) {
        XlEvolutionExecutor.give(player, stack);
    }
}
