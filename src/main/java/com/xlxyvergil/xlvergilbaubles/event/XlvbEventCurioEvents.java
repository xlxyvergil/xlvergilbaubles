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
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import top.theillusivec4.curios.api.event.CurioChangeEvent;

/**
 * 事件饰品的「事件源」接线（S3）。
 *
 * <p>本类只做三件事：把游戏事件翻译成 {@code eventType} + 目标玩家，转交
 * {@link XlvbEventCounter} 累加；维护 {@code survival_time} 的佩戴时间戳；
 * 对外提供 {@link #matchesTarget} 等共用判定。</p>
 *
 * <h2>去重铁律：一个 eventType 只由一个事件源写</h2>
 * <table>
 *   <tr><td>{@code kill} / {@code kill_undead} / {@code kill_arthropod} / {@code kill_illager}
 *       / {@code kill_taller} / {@code kill_shorter}</td>
 *       <td>只由 {@code XlvbLivingDeathHandler} 写（{@code LivingDeathEvent}）</td></tr>
 *   <tr><td>{@code gunkill}</td><td>只由 {@code XlvbGunKillHandler} 写（{@code LivingDeathEvent}
 *       + {@code source.getDirectEntity() instanceof EntityKineticBullet}）</td></tr>
 *   <tr><td>{@code headshot}</td><td>只由 {@code XlvbGunEvents#onGunKill} 写
 *       （{@code EntityKillByGunEvent}，唯一带 {@code isHeadShot()} 的地方）</td></tr>
 *   <tr><td>{@code raid}</td><td>只由 {@code RaidMixin} 写（{@link #onRaidVictory}）</td></tr>
 *   <tr><td>{@code fishing}</td><td>只由 {@code ItemFishedEvent} 写（{@link #onItemFished}）</td></tr>
 *   <tr><td>{@code mine} / {@code craft} / {@code trade} / {@code breed} / {@code fisheaten}</td>
 *       <td>各自单一入口（{@code BreakEvent} / {@code ItemCraftedEvent} / {@code MerchantResultSlotMixin}
 *       / {@code BabyEntitySpawnEvent} / {@code LivingEntityUseItemEvent.Finish}）</td></tr>
 *   <tr><td>{@code survival_time}</td><td>不用事件，走佩戴/取下时间戳结算</td></tr>
 *   <tr><td>{@code dimension_visit}</td><td>佩戴瞬间记录（{@code XlvbEventCounter#recordDimension}）</td></tr>
 * </table>
 *
 * <p><b>为什么不把击杀类全塞进一个监听器</b>：{@code gunkill} 要判定「致死源是不是子弹」，
 * 而末影龙飞行阶段被打到 0 血时 {@code EnderDragon#hurt(DragonPart, …)} 会 {@code setHealth(1.0F)}
 * 并切到 DYING，TACZ 结算完 {@code isDeadOrDying()} 得到 false、不会发 {@code EntityKillByGunEvent} ——
 * 所以枪杀类必须回到 {@code LivingDeathEvent} 用子弹实体反查。它和通用击杀是两个独立入口，
 * 各自持一张去重表：一次枪杀在两边各计一次是正确的（{@code kill} 与 {@code gunkill} 是两条记录）。</p>
 *
 * <p><b>1.21.1 迁移点</b>（逐条都在代码里对着写）：旧 Forge 的 {@code event.*} 全族 →
 * {@code net.neoforged.neoforge.event.*}；{@code TickEvent.PlayerTickEvent} 拆成独立的
 * {@link PlayerTickEvent.Post}（只有 END 相位，故不再判 {@code phase}）；
 * 实体类别枚举已在 1.20.5 删除 → {@code EntityTypeTags}（见 {@link #MOB_TYPES}）；
 * {@code ForgeRegistries.X.getKey} → {@code BuiltInRegistries.X.getKey}；
 * {@code new ResourceLocation(...)} → {@link ResourceLocation#tryParse} /
 * {@link ResourceLocation#fromNamespaceAndPath}。</p>
 */
public final class XlvbEventCurioEvents {

