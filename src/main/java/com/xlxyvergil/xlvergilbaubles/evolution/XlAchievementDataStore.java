package com.xlxyvergil.xlvergilbaubles.evolution;

import net.neoforged.neoforge.common.NeoForge;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.capability.XlPlayerDataCapability;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.fml.loading.FMLPaths;

/**
 * 成就 / 进化定义的<b>文件加载器</b>（服务端权威，数据源为 {@code config/} 目录）。
 *
 * <p><b>为什么从数据包搬到 config</b>：这份文件是整套进化链的唯一权威数据，玩家改一条
 * 就应当立刻生效，不该被「没装数据包 / 数据包被整合包覆盖 / 服务端 data 目录不可写」折磨。
 * config 目录是玩家与整合包作者默认会去看的位置，改完 {@code /reload} 即重读。</p>
 *
 * <p><b>首启释放</b>：jar 内 {@code xlvergilbaubles_defaults/achievement_definitions.json} 是种子，
 * 首次启动复制到 {@code config/xlvergilbaubles/achievement_definitions.json}；文件已存在时
 * <b>绝不覆盖</b> —— 覆盖会把玩家手改的链抹掉。</p>
 *
 * <p><b>失败策略</b>：读不动 / JSON 坏 / 根对象缺字段 → 只 warn 并保留上一份表（进程继续跑）；
 * 单条定义缺 {@code trigger} → warn 后跳过该条。铁则是不抛异常：这张表在每条击杀事件里被读，
 * 崩一次就是整个服务端崩。</p>
 *
 * <p><b>下发</b>：文件全文原样存进 {@link #loadedJson}，由 {@link XlvbNet#sendAchievements}
 * 在登录与 {@code /reload} 后各发一次，客户端只做只读快照（JEI / tooltip 用）。</p>
 *
 * <p><b>线程模型</b>：只在服务端主线程（服务器启动、玩家登录、数据包同步）里整体替换，
 * 与 {@link XlAchievementDefinitions#apply} 的「先建新表再换引用」一致。</p>
 */
public final class XlAchievementDataStore {

    /** config 下的子目录（模组独占一个目录，避免和别的模组抢文件名）。 */
    public static final String CONFIG_SUBDIR = "xlvergilbaubles";

    /** 数据文件名（旧版单文件形态）。 */
    public static final String FILE_NAME = "achievement_definitions.json";

    /** jar 内种子资源路径（与 {@link #FILE_NAME} 内容同构）。 */
    public static final String SEED_RESOURCE = "/xlvergilbaubles_defaults/" + FILE_NAME;

    /** 每玩家最后一次下发成就定义的游戏刻（登录事件与数据包同步在同一 tick 都会到，去重）。 */
    private static final Map<UUID, Long> LAST_SENT_TICK = new ConcurrentHashMap<>();

    /**
     * 成就进度有变化、等待下发的玩家（脏标记）。
     *
     * <p>进度写入发生在每条击杀/统计事件里，逐次发包会放大网络流量，所以记账侧只置脏，
     * 由服务端 tick 每 {@link #PROGRESS_FLUSH_INTERVAL_TICKS} tick 统一刷新一次
     * （最坏 200ms 延迟，tooltip 读的是游戏内数据，肉眼无感）。</p>
     */
    private static final Set<UUID> PROGRESS_DIRTY = ConcurrentHashMap.newKeySet();

    /** 脏标记刷新间隔（tick）。 */
    public static final int PROGRESS_FLUSH_INTERVAL_TICKS = 10;

    /** 刷新节拍计数。 */
    private static long progressFlushCounter;

    /** 最后一次成功读入的文件全文（下发给客户端的载荷；未加载时为 null）。 */
    @Nullable
    private static volatile String loadedJson;

    /** 是否已成功读入过一份文件。 */
    private static volatile boolean loaded;

    /** 「种子都缺」/「配置写不进去」这类结构性错误只 warn 一次。 */
    private static volatile boolean warnedSeed;

