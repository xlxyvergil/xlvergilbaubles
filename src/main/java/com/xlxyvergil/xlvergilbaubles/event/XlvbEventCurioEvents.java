package com.xlxyvergil.xlvergilbaubles.event;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.event.CurioChangeEvent;

/**
 * 事件饰品的「事件源」接线（S3）。
 *
 * <p>本类只做两件事：把游戏事件翻译成 {@code eventType} + 目标玩家，转交
 * {@link XlvbEventCounter} 累加；以及维护 {@code survival_time} 的佩戴时间戳。</p>
 *
 * <h2>去重铁律：一个 eventType 只由一个事件源写</h2>
 * <table>
 *   <tr><td>{@code gunkill} / {@code headshot}</td><td>只由 TACZ 的 {@code EntityKillByGunEvent}
 *       写（经 {@code XlvbGunEvents} 转调 {@link #onGunKill}）</td></tr>
 *   <tr><td>{@code kill} / {@code kill_undead} / {@code kill_arthropod} / {@code kill_illager}</td>
 *       <td>只由 {@link LivingDeathEvent} 写（经 {@code XlvbMiscEvents#onLivingDeath} 转调
 *       {@link #onLivingDeath}）</td></tr>
 *   <tr><td>{@code raid}</td><td>只由 {@code RaidMixin} 写（{@link #onRaidVictory}）</td></tr>
 *   <tr><td>{@code fishing}</td><td>只由 {@code ItemFishedEvent} 写（{@link #onItemFished}）</td></tr>
 *   <tr><td>{@code survival_time}</td><td>不用事件，走佩戴/取下时间戳结算</td></tr>
 * </table>
 *
 * <p><b>本类刻意不监听 {@code LivingDeathEvent}</b>：{@code XlvbMiscEvents} 已经挂了一个
 * {@code LivingDeathEvent} 监听器，再挂一个会让同一次死亡被处理两遍（NeoForge 的注释也一样要求
 * 复用现有分派点）。同理，一次枪杀会同时触发 {@code LivingDeathEvent} 与
 * {@code EntityKillByGunEvent}：前者加 {@code kill}、后者加 {@code gunkill}，这是两条独立记录，
 * 各加一次是正确的 —— 但同一条事件被二次投递时必须挡掉，{@link #isDuplicateDeath} 负责这一点。</p>
 */
public final class XlvbEventCurioEvents {

    /** TACZ 枪杀。 */
    public static final String EVENT_GUNKILL = "gunkill";
    /** TACZ 爆头击杀。 */
    public static final String EVENT_HEADSHOT = "headshot";
    /** 任意生物击杀（PvP 也算一次 kill；类别型 kill_* 按 victim 的 MobType / Raider 追加）。 */
    public static final String EVENT_KILL = "kill";
    public static final String EVENT_KILL_UNDEAD = "kill_undead";
    public static final String EVENT_KILL_ARTHROPOD = "kill_arthropod";
    public static final String EVENT_KILL_ILLAGER = "kill_illager";
    /** 成功完成一次袭击。 */
    public static final String EVENT_RAID = "raid";
    /** 钓上一条鱼（含宝藏/垃圾）。 */
    public static final String EVENT_FISHING = "fishing";
    /** 吃掉一条鱼（`ItemTags.FISHES` 判定，不硬编码物品）。 */
    public static final String EVENT_FISH_EATEN = "fisheaten";
    /** 破坏方块。 */
    public static final String EVENT_MINE = "mine";
    /** 合成物品。 */
    public static final String EVENT_CRAFT = "craft";
    /** 与村民完成一次交易。 */
    public static final String EVENT_TRADE = "trade";
    /** 繁殖出幼崽。 */
    public static final String EVENT_BREED = "breed";
    /** 高度比较容差：浮点尺寸差 1e-3 以内算同高，避免 1.8 vs 1.8 被判成「更高」。 */
    private static final double HEIGHT_EPSILON = 1.0E-3;
    public static final String EVENT_KILL_TALLER = "kill_taller";
    public static final String EVENT_KILL_SHORTER = "kill_shorter";
    /** 佩戴时长（1 秒 = 1 点）。 */
    public static final String EVENT_SURVIVAL_TIME = "survival_time";