    /** TACZ 枪杀。 */
    public static final String EVENT_GUNKILL = "gunkill";
    /** TACZ 爆头击杀。 */
    public static final String EVENT_HEADSHOT = "headshot";
    /** 任意生物击杀（PvP 也算一次 kill；类别型 kill_* 按 victim 的实体类别追加）。 */
    public static final String EVENT_KILL = "kill";
    public static final String EVENT_KILL_UNDEAD = "kill_undead";
    public static final String EVENT_KILL_ARTHROPOD = "kill_arthropod";
    public static final String EVENT_KILL_ILLAGER = "kill_illager";
    /** 成功完成一次袭击。 */
    public static final String EVENT_RAID = "raid";
    /** 钓上一条鱼（含宝藏/垃圾）。 */
    public static final String EVENT_FISHING = "fishing";
    /** 吃掉一条鱼（{@code ItemTags.FISHES} 判定，不硬编码物品）。 */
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

    /** TACZ 的枪械原始类型 → 本模组统一类型；与 tcclib 的 {@code GunTypeChecker} 保持一致。 */
    static final Map<String, String> GUN_TYPE_ALIASES = Map.of("dmr", "rifle");
    public static final String EVENT_KILL_TALLER = "kill_taller";
    public static final String EVENT_KILL_SHORTER = "kill_shorter";
    /** 佩戴时长（1 秒 = 1 点）。 */
    public static final String EVENT_SURVIVAL_TIME = "survival_time";
    /** 在指定维度里戴上饰品（条件走 {@code eventCond.dimension}）。 */
    public static final String EVENT_DIMENSION_VISIT = "dimension_visit";

    /** 佩戴起始时刻（毫秒时间戳）；取下时删除。 */
    public static final String TAG_EQUIP_AT = "equip_at";
    /** 已累计但还没折算成点数的毫秒数（余数，0..999）。 */
    public static final String TAG_SURVIVAL_MS = "survival_ms";

    /** 离线时间容差：没有可信断点（崩溃/重启）时，超过它的陈旧时间戳整体作废。 */
    private static final long OFFLINE_GRACE_MS = 5L * 60L * 1000L;

