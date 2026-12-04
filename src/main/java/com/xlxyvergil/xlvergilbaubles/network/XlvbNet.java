package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 本模组唯一的网络通道：{@code xlvergilbaubles:main}。
 *
 * <p>协议版本由常量 {@link #PROTOCOL_VERSION} 自管，两端不一致时 Forge 会在握手阶段
 * 直接拒连（{@code newSimpleChannel} 的第 3/4 个参数就是两侧的版本比对谓词），
 * 因此包里不需要再带「通道版本」。包里携带的是 <b>载荷格式版本</b>
 * {@link SyncXlvbConfigS2CPacket#FORMAT_VERSION}，用于让客户端在新旧服务端混搭时
 * 丢弃看不懂的配置文本，而不是解析出半套值。</p>
 *
 * <p>方向划分：{@code S2C} 只有真我结界状态与整份 TOML 配置；{@code C2S} 只有
 * 「按下技能键」这类**意图**，真正的效果一律由服务端复核后执行（见
 * {@link ActivateZhenWoBarrierC2SPacket} / {@link EdenSeriesSkillC2SPacket}）。</p>
 */
public final class XlvbNet {

    /** 通道协议版本：任何包的字段增删都必须改这里，否则新旧端会解出错误字段。 */
    public static final String PROTOCOL_VERSION = "6";

    /** 通道名（{@code xlvergilbaubles:main}）。 */
    private static final String CHANNEL_PATH = "main";

    /** 与 tcclib 同一种写法：SimpleChannel 自带事件驱动收发，无需另建 channel 实现。 */
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Xlvergilbaubles.MODID, CHANNEL_PATH),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    /** 包 id 自增游标；Forge 要求同一通道内 id 不重复且两侧完全一致。 */
    private static int nextMessageId;
    /** 幂等标记：{@link #register()} 只能真正执行一次（其它切片重复调用也无害）。 */
    private static boolean initialized;

    private XlvbNet() {
    }

    /**
     * 注册全部包。幂等；由主类构造器调用一次。
     *
     * <p>顺序即包 id：一旦发布过就不能再调整顺序，新增包只能追加到末尾并同步提升
     * {@link #PROTOCOL_VERSION}。</p>
     */
    public static synchronized void register() {
        if (initialized) {
            return;
        }
        initialized = true;

        // ---- S2C ----
        CHANNEL.registerMessage(nextMessageId++, SyncXlvbConfigS2CPacket.class,
                SyncXlvbConfigS2CPacket::encode, SyncXlvbConfigS2CPacket::decode,
                SyncXlvbConfigS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextMessageId++, SyncZhenWoBarrierS2CPacket.class,
                SyncZhenWoBarrierS2CPacket::encode, SyncZhenWoBarrierS2CPacket::decode,
                SyncZhenWoBarrierS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        // ---- C2S ----
        CHANNEL.registerMessage(nextMessageId++, ActivateZhenWoBarrierC2SPacket.class,
                ActivateZhenWoBarrierC2SPacket::encode, ActivateZhenWoBarrierC2SPacket::decode,
                ActivateZhenWoBarrierC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextMessageId++, EdenSeriesSkillC2SPacket.class,
                EdenSeriesSkillC2SPacket::encode, EdenSeriesSkillC2SPacket::decode,
                EdenSeriesSkillC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        // ---- 追加区：既有 id 一律不动，新包只能排在末尾（本包把 PROTOCOL_VERSION 提到了 2）----
        CHANNEL.registerMessage(nextMessageId++, SyncCurioLinksS2CPacket.class,
                SyncCurioLinksS2CPacket::encode, SyncCurioLinksS2CPacket::decode,
                SyncCurioLinksS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        // 成就/进化定义下发（本包把 PROTOCOL_VERSION 提到 3）
        CHANNEL.registerMessage(nextMessageId++, SyncAchievementDefinitionsS2CPacket.class,
                SyncAchievementDefinitionsS2CPacket::encode, SyncAchievementDefinitionsS2CPacket::decode,
                SyncAchievementDefinitionsS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        // 成就进度下发（本包把 PROTOCOL_VERSION 提到 4）：定义表只回答「条件是什么」，
        // 「现在计数到几」由这一包携带，tooltip 两者合一才能显示 x/y。
        CHANNEL.registerMessage(nextMessageId++, SyncAchievementProgressS2CPacket.class,
                SyncAchievementProgressS2CPacket::encode, SyncAchievementProgressS2CPacket::decode,
                SyncAchievementProgressS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        // 渡鸦蓄力清零（本包把 PROTOCOL_VERSION 提到 5）：无载荷，命中后让客户端 HUD 归零
        CHANNEL.registerMessage(nextMessageId++, ResetRavenChargeS2CPacket.class,
                ResetRavenChargeS2CPacket::encode, ResetRavenChargeS2CPacket::decode,
                ResetRavenChargeS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        // 探索高亮（本包把 PROTOCOL_VERSION 提到 6）：一个 C2S 意图 + 两个 S2C 目标表。
        // Lootr 与刷怪笼分成两包，因为刷怪笼段不依赖 Lootr（未装 Lootr 时它照样要有内容）。
        CHANNEL.registerMessage(nextMessageId++, ActivateHighlightC2SPacket.class,
                ActivateHighlightC2SPacket::encode, ActivateHighlightC2SPacket::decode,
                ActivateHighlightC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextMessageId++, SyncLootrHighlightsS2CPacket.class,
                SyncLootrHighlightsS2CPacket::encode, SyncLootrHighlightsS2CPacket::decode,
                SyncLootrHighlightsS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(nextMessageId++, SyncSpawnerHighlightsS2CPacket.class,
                SyncSpawnerHighlightsS2CPacket::encode, SyncSpawnerHighlightsS2CPacket::decode,
                SyncSpawnerHighlightsS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        Xlvergilbaubles.LOGGER.debug("Registered {} network packets on channel {}", nextMessageId, CHANNEL_PATH);
    }

    // ================================================================== S2C 发送

    /**
     * 把整份 TOML 文本发给单个玩家（配置同步的唯一出口）。
     *
     * <p>超长（&gt; {@link SyncXlvbConfigS2CPacket#MAX_TOML_LENGTH}）或空文本在这里就丢掉并
     * warning：宁可让客户端停留在旧视图，也不发一个必然触发解码异常、把玩家踢下线的包。</p>
     */
    public static void sendConfig(@Nullable ServerPlayer player, @Nullable String toml) {
        if (player == null) {
            return;
        }
        if (toml == null || toml.isBlank()) {
            Xlvergilbaubles.LOGGER.warn("Skip config sync to {}: empty TOML payload", player.getGameProfile().getName());
            return;
        }
        if (toml.length() > SyncXlvbConfigS2CPacket.MAX_TOML_LENGTH) {
            Xlvergilbaubles.LOGGER.warn(
                    "Skip config sync to {}: TOML payload {} chars exceeds limit {}",
                    player.getGameProfile().getName(), toml.length(), SyncXlvbConfigS2CPacket.MAX_TOML_LENGTH);
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SyncXlvbConfigS2CPacket(toml, SyncXlvbConfigS2CPacket.FORMAT_VERSION));
    }

    /**
     * 把整份「空白之键联动规则」JSON 发给单个玩家（服务端权威规则的唯一出口）。
     *
     * <p>空文本照样发：{@code {"links":[]}} 是合法载荷，而「服务端压根没装规则」必须让客户端
     * 能把旧快照覆盖成空表，否则 tooltip 会一直显示上一个世界/上一个服务端的内容。</p>
     */
    public static void sendLinks(@Nullable ServerPlayer player, @Nullable String json) {
        if (player == null) {
            return;
        }
        String payload = json == null || json.isBlank() ? "{\"links\":[]}" : json;
        if (payload.length() > SyncCurioLinksS2CPacket.MAX_JSON_LENGTH) {
            Xlvergilbaubles.LOGGER.warn(
                    "Skip blank-key link sync to {}: payload {} chars exceeds limit {}",
                    player.getGameProfile().getName(), payload.length(), SyncCurioLinksS2CPacket.MAX_JSON_LENGTH);
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SyncCurioLinksS2CPacket(payload, SyncCurioLinksS2CPacket.FORMAT_VERSION));
    }

    /**
     * 把整份「成就 / 进化定义」JSON 发给单个玩家（服务端权威定义表的唯一出口）。
     *
     * <p>未加载（{@code json == null}）时<b>不</b>发空包：客户端自己的快照/种子仍然可用，
     * 发一份空定义表会把 JEI 的进化路径清空，比不同步更糟。</p>
     */
    public static void sendAchievements(@Nullable ServerPlayer player, @Nullable String json) {
        if (player == null) {
            return;
        }
        if (json == null || json.isBlank()) {
            Xlvergilbaubles.LOGGER.warn("Skip achievement definition sync to {}: nothing loaded yet",
                    player.getGameProfile().getName());
            return;
        }
        if (json.length() > SyncAchievementDefinitionsS2CPacket.MAX_JSON_LENGTH) {
            Xlvergilbaubles.LOGGER.warn(
                    "Skip achievement definition sync to {}: payload {} chars exceeds limit {}",
                    player.getGameProfile().getName(), json.length(), SyncAchievementDefinitionsS2CPacket.MAX_JSON_LENGTH);
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SyncAchievementDefinitionsS2CPacket(json, SyncAchievementDefinitionsS2CPacket.FORMAT_VERSION));
    }

    /**
     * 把「成就进度快照」发给单个玩家（tooltip 显示 {@code 当前/目标} 的唯一数据源）。
     *
     * <p>空表也照样发：进度归零（{@code resetAll}、首次登录）必须让客户端把旧快照覆盖成 0，
     * 否则 tooltip 会显示上一个世界/上一次会话的计数。</p>
     */
    public static void sendAchievementProgress(@Nullable ServerPlayer player,
            @Nullable Map<String, Integer> progress,
            @Nullable Map<String, Integer> counters,
            @Nullable Map<String, Integer> stats,
            @Nullable List<String> biomes,
            @Nullable List<String> dimensions,
            @Nullable List<String> completed) {
        if (player == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SyncAchievementProgressS2CPacket(SyncAchievementProgressS2CPacket.FORMAT_VERSION,
                        progress, counters, stats, biomes, dimensions, completed));
    }

    /**
     * 向「正在追踪该佩戴者的人 + 佩戴者本人」广播结界状态。
     *
     * <p>用 {@code TRACKING_ENTITY_AND_SELF} 而不是只发给自己：结界是可见的世界特效，
     * 旁观者也要立刻看到/看到它消失，否则要等下一次状态变化才同步。</p>
     */
    public static void broadcastBarrier(ServerPlayer wearer, int remainingTicks, double radius) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> wearer),
                new SyncZhenWoBarrierS2CPacket(wearer.getId(), remainingTicks, encodeRadius(radius)));
    }

    /** 把某个佩戴者的结界状态只发给一个接收者（登录补发用，避免 O(n²) 广播）。 */
    public static void syncBarrierTo(ServerPlayer receiver, ServerPlayer wearer, int remainingTicks, double radius) {
        if (receiver == null || wearer == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> receiver),
                new SyncZhenWoBarrierS2CPacket(wearer.getId(), remainingTicks, encodeRadius(radius)));
    }

    /** 半径（格）→ 百分之一格的整数（VarInt 友好；0.01 格精度对渲染足够）。 */
    public static int encodeRadius(double radius) {
        double clamped = Math.max(0.0D, Math.min(radius, SyncZhenWoBarrierS2CPacket.MAX_RADIUS));
        return (int) Math.round(clamped * 100.0D);
    }

    /**
     * 通知客户端「蓄力已清零」（服务端 {@code AimChargeTracker#clear} 之后调用）。
     *
     * <p>只发给本人：蓄力是纯本地 HUD 状态，旁观者看不到别人的蓄力条。</p>
     */
    public static void sendResetRavenCharge(@Nullable ServerPlayer player) {
        if (player == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ResetRavenChargeS2CPacket());
    }

    /**
     * 下发「尚未开启的 Lootr 战利品」坐标表（箱子与矿车混在一起，客户端负责分色）。
     *
     * <p>空表照发：摘掉饰品、刚开完箱子、换维度都必须能把客户端的旧线框覆盖成空；
     * 未装 Lootr 时服务端也会走到这里（列表恒空），客户端因此不会残留上一次世界的数据。</p>
     */
    public static void sendLootrHighlights(@Nullable ServerPlayer player, @Nullable List<BlockPos> positions) {
        if (player == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SyncLootrHighlightsS2CPacket(positions));
    }

    /**
     * 下发刷怪笼坐标表。
     *
     * <p>与 Lootr 包分开的理由：刷怪笼段不依赖 Lootr，未装 Lootr 的整合包里它照样要有内容。</p>
     */
    public static void sendSpawnerHighlights(@Nullable ServerPlayer player, @Nullable List<BlockPos> positions) {
        if (player == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SyncSpawnerHighlightsS2CPacket(positions));
    }

    // ================================================================== C2S 发送

    /** 客户端按键：请求服务端执行探索高亮（服务端会复核变体佩戴与扫描半径）。 */
    public static void requestHighlight() {
        CHANNEL.sendToServer(new ActivateHighlightC2SPacket());
    }
    /** 客户端按键：请求服务端执行真我结界（服务端会复核佩戴与激活状态）。 */
    public static void requestZhenWoBarrier() {
        CHANNEL.sendToServer(new ActivateZhenWoBarrierC2SPacket());
    }

    /** 客户端按键：请求服务端执行伊甸系列光环（服务端会复核佩戴/枪械/冷却）。 */
    public static void requestEdenSkill() {
        CHANNEL.sendToServer(new EdenSeriesSkillC2SPacket());
    }
}
