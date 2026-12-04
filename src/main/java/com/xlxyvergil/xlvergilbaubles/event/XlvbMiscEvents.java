package com.xlxyvergil.xlvergilbaubles.event;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.event.HeavenFireBleedingSettlementEvent;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.tcclib.util.LibEffectGuard;
import com.xlxyvergil.xlvergilbaubles.capability.XlAdaptationCapability;
import com.xlxyvergil.xlvergilbaubles.capability.XlPlayerDataCapability;
import com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementHandler;
import com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementMachine;
import com.xlxyvergil.xlvergilbaubles.items.EdenStar;
import com.xlxyvergil.xlvergilbaubles.items.Mebius;
import com.xlxyvergil.xlvergilbaubles.items.PadoPhilipis;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingConversionEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * S5 的杂项事件分派器：死亡、效果否决、钓鱼、掉落、传送。
 *
 * <p><b>优先级理由</b>：</p>
 * <ul>
 *   <li>{@code LivingDeathEvent} 取 LOWEST（§2.0 把死亡事件定为观察类）。
 *       它在观察层顺带清玩家的苦痛适应状态（只清运行时状态，不动物品 NBT）。</li>
 *   <li>{@code PlayerEvent.Clone} 取 NORMAL：把玩家侧能力（成就进度 / 适应状态）搬到克隆体，
 *       不改任何数值，只在自己的一份事件上写。</li>
 *   <li>{@code MobEffectEvent.Applicable} 取 HIGHEST：§2.0 里 LOWEST 已被
 *       {@link XlvbImaginaryHandler#onEffectApplicable} 占用（它「放行」本 mod 的虚数效果）。
 *       结界否决必须比它更早：戴结界者连虚数侵染也不该吃。</li>
 *   <li>钓鱼 / 掉落 / 传送取 NORMAL：纯增量逻辑，不与他人同事件同档竞争。</li>
 * </ul>
 */
public final class XlvbMiscEvents {

    /**
     * {@code ZombieVillager.conversionStarter} 的候选字段名：dev（mojmap）与生产（SRG）不同，
     * 见 {@link #conversionStarterOf}。
     */
    private static final String[] CONVERSION_STARTER_FIELDS = { "conversionStarter", "f_34360_" };

    /** 降级路径「转换完成时记给最近的玩家」的搜索半径（格）。 */
    private static final double NEAREST_STARTER_RADIUS = 16.0D;

    /** 降级 WARN 只打一次，避免每次治愈都刷屏。 */
    private static boolean conversionStarterWarned;

    private XlvbMiscEvents() {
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
        // 苦痛适应：死亡即清空（照旧版 AdaptationEventHandler 的 LivingDeathEvent → Handler::clear）。
        // 注意旧版清的是「适应状态」，物品 NBT 里的 Progress_/CapCounter_ 一个字都不动 —— 那是
        // 进化系统的事，只有进化时才重置目标档。守卫之前的早退分支（非生物击杀）也要清，所以放这里。
        if (killed instanceof Player player) {
            XlAdaptationCapability.clear(player);
        }
        if (!(event.getSource().getEntity() instanceof LivingEntity killer)) {
            return;
        }
        if (killer == killed) {
            return;
        }
        Mebius.recordKill(killer, killed);
    }

    /**
     * 玩家克隆（死亡重生 / 换维度 / 换存档实体）：把玩家侧能力搬过去。
     *
     * <p>为什么必须显式搬：能力挂在 {@link Player} 实体上，克隆会造一个新实体；
     * 旧版 Forge 的 {@code PlayerEvent.Clone} 只做「数据已由 Forge 深拷贝」的假设，
     * 这里不赌 —— {@code reviveCaps()} 之后从旧实体读、往新实体写，写完立刻
     * {@code invalidateCaps()}（旧实体随即丢弃，不 invalidate 会留下悬挂的 LazyOptional）。</p>
     *
     * <p><b>死亡与换维度的区别</b>（照旧版 {@code AdaptationEventHandler}）：
     * 死亡时适应状态<b>清空</b>（新的一条命从零开始适应），换维度时<b>复制</b>
     * （同一场战斗跨维度不该把层数洗掉）。成就进度/计数器两种情形都复制。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onPlayerClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        Player replacement = event.getEntity();
        if (replacement.level().isClientSide) {
            return;
        }
        original.reviveCaps();
        try {
            XlPlayerDataCapability.Handler fromData = XlPlayerDataCapability.get(original);
            XlPlayerDataCapability.Handler toData = XlPlayerDataCapability.get(replacement);
            if (fromData != null && toData != null) {
                toData.copyFrom(fromData);
            }
            if (event.isWasDeath()) {
                XlAdaptationCapability.clear(replacement);
                // 佩戴时长按「一条命」计量（旧 CurioPlaytimeTracker 的死亡清零），换维度不清零。
                XlAchievementMachine.resetWornTimeOnDeath(replacement instanceof ServerPlayer serverPlayer
                        ? serverPlayer
                        : null);
            } else {
                XlAdaptationCapability.Handler fromAdapt = XlAdaptationCapability.get(original);
                XlAdaptationCapability.Handler toAdapt = XlAdaptationCapability.get(replacement);
                if (fromAdapt != null && toAdapt != null) {
                    toAdapt.copyFrom(fromAdapt);
                }
            }
        } finally {
            original.invalidateCaps();
        }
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

    /**
     * 效果保护的第二层：拒绝「批量移除」路径把受保护效果清掉。
     *
     * <p><b>三层保护的分工</b>（与 tcclib {@code LibEffectGuard} 的文档同一口径）：</p>
     * <ul>
     *   <li>按名移除 {@code removeEffect} → {@code mixin/LivingEntityEffectProtectionMixin}（HEAD 取消）。</li>
     *   <li>取表再删 / 清空 → tcclib 的 {@code GuardedEffectMap}（本模组的命名空间需先在主类构造器里登记，
     *       见 {@code LibEffectGuard#registerNamespace}）。</li>
     *   <li>批量路径（{@code removeAllEffects}、牛奶桶、{@code /effect clear}）→ <b>本方法</b>：
     *       原版顺序是 post(Remove) → onEffectRemoved → iterator.remove()，只有在这一步取消，
     *       属性才不会被先清、实例却还留在表里。</li>
     * </ul>
     *
     * <p><b>为什么取 HIGHEST</b>：批量移除一旦被别的监听先放行就来不及了；
     * {@code Applicable} 那一档的 HIGHEST 已被 {@link #onEffectApplicable} 占用，但两者是不同事件，不冲突。</p>
     *
     * <p><b>死亡放行</b>：与 {@code GuardedEffectMap#protect} 的条件一致（{@code isDeadOrDying} 时不管），
     * 否则遗体清不干净、复活（{@code PlayerEvent.Clone}）会带着一身的锁定效果。</p>
     *
     * <p><b>自然到期不经过这里</b>（走 {@code MobEffectEvent.Expired}），所以不会出现「效果永远消不掉」。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEffectRemove(MobEffectEvent.Remove event) {
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide || entity.isDeadOrDying()) {
            return;
        }
        MobEffect effect = event.getEffect();
        if (effect == null || !LibEffectGuard.isProtectedEffect(effect)) {
            return;
        }
        // 只拦「还在生效」的实例：duration 已 <= 0 的属于到期/即将到期，放行更安全
        MobEffectInstance instance = event.getEffectInstance();
        if (instance != null && instance.getDuration() > 0) {
            event.setCanceled(true);
        }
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
     * <p><b>计数点在「治愈完成」而不是「喂金苹果」</b>：旧实现挂在
     * {@code PlayerInteractEvent.EntityInteract} 上，玩家一右键就 +1，玩家中途退出、僵尸被打死、
     * 或服务器重启都会留下一次假的治愈。旧工程挂的是
     * {@code LivingConversionEvent.Post}（{@code OLD/event/ZombieVillagerCureHandler.java:22}），
     * 本方法逐行对齐它。</p>
     *
     * <p><b>施治者怎么拿</b>：1.20.1 的 {@code LivingConversionEvent} 既没有 {@code ConversionType}，
     * 其 {@code Post} 也只有 {@code getEntity()} / {@code getOutcome()}——没有事件 API 能拿到「谁喂的
     * 金苹果」。旧工程的做法是读 {@code ZombieVillager} 的 {@code conversionStarter} 字段（旧工程靠
     * {@code accesstransformer.cfg} 把它 public 化，见
     * {@code OLD/../resources/META-INF/accesstransformer.cfg:13-14}），本工程没有 AT（另一个改动正在
     * 动 mixin/AT 相关资源，不与之抢文件），改用反射读同一个字段；字段在 dev 环境叫
     * {@code conversionStarter}、在生产环境的 SRG 里叫 {@code f_34360_}，两个名字都试。</p>
     *
     * <p><b>拿不到字段时的降级</b>：语义无法判定时才退到「转换完成即计数」——把这次治愈记给转换完成
     * 那一刻距离僵尸村民最近（16 格内）的玩家，并打一次 WARN 说明走了降级路径。这条路径在 1.20.1
     * 实际不会走到（字段恒定存在），保留它只是不让「拿不到施治者」变成静默丢计数。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onVillagerCured(LivingConversionEvent.Post event) {
        if (!(event.getEntity() instanceof ZombieVillager zombieVillager)) {
            return;
        }
        if (!(zombieVillager.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        UUID starter = conversionStarterOf(zombieVillager);
        if (starter != null) {
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(starter);
            if (player != null) {
                XlAchievementHandler.onZombieVillagerCured(player);
            }
            return;
        }
        if (!conversionStarterWarned) {
            conversionStarterWarned = true;
            Xlvergilbaubles.LOGGER.warn(
                    "读不到 ZombieVillager.conversionStarter（候选名字段全部失败），"
                            + "zombie_villager_cured 降级为「转换完成时记给 16 格内最近的玩家」");
        }
        Player nearest = serverLevel.getNearestPlayer(zombieVillager, NEAREST_STARTER_RADIUS);
        if (nearest instanceof ServerPlayer serverPlayer) {
            XlAchievementHandler.onZombieVillagerCured(serverPlayer);
        }
    }

    /**
     * 读 {@code ZombieVillager.conversionStarter}（施治者 UUID）；读不到返回 {@code null}。
     *
     * <p>字段名在两个环境里不同：dev（mojmap）{@code conversionStarter}、生产（SRG）
     * {@code f_34360_}。不做缓存——转换事件本身稀疏，每次两次 {@code getDeclaredField} 的开销可忽略，
     * 而一旦缓存了「拿不到」的结论，未来加上 AT 之后就得重启才恢复。</p>
     */
    @Nullable
    private static UUID conversionStarterOf(ZombieVillager zombieVillager) {
        for (String fieldName : CONVERSION_STARTER_FIELDS) {
            try {
                Field field = ZombieVillager.class.getDeclaredField(fieldName);
                field.setAccessible(true);
                if (field.get(zombieVillager) instanceof UUID uuid) {
                    return uuid;
                }
                return null;
            } catch (NoSuchFieldException ignored) {
                // 换下一个候选名；全部失败由调用方降级
            } catch (IllegalAccessException | RuntimeException exception) {
                Xlvergilbaubles.LOGGER.warn("读取 conversionStarter 字段 {} 失败：{}",
                        fieldName, exception.toString());
                return null;
            }
        }
        return null;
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