    private XlAchievementDataStore() {
    }

    // ============================================================== 事件入口

    /** 服务器启动：读一次 config 文件（此时不依赖任何数据包）。 */
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        reload();
    }

    /** 玩家登录：确保表已加载，并把整份 JSON 推给他。 */
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ensureLoaded();
        push(player);
        // 定义（条件是什么）与进度（现在到几）分两包：tooltip 两者齐了才显示 x/y。
        sendProgress(player);
    }

    /**
     * 数据包同步（登录补齐 + {@code /reload} 全量重发）。
     *
     * <p>{@code /reload} 时 {@code getPlayer()} 为 null：先重读 config 文件（玩家改完文件直接
     * {@code /reload} 就能生效），再推给全体在线玩家；登录时只推给那一个人。</p>
     */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        MinecraftServer server = event.getPlayerList().getServer();
        if (server == null) {
            return;
        }
        ServerPlayer single = event.getPlayer();
        if (single != null) {
            ensureLoaded();
            push(single);
            sendProgress(single);
            return;
        }
        reload();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            push(player);
            sendProgress(player);
        }
    }

    /** 玩家退出：清掉去重记录，避免 UUID 表随游戏时长增长。 */
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_SENT_TICK.remove(player.getUUID());
            PROGRESS_DIRTY.remove(player.getUUID());
        }
    }

    // ============================================================== 加载

    /** 确保至少尝试过一次加载（登录早于启动事件的异常顺序下兜底）。 */
    private static void ensureLoaded() {
        if (!loaded) {
            reload();
        }
    }

    /**
     * 重读 {@code config/xlvergilbaubles/achievement_definitions.json}，整体替换两张表。
     *
     * <p>整个方法幂等：文件没变时结果与上次一致；文件坏了则保留上一份表，仅每份坏文件 warn 一次。</p>
     */
    public static synchronized void reload() {
        Path path = configPath();
        ensureSeeded(path);
        if (!Files.isReadable(path)) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 配置文件不可读：{}（成就表维持旧值）", path);
            return;
        }
        String text;
        try {
            text = Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException exception) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 读取配置文件失败：{}（成就表维持旧值）", path, exception);
            return;
        }
        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (parsed == null || !parsed.isJsonObject()) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] {} 的根不是 JSON 对象（成就表维持旧值）", path);
                return;
            }
            root = parsed.getAsJsonObject();
        } catch (RuntimeException exception) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] {} 不是合法 JSON（成就表维持旧值）", path, exception);
            return;
        }

        List<XlAchievementDefinition> definitions = readDefinitions(root, path);
        if (definitions.isEmpty()) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] {} 里一条定义也没解析出来（成就表维持旧值）", path);
            return;
        }
        // 进化链不再是独立文件：从每条定义自己的 reward 反推（旧工程就是这一形态）
        XlAchievementDefinitions.apply(definitions);
        XlEvolutionRegistry.applyFromRewards(definitions);
        loadedJson = text;
        loaded = true;
        Xlvergilbaubles.LOGGER.info("[XLVB][achievements] 已从 {} 装载 {} 条成就定义 / {} 条进化链（联动 {} 条）",
                path, XlAchievementDefinitions.size(), XlEvolutionRegistry.size(),
                XlEvolutionRegistry.linkedCount());
    }

    /** 当前配置文件的绝对路径（日志与命令提示用）。 */
    public static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve(CONFIG_SUBDIR).resolve(FILE_NAME);
    }

    /**
     * 下发给客户端的载荷：最后一次<b>成功</b>读入的文件全文。
     *
     * @return 未加载过时为 null（此时不发包，客户端保留自己的旧快照/jar 内种子）
     */
    @Nullable
    public static String toDocument() {
        return loadedJson;
    }

    // ============================================================== 内部实现

    /** 首启释放种子；目标已存在时一个字节都不动。 */
    private static void ensureSeeded(Path path) {
        if (Files.exists(path)) {
            return;
        }
        Path parent = path.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException exception) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 创建配置目录失败：{}", parent, exception);
                return;
            }
        }
        try (InputStream seed = XlAchievementDataStore.class.getResourceAsStream(SEED_RESOURCE)) {
            if (seed == null) {
                if (!warnedSeed) {
                    warnedSeed = true;
                    Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] jar 内缺少种子 {}，无法释放默认成就定义", SEED_RESOURCE);
                }
                return;
            }
            Files.copy(seed, path);
            Xlvergilbaubles.LOGGER.info("[XLVB][achievements] 首次启动，已释放默认成就定义到 {}", path);
        } catch (IOException | RuntimeException exception) {
            if (!warnedSeed) {
                warnedSeed = true;
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 释放默认成就定义到 {} 失败", path, exception);
            }
        }
    }

    /**
     * 读 {@code achievements} 对象（兼容两种形态：带 {@code achievements} 外层，或根就是扁平 map）。
     *
     * <p>键允许写成裸路径（{@code raven_to_island}）或全 id；裸路径补本模组命名空间。</p>
     */
    private static List<XlAchievementDefinition> readDefinitions(JsonObject root, Path path) {
        JsonObject achievements;
        if (root.has("achievements")) {
            achievements = XlAchievementDefinition.asObject(root.get("achievements"));
            if (achievements == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] {} 的 achievements 不是对象", path);
                return List.of();
            }
        } else {
            achievements = root;
        }

        List<XlAchievementDefinition> out = new ArrayList<>();
        List<ResourceLocation> seen = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : achievements.entrySet()) {
            JsonObject json = XlAchievementDefinition.asObject(entry.getValue());
            if (json == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 {} 不是对象，跳过", entry.getKey());
                continue;
            }
            ResourceLocation id = toId(entry.getKey());
            if (id == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 id 非法：{}，跳过", entry.getKey());
                continue;
            }
            if (seen.contains(id)) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 id 重复：{}（后一条覆盖前一条）", id);
            } else {
                seen.add(id);
            }
            XlAchievementDefinition definition = XlAchievementDefinition.parse(id, json);
            if (definition == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 {} 缺少 trigger，跳过", id);
                continue;
            }
            if (!definition.trigger().equals(XlAchievementDefinition.TRIGGER_AUTO)
                    && !isKnownTrigger(definition.trigger())) {
                // 未知 trigger 只 warn：配置文件可能来自更新版本的工程
                Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 定义 {} 的 trigger「{}」本工程未实现，将永不触发",
                        id, definition.trigger());
            }
            out.add(definition);
        }
        return out;
    }

    /** 裸路径补本模组命名空间；非法 id 返回 null。 */
    @Nullable
    private static ResourceLocation toId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return ResourceLocation.tryParse(raw.contains(":") ? raw : Xlvergilbaubles.MODID + ":" + raw);
    }

    /** 本工程实现了的 trigger 集合（供加载期告警用）。 */
    private static boolean isKnownTrigger(String trigger) {
        return switch (trigger) {
            case XlAchievementDefinition.TRIGGER_GUN_KILL,
                 XlAchievementDefinition.TRIGGER_GUN_HEADSHOT_KILL,
                 XlAchievementDefinition.TRIGGER_LIVING_DEATH,
                 XlAchievementDefinition.TRIGGER_BLEEDING_SETTLEMENT,
                 XlAchievementDefinition.TRIGGER_STAT_POLLING,
                 XlAchievementDefinition.TRIGGER_BIOME_VISIT,
                 XlAchievementDefinition.TRIGGER_FISH_CAUGHT,
                 XlAchievementDefinition.TRIGGER_FISH_FOOD_EATEN,
                 XlAchievementDefinition.TRIGGER_ZOMBIE_VILLAGER_CURED,
                 XlAchievementDefinition.TRIGGER_ITEMS_CRAFTED,
                 XlAchievementDefinition.TRIGGER_PLAY_TIME,
                 XlAchievementDefinition.TRIGGER_RAID_VICTORY -> true;
            default -> false;
        };
    }

    /** 单玩家下发（同 tick 去重）。 */
    private static void push(ServerPlayer player) {
        long tick = player.serverLevel().getGameTime();
        Long previous = LAST_SENT_TICK.get(player.getUUID());
        if (previous != null && previous == tick) {
            return;
        }
        LAST_SENT_TICK.put(player.getUUID(), tick);
        XlvbNet.sendAchievements(player, toDocument());
    }

    /** 是否已成功装载过一份定义（调试命令 / 日志用）。 */
    public static boolean isLoaded() {
        return loaded;
    }

    // ============================================================== 进度同步

    /**
     * 记账侧调用：标记该玩家的成就进度需要重新下发。
     *
     * <p>只置一个 UUID，不做任何序列化；真正的组包在 {@link #flushDirtyProgress} 里做，
     * 因此连杀 50 只怪也只会产生一次发包。</p>
     */
    public static void markProgressDirty(@Nullable ServerPlayer player) {
        if (player != null) {
            PROGRESS_DIRTY.add(player.getUUID());
        }
    }

    /** 服务端节拍调用：把脏玩家的最新进度快照发出去。 */
    public static void flushDirtyProgress(MinecraftServer server) {
        if (PROGRESS_DIRTY.isEmpty()) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (PROGRESS_DIRTY.remove(player.getUUID())) {
                sendProgress(player);
            }
        }
    }

    /**
     * 单玩家下发进度快照（登录、{@code /reload}、脏刷新共用）。
     *
     * <p>值为<b>服务端现取</b>：累计进度取 {@link XlAchievementMachine#progress}，子击杀取
     * {@link XlAchievementMachine#counter}，统计条件取 {@link XlAchievementMachine#statValue}，
     * 到访集合取 capability —— 与发放成就读的是同一份账本，不另算。</p>
     */
    public static void sendProgress(ServerPlayer player) {
        XlPlayerDataCapability.Handler handler = XlPlayerDataCapability.get(player);
        if (handler == null) {
            return;
        }
        XlvbNet.sendAchievementProgress(player,
                handler.progressSnapshot(),
                handler.counterSnapshot(),
                collectStatSnapshot(player),
                List.copyOf(handler.visitedBiomeSnapshot()),
                List.copyOf(handler.visitedDimensionSnapshot()),
                collectCompleted(player));
    }

    /**
     * 已达成成就 id 列表。
     *
     * <p>客户端 {@code ClientAdvancements} 没有公开的进度读取口（{@code progress} 是 private），
     * 所以「已达成」这一位由服务端在快照里带过去，判定仍走
     * {@link XlAchievementMachine#isDone}，与发成就是同一个判断。</p>
     */
    private static List<String> collectCompleted(ServerPlayer player) {
        List<String> completed = new ArrayList<>();
        for (XlAchievementDefinition definition : XlAchievementDefinitions.all()) {
            if (XlAchievementMachine.isDone(player, definition.id())) {
                completed.add(definition.id().toString());
            }
        }
        return completed;
    }

    /**
     * 收集定义表里出现过的所有统计键的当前值。
     *
     * <p>只取定义引用到的键：全量统计表（原版几百项）没必要每次都发。</p>
     */
    private static Map<String, Integer> collectStatSnapshot(ServerPlayer player) {
        Set<String> keys = new LinkedHashSet<>();
        for (XlAchievementDefinition definition : XlAchievementDefinitions.all()) {
            XlAchievementDefinition.Conditions conditions = definition.conditions();
            if (conditions == null) {
                continue;
            }
            if (conditions.stat() != null) {
                keys.add(conditions.stat());
            }
            conditions.extraStats().forEach(extra -> {
                if (extra != null && extra.stat() != null) {
                    keys.add(extra.stat());
                }
            });
        }
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String key : keys) {
            out.put(key, XlAchievementMachine.statValue(player, key));
        }
        return out;
    }
}
