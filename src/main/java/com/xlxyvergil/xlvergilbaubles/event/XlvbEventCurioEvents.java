package com.xlxyvergil.xlvergilbaubles.event;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import javax.annotation.Nullable;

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
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 事件饰品的「事件源」接线（S3）。
 *
 * <p>本类只做三件事：把游戏事件翻译成 {@code eventType} + 目标玩家，转交
 * {@link XlvbEventCounter} 累加；维护 {@code survival_time} 的在线持有累计；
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
 *   <tr><td>{@code survival_time}</td><td>不用事件：主/副手持有且存活时逐 tick 累计，离手即停，死亡清零</td></tr>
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

    /**
     * 事件计数用的枪械类型：8 种独立类型，不做别名归一。
     *
     * <p>手枪 pistol / 步枪 rifle / 射手步枪 dmr / 冲锋枪 smg / 重型武器 rpg /
     * 机枪 mg / 狙击枪 sniper / 霰弹枪 shotgun。</p>
     *
     * <p><b>与 tcclib 的口径差异是刻意的</b>：{@code GunTypeChecker.normalizeGunType}
     * 把 dmr 归一成 rifle，那是「饰品手持生效」的判定口径；事件饰品的出厂限定要能
     * 单独卖「射手步枪」这一种，所以这里保留 TACZ 原始类型串，不归一。</p>
     */
    static final java.util.Set<String> EVENT_GUN_TYPES = java.util.Set.of(
            "pistol", "rifle", "dmr", "smg", "rpg", "mg", "sniper", "shotgun");
    public static final String EVENT_KILL_TALLER = "kill_taller";
    public static final String EVENT_KILL_SHORTER = "kill_shorter";
    /** 佩戴时长（1 秒 = 1 点）。 */
    public static final String EVENT_SURVIVAL_TIME = "survival_time";
    /** 在指定维度里戴上饰品（条件走 {@code eventCond.dimension}）。 */
    public static final String EVENT_DIMENSION_VISIT = "dimension_visit";

    /** 已落盘但还没折算成点数的毫秒余数（0..999），跨多次持有/多次会话保留。 */
    public static final String TAG_SURVIVAL_MS = "survival_ms";

    /** 每个服务端玩家 tick 记入的毫秒数：20 tick = 1000 ms，即在线持有 1 秒记 1 点。 */
    private static final long TICK_MS = 50L;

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

    /**
     * 在线玩家的「尚未落盘增量」。只有本 tick 仍被持有的改装件才会累加，
     * 离手/死亡/下线即移出或清理；离线玩家不在表里，因此离线时间天然不计。
     */
    private static final Map<UUID, Map<SiteKey, PendingSurvival>> PENDING = new ConcurrentHashMap<>();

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
     * 玩家本人死亡：把背包与双手里所有 {@code survival_time} 改装件的连续存活进度清零重来。
     *
     * <p>生存时长记的是「连续存活」，死一次就归零。两个键一起处理：
     * {@code event_count → 0}、{@code survival_ms} 删除。
     * 清零范围覆盖整个玩家背包（含快捷栏、盔甲、副手）以及主手，避免把改装件收进背包就能保住进度。</p>
     *
     * <p>改完广播一次容器变更，让客户端 tooltip 立刻回到 00:00，而不是停在死亡前的读数。</p>
     */
    public static void onPlayerDeath(ServerPlayer player) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        // 尚未落盘的零碎增量随死亡一起作废，不能先结算再清零。
        PENDING.remove(player.getUUID());
        boolean changed = false;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            changed |= resetSurvivalCharms(inventory.getItem(i));
        }
        changed |= resetSurvivalCharms(player.getOffhandItem());
        changed |= resetSurvivalCharms(player.getMainHandItem());
        if (changed) {
            player.containerMenu.broadcastChanges();
            player.getInventory().setChanged();
        }
    }

    /** 清零一件武器上安装的所有 survival_time 改装件；返回是否真的写过 NBT。 */
    private static boolean resetSurvivalCharms(ItemStack weapon) {
        boolean changed = false;
        for (XlvbEventCounter.EventSite site : XlvbEventCounter.sitesOn(weapon)) {
            if (!isSurvivalCharm(site.mod())) {
                continue;
            }
            changed |= XlvbEventCounter.updateSite(site, tag -> {
                tag.putInt(EventCharm.TAG_EVENT_COUNT, 0);
                tag.remove(TAG_SURVIVAL_MS);
            });
        }
        return changed;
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
     * @param attacker 开枪者（实际造成击杀的玩家或生物，直接读取其主手武器计数）
     * @param victim   被击杀者
     * @param gunId    本次击杀所用枪械的注册 id，可为 {@code null}
     */
    public static void onGunHeadshot(LivingEntity attacker, LivingEntity victim,
                                     @Nullable ResourceLocation gunId) {
        String gunType = XlvbGunKillHandler.gunTypeOf(gunId);
        // 限定（枪械类型等）来自饰品出厂 NBT 的 eventCond，这里只判定、不写快照。
        XlvbEventCounter.addFiltered(attacker, EVENT_HEADSHOT, 1,
                (def, tag) -> matchesTarget(def.effectiveTarget(tag), victim)
                        && def.effectiveCondition(tag).matches(attacker, victim, gunType));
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
    // survival_time：在线持有逐 tick 累计 / 离手即停 / 死亡清零 / 离线不计
    // ------------------------------------------------------------------

    /**
     * 服务端玩家每 tick 驱动一次在线计时。只有这一 tick 仍被主手或副手持有、
     * 且位于变体限定维度内的 survival_time 改装件才会获得 {@link #TICK_MS} 的增量；
     * 每凑满 {@link #MS_PER_POINT} 落盘一次（约每秒写一次 NBT）。
     */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        tickSurvival(player);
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
     * 下线前把在线期间尚未落盘的零碎毫秒余数写回安装件 NBT，再清掉该玩家的内存表。
     * 不记录下线时刻、也不在下次登录补记，因此离线时间不会进入存活时长。
     */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Map<SiteKey, PendingSurvival> states = PENDING.remove(player.getUUID());
            if (states == null || states.isEmpty()) {
                return;
            }
            boolean changed = false;
            for (PendingSurvival state : states.values()) {
                changed |= flushPending(state);
            }
            if (changed) {
                player.getInventory().setChanged();
            }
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

    /** 某一枚当前持有的 survival 改装件尚未落盘的在线时长增量。 */
    private static final class PendingSurvival {
        private XlvbEventCounter.EventSite site;
        private long pendingMs;
        private long lastSeenTick;

        private PendingSurvival(XlvbEventCounter.EventSite site) {
            this.site = site;
        }
    }

    /**
     * 已安装改装件的稳定身份：武器栈按对象身份区分（同一把武器在手中不换对象），
     * 改装件按槽组 + 槽位 + 变体 id 区分，避免双手同款或同武器多枚互相串账。
     */
    private static final class SiteKey {
        private final ItemStack weapon;
        private final ResourceLocation group;
        private final int index;
        private final ResourceLocation variantId;

        private SiteKey(XlvbEventCounter.EventSite site) {
            this.weapon = site.weapon();
            this.group = site.group();
            this.index = site.index();
            this.variantId = site.variantId();
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof SiteKey that)) {
                return false;
            }
            return weapon == that.weapon && index == that.index
                    && group.equals(that.group) && variantId.equals(that.variantId);
        }

        @Override
        public int hashCode() {
            int result = System.identityHashCode(weapon);
            result = 31 * result + group.hashCode();
            result = 31 * result + index;
            result = 31 * result + variantId.hashCode();
            return result;
        }
    }

    /**
     * 在线计时主循环：只有这一 tick 仍由主手或副手持有、存活且在目标维度内才累加 {@link #TICK_MS}；
     * 凑满 1 秒立即落盘，所以 tooltip 的 {@code event_count} 在持有期间每秒增长，不再等下线或换维度。
     */
    private static void tickSurvival(ServerPlayer player) {
        UUID playerId = player.getUUID();
        if (!player.isAlive()) {
            // 死亡事件已把 NBT 清零；这里只丢弃残留的内存增量，死后既不再计时也不写回。
            PENDING.remove(playerId);
            return;
        }
        long nowTick = player.level().getGameTime();
        ResourceLocation dimension = player.level().dimension().location();
        Map<SiteKey, PendingSurvival> states = PENDING.get(playerId);
        boolean changed = false;
        for (XlvbEventCounter.EventSite site : XlvbEventCounter.carriedSites(player)) {
            if (!isSurvivalCharm(site.mod()) || !isInTargetDimension(site.mod(), dimension)) {
                continue;
            }
            if (states == null) {
                states = new HashMap<>();
                PENDING.put(playerId, states);
            }
            SiteKey key = new SiteKey(site);
            PendingSurvival state = states.get(key);
            if (state == null) {
                state = new PendingSurvival(site);
                states.put(key, state);
            }
            state.site = site;
            state.lastSeenTick = nowTick;
            state.pendingMs += TICK_MS;
            if (state.pendingMs >= MS_PER_POINT) {
                changed |= flushPending(state);
            }
        }
        if (states != null && !states.isEmpty()) {
            Iterator<Map.Entry<SiteKey, PendingSurvival>> iterator = states.entrySet().iterator();
            while (iterator.hasNext()) {
                PendingSurvival state = iterator.next().getValue();
                if (state.lastSeenTick != nowTick) {
                    // 本 tick 不再被任何一只手持有（收起/换下/卸下/离开目标维度）：停表并写回零碎余数。
                    changed |= flushPending(state);
                    iterator.remove();
                }
            }
            if (states.isEmpty()) {
                PENDING.remove(playerId, states);
            }
        }
        if (changed) {
            player.containerMenu.broadcastChanges();
            player.getInventory().setChanged();
        }
        // 维度到访只记录最后所在维度；计数在重生/维度变化事件里另行累加，每 20 tick 巡检一次。
        if (player.tickCount % 20 == 0) {
            XlvbEventCounter.recordDimension(player);
        }
    }

    /**
     * 把内存增量并入安装件 NBT：{@code survival_ms} 补足整秒的部分进 {@code event_count}，
     * 余数写回 {@code survival_ms}。
     *
     * <p>无论写回成功与否都清空这次的内存增量：失败至多损失约 1 秒的在线时长，
     * 不会在下 tick 重复入账。返回是否真的发起了 NBT 写回。</p>
     */
    private static boolean flushPending(PendingSurvival state) {
        XlvbEventCounter.EventSite site = state.site;
        long pendingMs = state.pendingMs;
        state.pendingMs = 0L;
        CompoundTag tag = site.tag();
        long storedResidual = Math.max(0L, tag.getLong(TAG_SURVIVAL_MS));
        long totalMs = storedResidual + pendingMs;
        long residualMs = totalMs % MS_PER_POINT;
        int points = (int) Math.min(XlvbEventCounter.MAX_COUNT, totalMs / MS_PER_POINT);
        if (pendingMs <= 0L && residualMs == storedResidual) {
            return false;
        }
        return XlvbEventCounter.updateSite(site, mutable -> {
            mutable.putLong(TAG_SURVIVAL_MS, residualMs);
            if (points > 0) {
                int current = Math.max(0, mutable.getInt(EventCharm.TAG_EVENT_COUNT));
                mutable.putInt(EventCharm.TAG_EVENT_COUNT,
                        (int) Math.min(XlvbEventCounter.MAX_COUNT, (long) current + points));
            }
        });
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
