package com.xlxyvergil.xlvergilbaubles.network;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 成就进度同步（S2C）：把「记账结果」原样下发给客户端。
 *
 * <p><b>为什么必须新开一个包</b>：成就进度存在
 * {@link com.xlxyvergil.xlvergilbaubles.capability.XlPlayerDataCapability}（只在服务端可用），
 * 而 tooltip 是客户端渲染的。旧工程把整个能力同步到客户端，本工程只同步 tooltip 真正会读的
 * 五个视图，避免把整份玩家账本摊到客户端：</p>
 * <ul>
 *   <li>{@code progress}：{@code advancement id → 进度}（旧 {@code getAchievementProgress}）；</li>
 *   <li>{@code counters}：{@code 计数器键 → 值}，含 {@code 成就id|实体} 形式的子击杀进度；</li>
 *   <li>{@code stats}：定义表里出现过的统计键 → 值，值由
 *       {@link com.xlxyvergil.xlvergilbaubles.evolution.XlAchievementMachine#statValue} 现取，
 *       客户端<b>不</b>自己查原版 stats（原版统计还要额外发请求包才会下发）；</li>
 *   <li>{@code biomes} / {@code dimensions}：到访集合，tooltip 用来显示「已到访/???」。</li>
 * </ul>
 *
 * <p>发送时机：登录、{@code /reload}、以及任何一次进度/计数器写入之后的脏标记刷新。</p>
 */
public final class SyncAchievementProgressS2CPacket implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<SyncAchievementProgressS2CPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "sync_achievement_progress"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncAchievementProgressS2CPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SyncAchievementProgressS2CPacket decode(RegistryFriendlyByteBuf buf) {
            return SyncAchievementProgressS2CPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SyncAchievementProgressS2CPacket packet) {
            SyncAchievementProgressS2CPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 载荷格式版本。字段/语义变化时 +1；客户端只接受相同版本，其余丢弃并保留旧快照。 */
    public static final int FORMAT_VERSION = 1;

    /** 单个 map 的条目上限（防御畸形包；正常玩家几百条量级）。 */
    public static final int MAX_ENTRIES = 4096;

    /** key/字符串的字符上限。 */
    public static final int MAX_KEY_LENGTH = 512;

    private final int formatVersion;
    private final Map<String, Integer> progress;
    private final Map<String, Integer> counters;
    private final Map<String, Integer> stats;
    private final List<String> biomes;
    private final List<String> dimensions;
    private final List<String> completed;

    public SyncAchievementProgressS2CPacket(int formatVersion,
            Map<String, Integer> progress,
            Map<String, Integer> counters,
            Map<String, Integer> stats,
            List<String> biomes,
            List<String> dimensions,
            List<String> completed) {
        this.formatVersion = formatVersion;
        this.progress = progress == null ? Map.of() : progress;
        this.counters = counters == null ? Map.of() : counters;
        this.stats = stats == null ? Map.of() : stats;
        this.biomes = biomes == null ? List.of() : biomes;
        this.dimensions = dimensions == null ? List.of() : dimensions;
        this.completed = completed == null ? List.of() : completed;
    }

    public int formatVersion() {
        return this.formatVersion;
    }

    public Map<String, Integer> progress() {
        return this.progress;
    }

    public Map<String, Integer> counters() {
        return this.counters;
    }

    public Map<String, Integer> stats() {
        return this.stats;
    }

    public List<String> biomes() {
        return this.biomes;
    }

    public List<String> dimensions() {
        return this.dimensions;
    }

    /** 已达成成就的 id 列表（服务端 {@code isDone} 的权威结果）。 */
    public List<String> completed() {
        return this.completed;
    }

    public static void encode(SyncAchievementProgressS2CPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.formatVersion);
        writeIntMap(buf, packet.progress);
        writeIntMap(buf, packet.counters);
        writeIntMap(buf, packet.stats);
        writeStringList(buf, packet.biomes);
        writeStringList(buf, packet.dimensions);
        writeStringList(buf, packet.completed);
    }

    public static SyncAchievementProgressS2CPacket decode(FriendlyByteBuf buf) {
        int formatVersion = buf.readVarInt();
        Map<String, Integer> progress = readIntMap(buf);
        Map<String, Integer> counters = readIntMap(buf);
        Map<String, Integer> stats = readIntMap(buf);
        List<String> biomes = readStringList(buf);
        List<String> dimensions = readStringList(buf);
        List<String> completed = readStringList(buf);
        return new SyncAchievementProgressS2CPacket(formatVersion, progress, counters, stats, biomes, dimensions,
                completed);
    }

    public static void handle(SyncAchievementProgressS2CPacket packet, IPayloadContext context) {
        ServerPlayer sender = context.player() instanceof ServerPlayer sp ? sp : null;
        context.enqueueWork(() -> { if (FMLEnvironment.dist.isClient()) ClientSink.accept(packet); });
    }

    // ============================================================== 编解码工具

    private static void writeIntMap(FriendlyByteBuf buf, Map<String, Integer> map) {
        int size = Math.min(map.size(), MAX_ENTRIES);
        buf.writeVarInt(size);
        int written = 0;
        for (Map.Entry<String, Integer> entry : map.entrySet()) {
            if (written++ >= size) {
                break;
            }
            String key = entry.getKey();
            buf.writeUtf(key.length() > MAX_KEY_LENGTH ? key.substring(0, MAX_KEY_LENGTH) : key, MAX_KEY_LENGTH);
            buf.writeVarInt(entry.getValue() == null ? 0 : entry.getValue());
        }
    }

    private static Map<String, Integer> readIntMap(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 进度同步包条目数异常（{}），按 0 处理", size);
            return Map.of();
        }
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            String key = buf.readUtf(MAX_KEY_LENGTH);
            out.put(key, buf.readVarInt());
        }
        return out;
    }

    private static void writeStringList(FriendlyByteBuf buf, List<String> list) {
        int size = Math.min(list.size(), MAX_ENTRIES);
        buf.writeVarInt(size);
        for (int i = 0; i < size; i++) {
            String value = list.get(i);
            if (value == null) {
                value = "";
            }
            buf.writeUtf(value.length() > MAX_KEY_LENGTH ? value.substring(0, MAX_KEY_LENGTH) : value, MAX_KEY_LENGTH);
        }
    }

    private static List<String> readStringList(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][achievements] 进度同步包列表长度异常（{}），按空表处理", size);
            return List.of();
        }
        List<String> out = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            out.add(buf.readUtf(MAX_KEY_LENGTH));
        }
        return out;
    }

    /** 客户端落地口：类加载隔离，专用服务器永远不链接带 {@code @OnlyIn(CLIENT)} 的快照类。 */
    private static final class ClientSink {
        private ClientSink() {
        }

        private static void accept(SyncAchievementProgressS2CPacket packet) {
            com.xlxyvergil.xlvergilbaubles.client.XlvbClientAchievementProgress.applySynced(
                    packet.formatVersion, packet.progress, packet.counters, packet.stats,
                    packet.biomes, packet.dimensions, packet.completed);
        }
    }
}
