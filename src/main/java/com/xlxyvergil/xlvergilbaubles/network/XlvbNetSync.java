package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.link.CurioLinkRegistry;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopCatalog;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 配置同步的触发点（服务端）。
 *
 * <p>只在两个时刻推送整份 TOML：① 玩家登录；② 服务端配置热重载。其它时候客户端持有的
 * 就是权威值 —— 不再有「服务端改了某个数、客户端还在用旧值」的窗口。</p>
 *
 * <p>三个细节：</p>
 * <ul>
 *   <li><b>离线玩家跳过</b>：{@code getPlayerList().getPlayers()} 只含在线玩家，
 *       登录事件里也只在 {@code connection} 就绪后发；</li>
 *   <li><b>同 tick 去重</b>：{@code ModConfigEvent.Reloading} 在同一 tick 内可能触发多次
 *       （多份配置先后落地），按玩家 UUID 记录最后一次推送的游戏刻，同刻只发一次；</li>
 *   <li><b>顺序</b>：先配置、再补结界状态 —— 客户端解析配置要用的字段先到位。</li>
 * </ul>
 */
public final class XlvbNetSync {

    /** 每玩家最后一次配置推送的游戏刻（同 tick 去重）。 */
    private static final Map<UUID, Long> LAST_SENT_TICK = new ConcurrentHashMap<>();

    /** 空白之键联动规则的同 tick 去重表（与配置分开：两者触发时机不同，共用一个刻会互相吞掉）。 */
    private static final Map<UUID, Long> LAST_LINKS_TICK = new ConcurrentHashMap<>();

    /** 「读不到配置」只 warning 一次，避免每次重载刷屏。 */
    private static volatile boolean warnedMissingConfig;

    private XlvbNetSync() {
    }

    // ============================================================== 事件入口

    /** 玩家登录：推配置 + 补发本人已生效的结界状态。 */
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        pushConfig(player);
        pushLinks(player);
        pushFragments(player);
        // 结界可能是在该玩家离线期间由别人触发的，这里把全服状态补一遍（含他自己）
        resyncBarriers(server);
        Xlvergilbaubles.LOGGER.debug("Synced config, blank-key links, record fragments and barrier state to {}",
                player.getGameProfile().getName());
    }

    /**
     * 数据包同步（登录补齐 + {@code /reload} 后的全量重发）。
     *
     * <p>重载时 {@code getPlayer()} 为 null，只对全体在线玩家发；登录时只有一个目标。规则表本身在
     * {@link CurioLinkRegistry#apply} 里已经落地并刷新过佩戴者，这里只负责让客户端 tooltip
     * 跟上新表。</p>
     */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        MinecraftServer server = event.getPlayerList().getServer();
        if (server == null) {
            return;
        }
        ServerPlayer single = event.getPlayer();
        // 泰辛商店目录随数据包重算：条目就是配方（recipe/shop/*.json），必须在配方表换好之后
        // （本事件）再算，否则读到的是上一版条目。目录不再下发 —— 客户端自己读本端配方表。
        XlShopCatalog.rebuild();
        if (single != null) {
            pushLinks(single);
            pushFragments(single);
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            pushLinks(player);
            pushFragments(player);
        }
    }

    /** 玩家退出：清掉去重与限流记录，避免 UUID 表随游戏时长无限增长。 */
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID id = player.getUUID();
        LAST_SENT_TICK.remove(id);
        LAST_LINKS_TICK.remove(id);
        ActivateZhenWoBarrierC2SPacket.forget(id);
        EdenSeriesSkillC2SPacket.forget(id);
        EdenMineralC2SPacket.forget(id);
    }

    /**
     * 配置热重载：只认本模组 COMMON 那一份 spec；没有服务端实例（纯客户端）直接跳过。
     *
     * <p>顺便重广播结界状态：结界半径 / 持续时间都是配置项，重载后已生效的结界
     * 半径需要立刻在客户端跟着变，否则画出来的圈还是旧半径。</p>
     */
    public static void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() != XlvbConfig.SPEC) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            pushConfig(player);
        }
        resyncBarriers(server);
        Xlvergilbaubles.LOGGER.debug("Config reloaded, pushed TOML to {} player(s)", server.getPlayerList().getPlayerCount());
    }

    // ============================================================== 内部实现

    /** 单玩家推送（带同 tick 去重）。 */
    private static void pushConfig(ServerPlayer player) {
        long tick = player.serverLevel().getGameTime();
        Long previous = LAST_SENT_TICK.get(player.getUUID());
        if (previous != null && previous == tick) {
            return;
        }
        LAST_SENT_TICK.put(player.getUUID(), tick);

        String toml = readServerToml();
        if (toml == null || toml.isBlank()) {
            if (!warnedMissingConfig) {
                warnedMissingConfig = true;
                Xlvergilbaubles.LOGGER.warn("Cannot read own config file; client keeps using its stale read-only view");
            }
            return;
        }
        XlvbNet.sendConfig(player, toml);
    }

    /**
     * 单玩家下发空白之键联动规则（带同 tick 去重）。
     *
     * <p>表为空也照发：客户端据此把旧快照覆盖成空表，否则 tooltip 会一直显示上一份内容。</p>
     */
    private static void pushLinks(ServerPlayer player) {
        long tick = player.serverLevel().getGameTime();
        Long previous = LAST_LINKS_TICK.get(player.getUUID());
        if (previous != null && previous == tick) {
            return;
        }
        LAST_LINKS_TICK.put(player.getUUID(), tick);
        XlvbNet.sendLinks(player, CurioLinkRegistry.toDocument());
    }

    /**
     * 单玩家下发记录残片表。
     *
     * <p>残片表只在服务端数据包加载（AddReloadListenerEvent 不触发客户端），客户端 getName /
     * 创造页全靠这份同步。表小（几十条），不做同 tick 去重；空表照发覆盖旧快照。</p>
     */
    private static void pushFragments(ServerPlayer player) {
        XlvbNet.sendFragments(player,
                com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry.toDocument());
    }

    /** 把当前所有「结界正在生效」的佩戴者状态补发给全服（含佩戴者自己）。 */
    private static void resyncBarriers(MinecraftServer server) {
        for (ServerPlayer wearer : server.getPlayerList().getPlayers()) {
            ActivateZhenWoBarrierC2SPacket.broadcastIfActive(wearer);
        }
    }

    /**
     * 读服务端自己的配置全文。
     *
     * <p>优先读磁盘原文（保留注释与键序，客户端 tooltip 之外若要做原样展示也是这一份）；
     * 拿不到文件（例如配置由代码注入、非文件型）时退回内存序列化 —— 值完全一致，只是丢注释。</p>
     */
    @Nullable
    public static String readServerToml() {
        ModConfig config = findCommonConfig();
        if (config == null) {
            return null;
        }
        // 1.21.1 的 ModConfig 不再暴露 getConfigData()：直接读磁盘原文，
        // 保留注释与键序（客户端 tooltip 展示用的就是这一份）。
        Path file = FMLPaths.CONFIGDIR.get().resolve(config.getFileName());
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            Xlvergilbaubles.LOGGER.warn("Failed to read config file {}", file, e);
            return null;
        }
    }

    /** 按 modId 找本模组的 COMMON 配置（1.21.1 用 ModConfigs 查询，ConfigTracker 的字段已不对外）。 */
    @Nullable
    private static ModConfig findCommonConfig() {
        for (ModConfig config : ModConfigs.getModConfigs(Xlvergilbaubles.MODID)) {
            if (config.getType() == ModConfig.Type.COMMON) {
                return config;
            }
        }
        return null;
    }
}