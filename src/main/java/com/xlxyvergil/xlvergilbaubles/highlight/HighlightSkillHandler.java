package com.xlxyvergil.xlvergilbaubles.highlight;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.compat.lootr.LootrCompat;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 探索高亮的服务端权威逻辑（游戏总线，<b>放在 highlight 包，不碰 event 包</b>）。
 *
 * <p>职责边界：客户端只负责「按键 → 发包」与「画线框」，目标列表一律由服务端扫描后下发。
 * 扫描半径、未开启判定、佩戴复核全在这里，因此客户端改包也拿不到范围外的目标。</p>
 *
 * <p>与旧实现的差别只有一处：佩戴判定从「三个物品类」改成「三个变体 id」
 * （见 {@link HighlightSkillCurios}）。其余语义（半径 64、持续 30 秒、开箱即时刷新、
 * 换维度/退出清理）与旧工程一致。</p>
 */
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class HighlightSkillHandler {

    /** 扫描半径（格）：与旧工程一致，也是客户端线框的有效范围。 */
    public static final int RADIUS = 64;

    /** 半径平方（避免每次开方）。 */
    private static final int RADIUS_SQ = RADIUS * RADIUS;

    /**
     * 两次激活之间的最小 tick 间隔。
     *
     * <p>这不是玩法冷却，只是防「按住按键连发」把每 tick 一次的区块扫描刷成常态负载；
     * 10 tick 内重复按键直接被丢弃，不提示、不进冷却条。</p>
     */
    private static final long MIN_INTERVAL = 10L;

    /** 最近一次成功激活的 tick（按玩家）。 */
    private static final Map<UUID, Long> LAST_ACTIVATE = new HashMap<>();

    /** 当前持有有效高亮窗口的玩家。 */
    private static final Set<UUID> ACTIVE_PLAYERS = new HashSet<>();

    private HighlightSkillHandler() {
    }

    /**
     * 处理一次「按下高亮键」（C2S 包的落地点）。
     *
     * <p>未佩戴 Pado 系列时并不静默丢弃，而是<b>主动下发两个空包</b>：玩家可能刚把饰品
     * 摘下来，客户端还留着上一次的线框，必须被覆盖成空。</p>
     */
    public static void activate(@Nullable ServerPlayer player) {
        if (player == null) {
            return;
        }
        long now = player.level().getGameTime();
        UUID id = player.getUUID();
        Long last = LAST_ACTIVATE.get(id);
        if (last != null && now - last < MIN_INTERVAL) {
            return;
        }
        LAST_ACTIVATE.put(id, now);

        if (!HighlightSkillCurios.isWorn(player)) {
            ACTIVE_PLAYERS.remove(id);
            XlvbNet.sendLootrHighlights(player, List.of());
            XlvbNet.sendSpawnerHighlights(player, List.of());
            return;
        }
        ACTIVE_PLAYERS.add(id);
        refresh(player);
    }

    /**
     * 重新扫描并下发两组目标。
     *
     * <p>Lootr 两段（箱子 + 矿车）都走 {@link LootrCompat}，未装 Lootr 时它整体变成空表，
     * 刷怪笼段与 Lootr 无关、永远可用。</p>
     */
    private static void refresh(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        UUID id = player.getUUID();

        List<BlockPos> loot = new ArrayList<>();
        if (LootrCompat.isLoaded()) {
            scanUnopenedLootChests(level, player, loot);
            LootrCompat.collectUnopenedCarts(level, player.blockPosition(), RADIUS, id, loot);
        }
        XlvbNet.sendLootrHighlights(player, loot);
        XlvbNet.sendSpawnerHighlights(player, scanSpawners(level, player));
    }

    /**
     * 立刻刷新「正在高亮的玩家」的目标列表。
     *
     * <p>开箱后调用：刚被开过的 Lootr 箱子从「未开启」变成「已开启」，若不刷新，绿框会
     * 一直挂到 30 秒窗口结束，看起来像高亮失效。</p>
     */
    private static void refreshActive(ServerPlayer player) {
        if (ACTIVE_PLAYERS.contains(player.getUUID()) && HighlightSkillCurios.isWorn(player)) {
            refresh(player);
        }
    }

    /** 开容器：刚被开掉的箱子的绿框应当立刻消失。 */
    @SubscribeEvent
    public static void onOpenContainer(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refreshActive(player);
        }
    }

    /** 换维度：旧维度的坐标在新维度是另一批方块，必须清空后由客户端重新按键。 */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayer(player);
            XlvbNet.sendLootrHighlights(player, List.of());
            XlvbNet.sendSpawnerHighlights(player, List.of());
        }
    }

    /** 退出：把 uuid 从两个表里摘掉，避免长跑服务器上的无界增长。 */
    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearPlayer(player);
        }
    }

    private static void clearPlayer(ServerPlayer player) {
        UUID id = player.getUUID();
        ACTIVE_PLAYERS.remove(id);
        LAST_ACTIVATE.remove(id);
    }

    // ------------------------------------------------------------------ 扫描

    /**
     * 扫描周围区块里的 Lootr 容器，挑出「该玩家尚未开启」的那些。
     *
     * <p>按区块枚举而不是 {@code level.getBlockEntities()}：后者在 1.20.1 不存在，
     * 而且遍历整个维度的方块实体本来就不可接受。只碰已加载区块（{@code hasChunk}），
     * 未加载的区块意味着玩家看不到、也不需要高亮。</p>
     */
    private static void scanUnopenedLootChests(ServerLevel level, ServerPlayer player, List<BlockPos> out) {
        UUID id = player.getUUID();
        BlockPos base = player.blockPosition();
        int minCX = (base.getX() - RADIUS) >> 4;
        int maxCX = (base.getX() + RADIUS) >> 4;
        int minCZ = (base.getZ() - RADIUS) >> 4;
        int maxCZ = (base.getZ() + RADIUS) >> 4;

        for (int cx = minCX; cx <= maxCX; cx++) {
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                if (!level.getChunkSource().hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (pos.distSqr(base) > RADIUS_SQ) {
                        continue;
                    }
                    if (LootrCompat.isUnopened(level, pos, entry.getValue(), id)) {
                        out.add(pos);
                    }
                }
            }
        }
    }

    /** 扫描周围区块里的刷怪笼（不区分是否已失效：旧实现即如此）。 */
    private static List<BlockPos> scanSpawners(ServerLevel level, ServerPlayer player) {
        BlockPos base = player.blockPosition();
        List<BlockPos> out = new ArrayList<>();
        int minCX = (base.getX() - RADIUS) >> 4;
        int maxCX = (base.getX() + RADIUS) >> 4;
        int minCZ = (base.getZ() - RADIUS) >> 4;
        int maxCZ = (base.getZ() + RADIUS) >> 4;

        for (int cx = minCX; cx <= maxCX; cx++) {
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                if (!level.getChunkSource().hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (pos.distSqr(base) > RADIUS_SQ) {
                        continue;
                    }
                    if (entry.getValue() instanceof SpawnerBlockEntity) {
                        out.add(pos);
                    }
                }
            }
        }
        return out;
    }
}