    /** 佩戴起始时刻（毫秒时间戳）；取下时删除。 */
    public static final String TAG_EQUIP_AT = "equip_at";
    /** 已累计但还没折算成点数的毫秒数（余数，0..999）。 */
    public static final String TAG_SURVIVAL_MS = "survival_ms";

    /** 离线时间容差：没有可信断点（崩溃/重启）时，超过它的陈旧时间戳整体作废。 */
    private static final long OFFLINE_GRACE_MS = 5L * 60L * 1000L;

    /** eventTarget 前缀：按原版 MobType 分类。 */
    private static final String MOB_TYPE_PREFIX = "mob_type:";
    /** eventTarget 前缀：按精确实体类型。 */
    private static final String ENTITY_PREFIX = "entity:";
    /** eventTarget 前缀：按精确方块。 */
    private static final String BLOCK_PREFIX = "block:";
    /** eventTarget 前缀：按方块标签。 */
    private static final String BLOCK_TAG_PREFIX = "block_tag:";
    /** eventTarget 前缀：按精确物品。 */
    private static final String ITEM_PREFIX = "item:";
    /** eventTarget 前缀：按物品标签。 */
    private static final String ITEM_TAG_PREFIX = "item_tag:";

    /**
     * {@code mob_type:} 的取值表。
     *
     * <p>{@code MobType} 只有 UNDEAD / ARTHROPOD / WATER / UNDEFINED / DEFAULT 五个常量，
     * 灾厄系没有对应项，所以这里额外放一个伪类型 {@code illager} 走 {@code instanceof Raider}。</p>
     */
    private static final Map<String, Predicate<LivingEntity>> MOB_TYPES = Map.of(
            "undead", victim -> victim.getMobType() == MobType.UNDEAD,
            "arthropod", victim -> victim.getMobType() == MobType.ARTHROPOD,
            "water", victim -> victim.getMobType() == MobType.WATER,
            "illager", victim -> victim instanceof Raider);

    /** survival_time 折算比例：1000 ms = 1 点（1 秒 = 1 点，与 JSON 的 eventGoal 无关）。 */
    private static final long MS_PER_POINT = 1000L;

    /** 同一死亡事件的幂等窗口（tick）。 */
    private static final long DEATH_DEDUP_WINDOW_TICKS = 40L;
    /** 每处理多少次死亡清理一次幂等表。 */
    private static final int DEATH_DEDUP_SWEEP_EVERY = 256;

    /** 玩家下线时刻，用于登录时扣除离线时长。服务器重启后为空，靠 {@link #OFFLINE_GRACE_MS} 兜底。 */
    private static final Map<UUID, Long> LAST_LOGOUT = new ConcurrentHashMap<>();
    /** victim UUID → 首次处理该死亡时的 gameTime。 */
    private static final Map<UUID, Long> RECENT_DEATHS = new ConcurrentHashMap<>();

    private static int deathSweepCounter;

    private XlvbEventCurioEvents() {
    }

    // ------------------------------------------------------------------
    // 击杀类：LivingDeathEvent（由 XlvbMiscEvents 转调，本类不注册该事件）
    // ------------------------------------------------------------------

