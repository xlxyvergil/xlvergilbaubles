package com.xlxyvergil.xlvergilbaubles.event;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.util.HurtCooldownTracker;
import com.xlxyvergil.tcclib.util.LibEffectGuard;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.capability.XlAdaptationCapability;
import com.xlxyvergil.xlvergilbaubles.capability.XlPlayerDataCapability;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.items.EdenStar;
import com.xlxyvergil.xlvergilbaubles.items.Kalpas;
import com.xlxyvergil.xlvergilbaubles.items.Mebius;
import com.xlxyvergil.xlvergilbaubles.items.PadoPhilipis;
import com.xlxyvergil.xlvergilbaubles.items.Xiora;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import com.xlxyvergil.xlvergilbaubles.registry.XlSounds;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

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
        // 苦痛适应：死亡即清空（照旧版 AdaptationEventHandler 的 LivingDeathEvent → Handler::clear）。
        // 注意旧版清的是「适应状态」，物品 NBT 里的 Progress_/CapCounter_ 一个字都不动 —— 那是
        // 进化系统的事，只有进化时才重置目标档。守卫之前的早退分支（非生物击杀）也要清，所以放这里。
        if (killed instanceof Player player) {
            XlAdaptationCapability.clear(player);
        }
        if (killed instanceof ServerPlayer serverPlayer) {
            // 事件饰品：survival_time 的计时清零重来（死亡即中断连续存活）。
            XlvbEventCurioEvents.onPlayerDeath(serverPlayer);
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
     * {@code invalidateCaps()}（旧实体随即丢弃，不 invalidate 会留下悬挂的能力槽）。</p>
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
            XlPlayerDataCapability.Handler fromData = XlPlayerDataCapability.get(original);
            XlPlayerDataCapability.Handler toData = XlPlayerDataCapability.get(replacement);
            if (fromData != null && toData != null) {
                toData.copyFrom(fromData);
            }
            if (event.isWasDeath()) {
                XlAdaptationCapability.clear(replacement);
            } else {
                XlAdaptationCapability.Handler fromAdapt = XlAdaptationCapability.get(original);
                XlAdaptationCapability.Handler toAdapt = XlAdaptationCapability.get(replacement);
                if (fromAdapt != null && toAdapt != null) {
                    toAdapt.copyFrom(fromAdapt);
                }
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
        if (event.getResult() == MobEffectEvent.Applicable.Result.DO_NOT_APPLY) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        // 旧版是「佩戴即免疫负面」（玩家或女仆都算），不要求结界处于激活状态；
        // 结界激活只是额外保护。这里用 isEquipped 判定，与旧 ZhenWo.onEffectApplicable 对齐。
        if (!MaidCompat.isPlayerOrMaid(entity) || !ZhenWo.isEquipped(entity)) {
            return;
        }
        MobEffectInstance instance = event.getEffectInstance();
        if (instance == null) {
            return;
        }
        if (instance.getEffect().value().isBeneficial()) {
            return;
        }
        event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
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
        MobEffect effect = event.getEffect().value();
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
        // 事件饰品：钓上任何东西都算一次 fishing（含宝藏/垃圾，与帕多菲利斯的概率过滤无关）。
        XlvbEventCurioEvents.onItemFished(player);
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

    // ------------------------------------------------------------------ 佩戴类被动（旧 4 个处理器）
    //
    // 本段对应旧工程的四个独立处理器，全部按「变体 id」判佩戴（见 XlvbWornVariants），
    // 不按物品 id、不自行遍历背包：
    //   OLD/event/CookedDropsHandler.java       → onLivingDropsCooked
    //   OLD/event/SilentMovementHandler.java    → onVanillaGameEvent
    //   OLD/event/FallDamageProtectionHandler.java → onLivingFall
    //   OLD/event/FishingSpeedHandler.java      → onPlayerTickFishing

    /**
     * 烤熟掉落：击杀者佩戴千劫系任意一档时，把掉落物里<b>可食用</b>的东西按熔炉配方烤一遍。
     *
     * <p>映射表不硬编码：对每个可食用掉落物查一次 {@code RecipeType.SMELTING}，命中就把整堆替换成
     * {@code result.copyWithCount(原数量)}。生牛肉→牛排、生猪排→熟猪排以及其它模组的熔炉配方，
     * 全由数据包决定，一条也不写进代码。</p>
     *
     * <p><b>配置开关</b>：没有开关 —— 只要击杀者佩戴千劫系，烤熟行为恒开。</p>
     *
     * <p><b>与 {@link #onLivingDrops}（帕多掉落翻倍）的关系</b>：两者都挂 NORMAL，互不读写对方的状态；
     * 翻倍走 {@code stack.grow(count)}、烤熟走 {@code setItem(…, 原 count)}，无论谁先跑，
     * 结果都是「翻倍后的熟肉」或「熟肉翻倍」，数量都对得上。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingDropsCooked(LivingDropsEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof LivingEntity killer) || killer.level().isClientSide) {
            return;
        }
        if (!XlvbWornVariants.wears(killer, Kalpas.class, XlvbWornVariants.KALPAS_SERIES)) {
            return;
        }
        Level level = killer.level();
        for (ItemEntity drop : event.getDrops()) {
            if (drop == null || drop.isRemoved()) {
                continue;
            }
            ItemStack stack = drop.getItem();
            if (stack.isEmpty() || !stack.has(DataComponents.FOOD)) {
                continue;
            }
            Optional<RecipeHolder<SmeltingRecipe>> recipe = level.getRecipeManager()
                    .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(stack.copyWithCount(1)), level);
            if (recipe.isEmpty()) {
                continue;
            }
            ItemStack result = recipe.get().value().getResultItem(level.registryAccess());
            if (result.isEmpty()) {
                continue;
            }
            drop.setItem(result.copyWithCount(stack.getCount()));
        }
    }

    /**
     * 振动静默：佩戴羽系任意一档时，该生物产生的移动类 {@code GameEvent} 不再广播给侦测器。
     *
     * <p><b>旧实现 → 本处</b>：{@code OLD/event/SilentMovementHandler.java:28-44}。旧版监听
     * {@code net.neoforged.neoforge.event.VanillaGameEvent}，只拦 {@code STEP} / {@code HIT_GROUND} /
     * {@code SWIM} / {@code SPLASH} 四种（{@code :31-36}），来源实体是佩戴者时取消事件。取消后
     * Forge 不会把该 {@code GameEvent} 投递给附近的 {@code GameEventListener}（幽匿传感器、
     * 监守者、幽匿尖啸体），这正是「移动不产生振动」的原版通路。</p>
     *
     * <p><b>不需要 mixin</b>：这条通路在 1.20.1 Forge 上是纯事件（{@code VanillaGameEvent} 标了
     * {@code @Cancelable}，Forge 在 {@code Level#gameEvent} 里先发事件、被取消就 return），
     * 因此本项完全没有触碰 {@code mixin/}。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onVanillaGameEvent(VanillaGameEvent event) {
        // 帕朵门形彩蛋：门/活板门/栅栏门开关时先处理，处理过就不再走静默移动。
        if (handlePadoDoorEasterEgg(event)) {
            return;
        }
        Holder<GameEvent> gameEvent = event.getVanillaEvent();
        if (gameEvent.value() != GameEvent.STEP.value()
                && gameEvent.value() != GameEvent.HIT_GROUND.value()
                && gameEvent.value() != GameEvent.SWIM.value()
                && gameEvent.value() != GameEvent.SPLASH.value()) {
            return;
        }
        if (!(event.getCause() instanceof LivingEntity living)) {
            return;
        }
        if (XlvbWornVariants.wears(living, Xiora.class, XlvbWornVariants.RAVEN_SERIES)) {
            event.setCanceled(true);
        }
    }

    /**
     * 帕朵系列门形彩蛋：门 / 活板门 / 栅栏门开关时，附近佩戴帕朵系的玩家有概率直接死亡并喊台词。
     *
     * <p>旧实现 {@code tcc/event/PadoDoorDeathHandler}：入口是 {@code VanillaGameEvent}
     * （{@code BLOCK_OPEN}/{@code BLOCK_CLOSE}），红石与玩家操作都会触发；活塞推门、/setblock 不走这里。
     * 音效从 TCC 1.5.7 迁入（{@link XlSounds#PADO_DOOR_EASTER_EGG_CRY}）。</p>
     *
     * @return 是否属于门类事件（是则后续静默移动分支不再处理）
     */
    private static boolean handlePadoDoorEasterEgg(VanillaGameEvent event) {
        Holder<GameEvent> gameEvent = event.getVanillaEvent();
        if (gameEvent.value() != GameEvent.BLOCK_OPEN.value()
                && gameEvent.value() != GameEvent.BLOCK_CLOSE.value()) {
            return false;
        }
        if (!XlvbConfig.PADO_DOOR_EASTER_EGG_ENABLED.get()) {
            return true;
        }
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return true;
        }
        BlockState affected = event.getContext().affectedState();
        if (affected == null) {
            affected = serverLevel.getBlockState(BlockPos.containing(event.getEventPosition()));
        }
        if (!(affected.is(BlockTags.DOORS)
                || affected.is(BlockTags.TRAPDOORS)
                || affected.is(BlockTags.FENCE_GATES))) {
            return true;
        }
        double radius = XlvbConfig.PADO_DOOR_EASTER_EGG_RADIUS.get();
        double chance = XlvbConfig.PADO_DOOR_EASTER_EGG_CHANCE.get();
        AABB area = new AABB(event.getEventPosition(), event.getEventPosition()).inflate(radius);
        for (ServerPlayer player : serverLevel.getEntitiesOfClass(ServerPlayer.class, area,
                candidate -> XlvbWornVariants.wears(candidate, PadoPhilipis.class, XlvbWornVariants.PADO_SERIES))) {
            if (player.isSpectator() || player.getRandom().nextDouble() >= chance) {
                continue;
            }
            if (player.isDeadOrDying()) {
                continue;
            }
            player.playNotifySound(XlSounds.PADO_DOOR_EASTER_EGG_CRY.get(), SoundSource.VOICE, 1.0F, 1.0F);
            player.server.getPlayerList().broadcastSystemMessage(
                    Component.translatable("message.xlvergilbaubles.pado_door_easter_egg.cry", player.getName()), false);
            player.die(player.damageSources().genericKill());
        }
        return true;
    }

    /**
     * 摔落免疫：佩戴帕多系任意一档时，落地伤害整体免掉。
     *
     * <p><b>旧实现 → 本处</b>：{@code OLD/event/FallDamageProtectionHandler.java:19-28}
     * （服务端 + 三档任一佩戴 → {@code event.setCanceled(true)}）。</p>
     *
     * <p><b>与旧版的唯一有意偏差</b>：额外 {@code event.setDistance(0.0F)}。取消事件只挡住
     * {@code causeFallDamage} 里的伤害，落地距离仍会被读走（着地的粒子/音效音量、以及读
     * {@code LivingFallEvent#getDistance()} 的其它模组都会看到完整高度）。用户要求把距离也归零，
     * 语义上前者已免疫、后者只是把「没摔」这件事说完整，不算行为改变。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (!XlvbWornVariants.wears(entity, PadoPhilipis.class, XlvbWornVariants.PADO_SERIES)) {
            return;
        }
        event.setCanceled(true);
        event.setDistance(0.0F);
    }

    /**
     * 钓鱼加速：主手或副手持有安装帕多系任意一档改装件的武器时，
     * 浮标的等待咬钩时间每 tick 多扣 1 tick（等效减半）。
     *
     * <p><b>旧实现 → 本处</b>：{@code OLD/event/FishingSpeedHandler.java:22-41}
     * （{@code PlayerTickEvent.Post} 仅 END 相位、只认服务端；{@code player.fishing} 为空或
     * {@code timeUntilLured <= 1} 时不动；否则 {@code hook.timeUntilLured = max(1, timeUntilLured - 1)}）。
     * 旧版注释（{@code :16-17}）明说只碰 {@code timeUntilLured}、不碰 {@code lureSpeed}，
     * 因此能与 Aquaculture 之类各改各的、可叠加。</p>
     *
     * <p><b>为什么用反射</b>：1.20.1 的 {@code FishingHook.timeUntilLured} 是 {@code private}
     * （旧工程靠 {@code accesstransformer.cfg:19-20} 把它 public 化）。新工程没有 AT 文件，
     * 且 AT/mixin 资源由另一个改动占用，不能去抢 —— 于是照本类 {@link #conversionStarterOf} 的既有做法，
     * 用反射写同一个字段：dev 环境字段名 {@code timeUntilLured}、生产（SRG）{@code f_37090_}，
     * 两个名字都试，只解析一次并缓存。写失败时打一次 WARN 并放弃（不影响其它逻辑）。</p>
     *
     * <p><b>为什么仍然用事件而不是别的手段</b>：{@code PlayerTickEvent} 是 Forge 原生事件，
     * 不需要 mixin、不需要 hook 原版 tick 逻辑，和旧实现完全同一条通路。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onPlayerTickFishing(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        FishingHook hook = player.fishing;
        // 至少保留 1 tick，避免 0/负数让原版下一 tick 立刻咬钩或越界
        if (hook == null) {
            return;
        }
        Field field = timeUntilLuredField();
        if (field == null) {
            return;
        }
        try {
            int timeUntilLured = field.getInt(hook);
            if (timeUntilLured <= 1) {
                return;
            }
            // 主副手均生效：任一手持有安装帕多系改装件的武器即可，两手都有也只扣一次
            if (!XlvbWornVariants.wearsInEitherHand(player, PadoPhilipis.class, XlvbWornVariants.PADO_SERIES)) {
                return;
            }
            // 每 tick 额外扣减 1 tick，相当于等待时间减半（旧 FishingSpeedHandler.java:39-40）
            field.setInt(hook, Math.max(1, timeUntilLured - 1));
        } catch (IllegalAccessException exception) {
            Xlvergilbaubles.LOGGER.warn("写入 FishingHook.timeUntilLured 失败：{}", exception.toString());
        }
    }

    /**
     * {@code FishingHook.timeUntilLured} 的候选字段名：dev（mojmap）与生产（SRG）不同。
     *
     * <p>与 {@link #CONVERSION_STARTER_FIELDS} 同一套降级策略：先按 mojmap 名找，再按 SRG 名找；
     * 两个都失败就缓存「没有」并只 WARN 一次，避免每玩家每 tick 反射失败刷屏。</p>
     */
    private static final String[] TIME_UNTIL_LURED_FIELDS = { "timeUntilLured", "f_37090_" };

    /** 已解析的 {@code timeUntilLured} 字段；{@code null} = 尚未解析或解析失败。 */
    @Nullable
    private static Field timeUntilLuredField;

    /** 解析失败标记：避免每 tick 重试 {@code getDeclaredField}。 */
    private static boolean timeUntilLuredUnavailable;

    @Nullable
    private static Field timeUntilLuredField() {
        if (timeUntilLuredField != null) {
            return timeUntilLuredField;
        }
        if (timeUntilLuredUnavailable) {
            return null;
        }
        for (String fieldName : TIME_UNTIL_LURED_FIELDS) {
            try {
                Field field = FishingHook.class.getDeclaredField(fieldName);
                field.setAccessible(true);
                timeUntilLuredField = field;
                return field;
            } catch (NoSuchFieldException ignored) {
                // 换下一个候选名；全部失败走下面的降级
            } catch (RuntimeException exception) {
                Xlvergilbaubles.LOGGER.warn("解析 FishingHook.{} 失败：{}", fieldName, exception.toString());
                break;
            }
        }
        timeUntilLuredUnavailable = true;
        Xlvergilbaubles.LOGGER.warn(
                "读不到 FishingHook 的 timeUntilLured（候选名全部失败），钓鱼加速（帕多系三档）本局不生效");
        return null;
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
    /**
     * 服务器停止时清空受击冷却表：冷却按世界 gameTime 记录，换存档后 tick 原点不同，
     * 不清空会把旧时间戳误判成「仍在冷却中」（旧 {@code DamageResistanceHandler.onServerStopped} 的等价实现）。
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onServerStopped(ServerStoppedEvent event) {
        HurtCooldownTracker.clearAll();
    }

    private static void blockTeleport(EntityTeleportEvent event, @Nullable Entity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        if (EdenStar.blocksTeleport(entity)) {
            event.setCanceled(true);
        }
    }
}