    /** eventTarget 的通用标签前缀：写成 {@code #minecraft:undead} 即按原版 tag 判定。 */
    private static final String TAG_PREFIX = "#";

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
     * <p><b>1.21.1</b>：实体类别枚举与 {@code LivingEntity#getMobType()} 在 1.20.5 被删除，
     * 同一语义改由实体类型标签承担（{@code #undead} / {@code #arthropod} / {@code #aquatic}）。
     * 灾厄系在原版没有标签，仍旧走 {@code instanceof Raider}，与源侧一致。</p>
     */
    private static final Map<String, Predicate<LivingEntity>> MOB_TYPES = Map.of(
            "undead", victim -> victim.getType().is(EntityTypeTags.UNDEAD),
            "arthropod", victim -> victim.getType().is(EntityTypeTags.ARTHROPOD),
            "water", victim -> victim.getType().is(EntityTypeTags.AQUATIC),
            "illager", victim -> victim instanceof Raider);

    /** survival_time 折算比例：1000 ms = 1 点（1 秒 = 1 点，与 JSON 的 eventGoal 无关）。 */
    private static final long MS_PER_POINT = 1000L;

    /** 玩家下线时刻，用于登录时扣除离线时长。服务器重启后为空，靠 {@link #OFFLINE_GRACE_MS} 兜底。 */
    private static final Map<UUID, Long> LAST_LOGOUT = new ConcurrentHashMap<>();

    private XlvbEventCurioEvents() {
    }

    // ------------------------------------------------------------------
    // 击杀类：拆到 XlvbLivingDeathHandler（通用）/ XlvbGunKillHandler（枪械）
    // ------------------------------------------------------------------

    /**
     * 判断一只被击杀的生物是否命中变体的 {@code eventTarget}。
     *
     * <p>三种写法：</p>
     * <ul>
     *   <li>{@code null} / 空串 —— 任意击杀；</li>
     *   <li>{@code mob_type:<名字>} —— 实体类别（{@code undead} / {@code arthropod} / {@code water}），
     *       另加伪类型 {@code illager}（原版没有这个标签，只能走 {@code instanceof Raider}）；</li>
     *   <li>{@code entity:<命名空间:id>} —— 精确 {@code EntityType}，僵尸村民不算僵尸。</li>
     * </ul>
     */
    static boolean matchesTarget(@Nullable String target, LivingEntity victim) {
        if (target == null || target.isEmpty()) {
            return true;
        }
        if (target.startsWith(TAG_PREFIX)) {
            return victim.getType().is(entityTag(target));
        }
        if (target.startsWith(MOB_TYPE_PREFIX)) {
            Predicate<LivingEntity> test = MOB_TYPES.get(target.substring(MOB_TYPE_PREFIX.length()));
            return test != null && test.test(victim);
        }
        if (target.startsWith(ENTITY_PREFIX)) {
            ResourceLocation id = ResourceLocation.tryParse(target.substring(ENTITY_PREFIX.length()));
            return id != null && id.equals(BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()));
        }
        return false;
    }

    /**
     * 这条实体的 {@code mob_type:} 归类（与配方里 {@code mob_type:} 用的是同一张表）。
     *
     * <p>供「首杀记录」把归类一并写进饰品：配方可能写 {@code entity:} 也可能写
     * {@code mob_type:}，两个都记下来才能两种写法都比得对。</p>
     */
    @Nullable
    public static String mobTypeOf(LivingEntity entity) {
        for (Map.Entry<String, Predicate<LivingEntity>> entry : MOB_TYPES.entrySet()) {
            if (entry.getValue().test(entity)) {
                return entry.getKey();
            }
        }
        return null;
    }

    /**
     * 把 {@code "#minecraft:undead"} 解析成实体标签。
     *
     * <p>裸路径（{@code "#undead"}）由 {@link ResourceLocation#tryParse} 补上 {@code minecraft:}，
     * 与数据包里其它 id 的写法一致。</p>
     */
    private static TagKey<EntityType<?>> entityTag(String target) {
        ResourceLocation id = ResourceLocation.tryParse(target.substring(TAG_PREFIX.length()));
        return TagKey.create(Registries.ENTITY_TYPE,
                id == null ? ResourceLocation.fromNamespaceAndPath("minecraft", "empty") : id);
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

    // ------------------------------------------------------------------
    // 枪杀类：gunkill 走 XlvbGunKillHandler，headshot 走 TACZ EntityKillByGunEvent
    // ------------------------------------------------------------------

    /**
     * 枪械爆头击杀计数，由 {@code XlvbGunEvents} 的 {@code EntityKillByGunEvent} 转调。
     *
     * <p>TACZ 只在致死时带上爆头标记，所以 {@code event_headshot} 只能挂那条事件；
     * 它能覆盖的生物（普通怪、玩家）都不会踩到末影龙那个坑。
     * 普通枪杀由 {@link XlvbGunKillHandler} 走死亡事件处理，两者分工不重叠。</p>
     *
     * <p>调用点已做过「同一 killed + 同一 gameTime」去重，这里不再判重。</p>
     *
     * @param attacker 开枪者（已由调用方确认是服务端玩家）
     * @param victim   被击杀者
     * @param gunId    本次击杀所用枪械的注册 id，可为 {@code null}
     */
    public static void onGunHeadshot(ServerPlayer attacker, LivingEntity victim,
                                     @Nullable ResourceLocation gunId) {
        String gunType = XlvbGunKillHandler.gunTypeOf(gunId);
        XlvbEventCounter.addFiltered(attacker, EVENT_HEADSHOT, 1,
                (def, tag) -> matchesTarget(def.effectiveTarget(tag), victim)
                        && def.effectiveCondition(tag).matches(attacker, victim, gunType),
                XlEventWitness.ofKill(attacker, victim, gunType));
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
     * 往这个标签里塞的东西都会自动算进去。{@code isEdible} 用来排除同标签下不可食用的物品。</p>
     */
    @SubscribeEvent
    public static void onItemUseFinish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack used = event.getItem();
        // 1.21.1：Item#isEdible() 随食物数据组件化被删除，改判 FOOD 组件是否存在。
        if (used.isEmpty() || !used.is(ItemTags.FISHES) || !used.has(DataComponents.FOOD)) {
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
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // 1.21.1：PlayerTickEvent.Post 只在阶段末尾触发，不再需要判 phase。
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

    /** 目标维度为空 → 任意维度；只写路径（{@code the_nether}）也认。 */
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
        if (!(event.getEntity() instanceof ServerPlayer player)) {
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
        if (!to.isEmpty()) {
            // 维度到访不计数：把当前维度 id 作为键写进饰品的 NBT，配方用 nbt 子集匹配指定维度。
            XlvbEventCounter.recordDimension(player);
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
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        net.minecraft.world.level.block.state.BlockState state = event.getState();
        XlvbEventCounter.addFiltered(player, EVENT_MINE, 1,
                (def, tag) -> matchesBlockTarget(def.effectiveTarget(tag), state));
    }

    /** 合成产物。{@code eventTarget} 支持 {@code item:} 与 {@code item_tag:}。 */
    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ItemStack crafted = event.getCrafting();
        XlvbEventCounter.addFiltered(player, EVENT_CRAFT, 1,
                (def, tag) -> matchesItemTarget(def.effectiveTarget(tag), crafted));
    }

    /**
     * 繁殖出幼崽（NeoForge 的 {@code BabyEntitySpawnEvent}）。
     *
     * <p>用 {@code getCausedByPlayer()} 而不是 {@code getChild().getLoveCause()}：后者在幼崽
     * 生成瞬间还没写好，拿到的是 null。玩家不在线（自动化繁殖）时不计。</p>
     */
    @SubscribeEvent
    public static void onBabySpawn(BabyEntitySpawnEvent event) {
        if (event.getCausedByPlayer() instanceof ServerPlayer player) {
            XlvbEventCounter.add(player, EVENT_BREED, 1);
        }
    }

    /** 与村民完成一次交易（{@code MerchantResultSlotMixin} 转调）。 */
    public static void onTrade(ServerPlayer player) {
        XlvbEventCounter.add(player, EVENT_TRADE, 1);
    }

    /** 方块目标匹配：空 → 任意；{@code block:} 精确；{@code block_tag:} / {@code #tag} 按标签。 */
    private static boolean matchesBlockTarget(@Nullable String target,
                                               net.minecraft.world.level.block.state.BlockState state) {
        if (target == null || target.isBlank()) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (target.startsWith(BLOCK_PREFIX)) {
            return id != null && target.substring(BLOCK_PREFIX.length()).equals(id.toString());
        }
        if (target.startsWith(TAG_PREFIX)) {
            ResourceLocation tagId = ResourceLocation.tryParse(target.substring(TAG_PREFIX.length()));
            return tagId != null && state.is(TagKey.create(Registries.BLOCK, tagId));
        }
        if (target.startsWith(BLOCK_TAG_PREFIX)) {
            ResourceLocation tagId =
                    ResourceLocation.tryParse(target.substring(BLOCK_TAG_PREFIX.length()));
            return tagId != null && state.is(TagKey.create(Registries.BLOCK, tagId));
        }
        return false;
    }

    /** 物品目标匹配：空 → 任意；{@code item:} 精确；{@code item_tag:} / {@code #tag} 按标签。 */
    private static boolean matchesItemTarget(@Nullable String target, ItemStack stack) {
        if (target == null || target.isBlank()) {
            return true;
        }
        if (stack.isEmpty()) {
            return false;
        }
        if (target.startsWith(ITEM_PREFIX)) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            return id != null && target.substring(ITEM_PREFIX.length()).equals(id.toString());
        }
        if (target.startsWith(TAG_PREFIX)) {
            ResourceLocation tagId = ResourceLocation.tryParse(target.substring(TAG_PREFIX.length()));
            return tagId != null && stack.is(TagKey.create(Registries.ITEM, tagId));
        }
        if (target.startsWith(ITEM_TAG_PREFIX)) {
            ResourceLocation tagId =
                    ResourceLocation.tryParse(target.substring(ITEM_TAG_PREFIX.length()));
            return tagId != null && stack.is(TagKey.create(Registries.ITEM, tagId));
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