    /**
     * 处理一次死亡：给击杀者身上匹配的事件饰品加 {@code kill*} 计数。
     *
     * <p>只由 {@code XlvbMiscEvents#onLivingDeath} 在 LOWEST 阶段转调，不再单独注册监听器。</p>
     */
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer)) {
            return;
        }
        if (killer == victim) {
            return;
        }
        if (isDuplicateDeath(victim)) {
            return;
        }
        // 通用击杀：由每个变体自己的 eventTarget 决定收不收这一记。
        // eventTarget 为空的变体（"任意击杀"）在这里恒为 true。
        XlvbEventCounter.addFiltered(killer, EVENT_KILL, 1, target -> matchesTarget(target, victim));

        // 旧类型保留为兼容别名：这些变体的 eventType 本身就带着筛选语义，不再看 eventTarget。
        MobType mobType = victim.getMobType();
        if (mobType == MobType.UNDEAD) {
            XlvbEventCounter.add(killer, EVENT_KILL_UNDEAD, 1);
        }
        if (mobType == MobType.ARTHROPOD) {
            XlvbEventCounter.add(killer, EVENT_KILL_ARTHROPOD, 1);
        }
        // 1.20.1 的 MobType 没有 ILLAGER 常量，用 Raider 基类判定（掠夺者/卫道士/唤魔者/幻术师/劫掠兽）。
        if (victim instanceof Raider) {
            XlvbEventCounter.add(killer, EVENT_KILL_ILLAGER, 1);
        }

        // 体型差：拿碰撞箱高度比。玩家的 1.8 格是所有生物尺寸表里的基准线，
        // 用 getBbHeight() 而不是模型 JSON，才能把蜘蛛（0.9）、末影人（2.9）这类
        // 碰撞箱与外观一致的实体和坐着/游泳等姿态变化一起算对。
        if (victim.getBbHeight() > killer.getBbHeight() + HEIGHT_EPSILON) {
            XlvbEventCounter.add(killer, EVENT_KILL_TALLER, 1);
        } else if (victim.getBbHeight() < killer.getBbHeight() - HEIGHT_EPSILON) {
            XlvbEventCounter.add(killer, EVENT_KILL_SHORTER, 1);
        }
    }

    /**
     * 判断一只被击杀的生物是否命中变体的 {@code eventTarget}。
     *
     * <p>三种写法：</p>
     * <ul>
     *   <li>{@code null} / 空串 —— 任意击杀；</li>
     *   <li>{@code mob_type:<名字>} —— 原版 {@code MobType}，另加伪类型 {@code illager}
     *       （{@code MobType} 没有这个常量，只能走 {@code instanceof Raider}）；</li>
     *   <li>{@code entity:<命名空间:id>} —— 精确 {@code EntityType}，僵尸村民不算僵尸。</li>
     * </ul>
     */
    private static boolean matchesTarget(@Nullable String target, LivingEntity victim) {
        if (target == null || target.isEmpty()) {
            return true;
        }
        if (target.startsWith(MOB_TYPE_PREFIX)) {
            Predicate<LivingEntity> test = MOB_TYPES.get(target.substring(MOB_TYPE_PREFIX.length()));
            return test != null && test.test(victim);
        }
        if (target.startsWith(ENTITY_PREFIX)) {
            ResourceLocation id = ResourceLocation.tryParse(target.substring(ENTITY_PREFIX.length()));
            return id != null && id.equals(ForgeRegistries.ENTITY_TYPES.getKey(victim.getType()));
        }
        return false;
    }

    /**
     * 玩家本人死亡：把身上所有 {@code survival_time} 饰品的计时清零重来。
     *
     * <p>生存时长记的是「连续存活」，死一次就归零才符合直觉。三个键一起处理：
     * {@code event_count → 0}、{@code equip_at → 当前 gameTime}、{@code survival_ms} 删除。</p>
     *
     * <p>改完必须广播一次容器变更 —— Curios 槽里的 stack 是服务端副本，
     * 不同步的话客户端 tooltip 还停在死亡前的读数。</p>
     */
    public static void onPlayerDeath(ServerPlayer player) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        boolean changed = false;
        long now = player.level().getGameTime();
        for (ItemStack stack : CurioSearchHelper.equippedStacks(player)) {
            if (!isSurvivalCharm(stack)) {
                continue;
            }
            ItemNbtHelper.updateTag(stack, mutable -> {
                mutable.putInt(EventCharm.TAG_EVENT_COUNT, 0);
                mutable.putLong(TAG_EQUIP_AT, now);
                mutable.remove(TAG_SURVIVAL_MS);
            });
            changed = true;
        }
        if (changed) {
            CurioSearchHelper.invalidate(player);
            player.inventoryMenu.broadcastChanges();
        }
    }

    /**
     * 同一条 {@code LivingDeathEvent} 被二次投递时的幂等判断。
     *
     * <p>正常情况 {@code LivingDeathEvent} 只投递一次；但 TACZ / 第三方模组可能重复触发，
     * 而「同一 victim 在同一个 gameTime 内再次死亡」物理上不可能，故以 (uuid, gameTime) 去重。
     * 记录会按窗口懒惰清理，不会无限增长。</p>
     */
    private static boolean isDuplicateDeath(LivingEntity victim) {
        long gameTime = victim.level().getGameTime();
        UUID id = victim.getUUID();
        Long previous = RECENT_DEATHS.put(id, gameTime);
        if (previous != null && gameTime - previous <= DEATH_DEDUP_WINDOW_TICKS) {
            return true;
        }
        if (++deathSweepCounter % DEATH_DEDUP_SWEEP_EVERY == 0) {
            RECENT_DEATHS.entrySet().removeIf(entry -> gameTime - entry.getValue() > DEATH_DEDUP_WINDOW_TICKS);
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 枪杀类：TACZ EntityKillByGunEvent（由 XlvbGunEvents 转调）
    // ------------------------------------------------------------------

    /**
     * TACZ 枪杀结算。调用点是 {@code XlvbGunEvents} 已有的「同一 killed + 同一 gameTime 只处理一次」
     * 守卫之后，所以这里只认结果、不重复判重。
     *
     * @param attacker 开枪者（已由调用方确认非 null 且为服务端玩家）
     * @param headshot 是否爆头
     */
    public static void onGunKill(ServerPlayer attacker, boolean headshot) {
        XlvbEventCounter.add(attacker, EVENT_GUNKILL, 1);
        if (headshot) {
            XlvbEventCounter.add(attacker, EVENT_HEADSHOT, 1);
        }
    }

    // ------------------------------------------------------------------
    // 钓鱼 / 袭击
    // ------------------------------------------------------------------

    /** 钓上东西（{@code XlvbMiscEvents#onItemFished} 转调）。 */
    public static void onItemFished(ServerPlayer player) {
        XlvbEventCounter.add(player, EVENT_FISHING, 1);
    }

    /** 袭击胜利（{@code RaidMixin} 对每位英雄转调一次）。 */
    public static void onRaidVictory(ServerPlayer player) {
        XlvbEventCounter.add(player, EVENT_RAID, 1);
    }

    /**
     * 吃下一条鱼。
     *
     * <p>用 {@code ItemTags.FISHES} 标签判定，不硬编码物品 —— 数据包加的自定义鱼、以及别的模组
     * 往这个标签里塞的东西都会自动算进去。`isEdible` 用来排除同标签下不可食用的物品。</p>
     */
    @SubscribeEvent
    public static void onItemUseFinish(net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        net.minecraft.world.item.ItemStack used = event.getItem();
        if (used.isEmpty() || !used.is(net.minecraft.tags.ItemTags.FISHES) || !used.getItem().isEdible()) {
            return;
        }
        XlvbEventCounter.add(player, EVENT_FISH_EATEN, 1);
    }

    // ------------------------------------------------------------------
    // survival_time：佩戴 / 取下 / 登录对账
    // ------------------------------------------------------------------

    /**
     * 每 20 tick 检查「当前维度还是不是这块表的目标维度」。
     *
     * <p>支持维度过滤后 {@code equip_at} 的语义变成「在目标维度里的进入时刻」：离开目标维度就结算
     * 并清掉起表点，重新进入再起一次表 —— 一次进出就是一组时间戳对，多次叠加即总时长。
     * 目标维度为空时退化成「任意维度」，行为与以前完全一致。</p>
     */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (player.tickCount % 20 != 0) {
            return;
        }
        ResourceLocation dimension = player.level().dimension().location();
        for (ItemStack stack : CurioSearchHelper.equippedStacks(player)) {
            if (!isSurvivalCharm(stack)) {
                continue;
            }
            boolean inTarget = isInTargetDimension(stack, dimension);
            boolean timing = ItemNbtHelper.getTag(stack).contains(TAG_EQUIP_AT);
            if (inTarget && !timing) {
                startSurvival(stack);
            } else if (!inTarget && timing) {
                settleSurvival(stack);
            }
        }
    }

    /** 目标维度为空 → 任意维度；只写路径（`the_nether`）也认。 */
    private static boolean isInTargetDimension(ItemStack stack, ResourceLocation dimension) {
        ResourceLocation variantId = XlvbEventCounter.variantIdOf(stack);
        String target = variantId == null ? null : XlEventVariantDefinition.eventTargetOf(variantId);
        if (target == null || target.isBlank()) {
            return true;
        }
        return target.equals(dimension.toString()) || target.equals(dimension.getPath());
    }

    /**
     * Curios 槽变更：离槽的 survival 饰品结算，进槽的 survival 饰品重新起表。
     *
     * <p>只处理 {@link ServerPlayer}；客户端没有权威 NBT，直接忽略。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onCurioChange(CurioChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer)) {
            return;
        }
        ItemStack from = event.getFrom();
        ItemStack to = event.getTo();
        if (from == to) {
            return;
        }
        if (isSurvivalCharm(from)) {
            settleSurvival(from);
        }
        if (isSurvivalCharm(to)) {
            startSurvival(to);
        }
    }

    /**
     * 登录对账：把上一次会话的在线时长补记进 {@code survival_ms}，并把 {@code equip_at} 重置到当前时刻，
     * 从而保证离线时间不计入。
     *
     * <p>三种情况：</p>
     * <ol>
     *   <li>没有 {@code equip_at}（上次下线已结算）：直接起表；</li>
     *   <li>有上次下线时刻且晚于起表时刻：先补记 {@code lastLogout - equip_at}，再起表；</li>
     *   <li>没有可信断点（崩溃/服务器重启）且时间戳已超过 {@link #OFFLINE_GRACE_MS}：整段作废，重新起表。</li>
     * </ol>
     */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long lastLogout = LAST_LOGOUT.remove(player.getUUID());
        for (ItemStack stack : CurioSearchHelper.equippedStacks(player)) {
            if (!isSurvivalCharm(stack)) {
                continue;
            }
            CompoundTag tag = ItemNbtHelper.getTag(stack);
            long equipAt = tag.getLong(TAG_EQUIP_AT);
            if (!tag.contains(TAG_EQUIP_AT) || equipAt <= 0L) {
                startSurvival(stack);
                continue;
            }
            if (lastLogout != null && lastLogout > equipAt) {
                creditSurvivalMs(stack, lastLogout - equipAt);
                startSurvival(stack);
            } else if (now - equipAt > OFFLINE_GRACE_MS) {
                // 无法区分「在线时长」与「离线时长」的陈旧起表点：丢弃，离线不计时。
                startSurvival(stack);
            }
        }
    }

    /** 记录下线时刻，供下次登录扣除离线时间。 */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_LOGOUT.put(player.getUUID(), System.currentTimeMillis());
        }
    }

    // ------------------------------------------------------------------
    // mine / craft / breed：原版有干净事件，直接挂
    // ------------------------------------------------------------------

    /** 破坏方块。{@code eventTarget} 支持 {@code block:} 与 {@code block_tag:}。 */
    @SubscribeEvent
    public static void onBlockBreak(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        net.minecraft.world.level.block.state.BlockState state = event.getState();
        XlvbEventCounter.addFiltered(player, EVENT_MINE, 1, target -> matchesBlockTarget(target, state));
    }

    /** 合成产物。{@code eventTarget} 支持 {@code item:} 与 {@code item_tag:}。 */
    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack crafted = event.getCrafting();
        XlvbEventCounter.addFiltered(player, EVENT_CRAFT, 1, target -> matchesItemTarget(target, crafted));
    }

    /**
     * 繁殖出幼崽（Forge 的 {@code BabyEntitySpawnEvent}）。
     *
     * <p>用 {@code getCausedByPlayer()} 而不是 {@code getChild().getLoveCause()}：后者在幼崽
     * 生成瞬间还没写好，拿到的是 null。玩家不在线（自动化繁殖）时不计。</p>
     */
    @SubscribeEvent
    public static void onBabySpawn(net.minecraftforge.event.entity.living.BabyEntitySpawnEvent event) {
        if (event.getCausedByPlayer() instanceof ServerPlayer player) {
            XlvbEventCounter.add(player, EVENT_BREED, 1);
        }
    }

    /** 与村民完成一次交易（{@code MerchantResultSlotMixin} 转调）。 */
    public static void onTrade(ServerPlayer player) {
        XlvbEventCounter.add(player, EVENT_TRADE, 1);
    }

    /** 方块目标匹配：空 → 任意；{@code block:} 精确；{@code block_tag:} 按标签。 */
    private static boolean matchesBlockTarget(@Nullable String target, net.minecraft.world.level.block.state.BlockState state) {
        if (target == null || target.isBlank()) {
            return true;
        }
        ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (target.startsWith(BLOCK_PREFIX)) {
            return id != null && target.substring(BLOCK_PREFIX.length()).equals(id.toString());
        }
        if (target.startsWith(BLOCK_TAG_PREFIX)) {
            var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                    new ResourceLocation(target.substring(BLOCK_TAG_PREFIX.length())));
            return state.is(tag);
        }
        return false;
    }

    /** 物品目标匹配：空 → 任意；{@code item:} 精确；{@code item_tag:} 按标签。 */
    private static boolean matchesItemTarget(@Nullable String target, ItemStack stack) {
        if (target == null || target.isBlank()) {
            return true;
        }
        if (stack.isEmpty()) {
            return false;
        }
        if (target.startsWith(ITEM_PREFIX)) {
            ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
            return id != null && target.substring(ITEM_PREFIX.length()).equals(id.toString());
        }
        if (target.startsWith(ITEM_TAG_PREFIX)) {
            var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                    new ResourceLocation(target.substring(ITEM_TAG_PREFIX.length())));
            return stack.is(tag);
        }
        return false;
    }

    /** 佩戴瞬间起表（覆盖旧值）。 */
    private static void startSurvival(ItemStack stack) {
        long now = System.currentTimeMillis();
        ItemNbtHelper.updateTag(stack, tag -> tag.putLong(TAG_EQUIP_AT, now));
    }

    /**
     * 取下瞬间结算：{@code survival_ms += now - equip_at}，折算成 {@code event_count}，
     * 余数（&lt;1000 ms）留在 {@code survival_ms} 里跨多次佩戴累计。
     */
    private static void settleSurvival(ItemStack stack) {
        long now = System.currentTimeMillis();
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        long totalMs = Math.max(0L, tag.getLong(TAG_SURVIVAL_MS));
        if (tag.contains(TAG_EQUIP_AT)) {
            long equipAt = tag.getLong(TAG_EQUIP_AT);
            if (equipAt > 0L && now > equipAt) {
                totalMs += now - equipAt;
            }
        }
        long residualMs = totalMs % MS_PER_POINT;
        ItemNbtHelper.updateTag(stack, mutable -> {
            mutable.putLong(TAG_SURVIVAL_MS, residualMs);
            mutable.remove(TAG_EQUIP_AT);
        });
        creditPoints(stack, totalMs / MS_PER_POINT);
    }

    /** 把一段时长直接入账（不改变 equip_at），用于登录时补记上一段在线时长。 */
    private static void creditSurvivalMs(ItemStack stack, long deltaMs) {
        if (deltaMs <= 0L) {
            return;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        long totalMs = Math.max(0L, tag.getLong(TAG_SURVIVAL_MS)) + deltaMs;
        long residualMs = totalMs % MS_PER_POINT;
        ItemNbtHelper.updateTag(stack, mutable -> mutable.putLong(TAG_SURVIVAL_MS, residualMs));
        creditPoints(stack, totalMs / MS_PER_POINT);
    }

    private static void creditPoints(ItemStack stack, long seconds) {
        if (seconds <= 0L) {
            return;
        }
        XlvbEventCounter.addToStack(stack, (int) Math.min(Integer.MAX_VALUE, seconds));
    }

    /** 该 stack 是否是「survival_time」变体的事件饰品。 */
    private static boolean isSurvivalCharm(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof EventCharm)) {
            return false;
        }
        ResourceLocation variantId = XlvbEventCounter.variantIdOf(stack);
        return variantId != null && EVENT_SURVIVAL_TIME.equals(XlEventVariantDefinition.eventTypeOf(variantId));
    }
}
