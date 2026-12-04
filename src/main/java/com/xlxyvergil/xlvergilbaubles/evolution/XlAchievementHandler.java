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

    /** 原版「村庄英雄」成就 id：作为 {@code raid_victory} 的原生信号源（见 {@link #handleRaidVictory}）。 */
    public static final ResourceLocation HERO_OF_THE_VILLAGE = new ResourceLocation("minecraft",
            "adventure/hero_of_the_village");

    /** 终章「真我」的成就 id：任何成就达成后都试一次，前置全完成才真正授予（旧 {@code AchievementEventListener} 同款兜底）。 */
    public static final ResourceLocation ZHEN_WO_ACHIEVEMENT = Xlvergilbaubles.id("zhen_wo");

    /** 击杀去重表：被击杀实体 → 处理时的 gameTime。 */
    private static final Map<UUID, Long> COUNTED_KILLS = new HashMap<>();

    private XlAchievementHandler() {
    }

    // ------------------------------------------------------------------ 成就达成

    /**
     * 玩家达成某个 advancement 后的结算：发放奖励 + 联动自动成就 + （村庄英雄）袭击胜利。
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
        if (HERO_OF_THE_VILLAGE.equals(advancementId)) {
            handleRaidVictory(player);
        }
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
            return;
        }
        ServerPlayer killerPlayer = killerEntity instanceof ServerPlayer serverPlayer ? serverPlayer : null;
        if (killerPlayer != null) {
            runTrigger(killerPlayer, XlAchievementDefinition.TRIGGER_LIVING_DEATH, false, killed, killerEntity, null);
            ResourceLocation gunId = resolveGunId(event.getSource());
            if (gunId != null) {
                runTrigger(killerPlayer, XlAchievementDefinition.TRIGGER_GUN_KILL, false, killed, killerEntity, gunId);
            }
        }
        if (killed instanceof ServerPlayer victim) {
            runTrigger(victim, XlAchievementDefinition.TRIGGER_LIVING_DEATH, true, killed, killerEntity, null);
        }
    }

    /**
     * TACZ 的「枪械击杀」事件（带了爆头信息），用于 {@code gun_headshot_kill}。
     *
     * <p>与 {@link #onLivingDeath} 共用去重表：同一次击杀不会既加 1 又加 1。</p>
     */
    public static void onGunKill(@Nullable LivingEntity attacker, @Nullable LivingEntity killed,
            @Nullable ResourceLocation gunId, boolean headshot) {
        if (!(attacker instanceof ServerPlayer player) || killed == null || gunId == null) {
            return;
        }
        if (killed.level().isClientSide) {
            return;
        }
        if (isDuplicate(killed)) {
            return;
        }
        runTrigger(player, XlAchievementDefinition.TRIGGER_GUN_KILL, false, killed, attacker, gunId);
        if (headshot) {
            runTrigger(player, XlAchievementDefinition.TRIGGER_GUN_HEADSHOT_KILL, false, killed, attacker, gunId);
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

    /** 袭击胜利：每次 +1 步（旧工程 Mixin 口径：参与玩家各记一次）。 */
    private static void handleRaidVictory(ServerPlayer player) {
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
            // 只有「显式 mode: and + 多目标」才逐目标计数；其余（含 kills 多条但未写 mode）
            // 一律按 targetCount() 求和做单条累计 —— 旧工程 isMultiTypeKill() 同款判定。
            if (def.isMultiTypeKill() && killed != null) {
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

    /** 同一次击杀只结算一次（同实体 + 同 gameTime）。 */
    private static boolean isDuplicate(LivingEntity killed) {
        long gameTime = killed.level().getGameTime();
        UUID uuid = killed.getUUID();
        Long previous = COUNTED_KILLS.get(uuid);
        if (previous != null && previous == gameTime) {
            return true;
        }
        COUNTED_KILLS.put(uuid, gameTime);
        if (COUNTED_KILLS.size() > 256) {
            COUNTED_KILLS.entrySet().removeIf(entry -> gameTime - entry.getValue() > 40L);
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
