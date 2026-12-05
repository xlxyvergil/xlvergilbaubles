package com.xlxyvergil.xlvergilbaubles.network;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * 本模组的全部网络载荷登记与发送出口。
 *
 * <p><b>1.21.1 迁移</b>：旧版 Forge 的「单通道 + 编号注册消息」模型已随版本移除，
 * NeoForge 改为「每个载荷自带 {@code Type} + {@code StreamCodec}，由一个注册事件统一登记」。
 * 因此本类不再持有通道对象：{@link #register} 是 mod 总线上的注册回调，
 * 所有发送都直接走 {@link PacketDistributor}。</p>
 *
 * <p>协议版本由常量 {@link #PROTOCOL_VERSION} 自管，通过
 * {@link RegisterPayloadHandlersEvent#registrar(String)} 声明；两端不一致时 NeoForge
 * 会在握手阶段直接拒连，因此包里不需要再带「通道版本」。包里携带的是
 * <b>载荷格式版本</b>（见 {@link SyncXlvbConfigS2CPacket#FORMAT_VERSION}），用于让客户端
 * 在新旧服务端混搭时丢弃看不懂的配置文本，而不是解析出半套值。</p>
 *
 * <p>方向划分：{@code S2C} 只有真我结界状态与整份 TOML 配置；{@code C2S} 只有
 * 「按下技能键」这类<b>意图</b>，真正的效果一律由服务端复核后执行（见
 * {@link ActivateZhenWoBarrierC2SPacket} / {@link EdenSeriesSkillC2SPacket}）。</p>
 */
public final class XlvbNet {

    /** 协议版本：任何载荷的字段增删都必须改这里，否则新旧端会解出错误字段。 */
    public static final String PROTOCOL_VERSION = "6";

    private XlvbNet() {
    }

    /**
     * 登记全部载荷（mod 总线 {@link RegisterPayloadHandlersEvent} 的回调，只调用一次）。
     *
     * <p>1.21.1 的载荷按 {@code Type} 匹配，不再有数字 id，因此旧版「追加只能排在末尾」
     * 的约束消失；但 {@link #PROTOCOL_VERSION} 的语义不变：改了载荷内容就要提高它。</p>
     */
    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        // ---- S2C ----
        registrar.playToClient(SyncXlvbConfigS2CPacket.TYPE,
                SyncXlvbConfigS2CPacket.STREAM_CODEC, SyncXlvbConfigS2CPacket::handle);
        registrar.playToClient(SyncZhenWoBarrierS2CPacket.TYPE,
                SyncZhenWoBarrierS2CPacket.STREAM_CODEC, SyncZhenWoBarrierS2CPacket::handle);
        registrar.playToClient(SyncCurioLinksS2CPacket.TYPE,
                SyncCurioLinksS2CPacket.STREAM_CODEC, SyncCurioLinksS2CPacket::handle);
        registrar.playToClient(SyncAchievementDefinitionsS2CPacket.TYPE,
                SyncAchievementDefinitionsS2CPacket.STREAM_CODEC, SyncAchievementDefinitionsS2CPacket::handle);
        registrar.playToClient(SyncAchievementProgressS2CPacket.TYPE,
                SyncAchievementProgressS2CPacket.STREAM_CODEC, SyncAchievementProgressS2CPacket::handle);
        registrar.playToClient(ResetRavenChargeS2CPacket.TYPE,
                ResetRavenChargeS2CPacket.STREAM_CODEC, ResetRavenChargeS2CPacket::handle);
        registrar.playToClient(SyncLootrHighlightsS2CPacket.TYPE,
                SyncLootrHighlightsS2CPacket.STREAM_CODEC, SyncLootrHighlightsS2CPacket::handle);
        registrar.playToClient(SyncSpawnerHighlightsS2CPacket.TYPE,
                SyncSpawnerHighlightsS2CPacket.STREAM_CODEC, SyncSpawnerHighlightsS2CPacket::handle);

        // ---- C2S ----
        registrar.playToServer(ActivateZhenWoBarrierC2SPacket.TYPE,
                ActivateZhenWoBarrierC2SPacket.STREAM_CODEC, ActivateZhenWoBarrierC2SPacket::handle);
        registrar.playToServer(EdenSeriesSkillC2SPacket.TYPE,
                EdenSeriesSkillC2SPacket.STREAM_CODEC, EdenSeriesSkillC2SPacket::handle);
        registrar.playToServer(ActivateHighlightC2SPacket.TYPE,
                ActivateHighlightC2SPacket.STREAM_CODEC, ActivateHighlightC2SPacket::handle);

        Xlvergilbaubles.LOGGER.debug("Registered {} network payloads (protocol {})",
                11, PROTOCOL_VERSION);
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
        PacketDistributor.sendToPlayer(player,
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
        PacketDistributor.sendToPlayer(player,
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
        PacketDistributor.sendToPlayer(player,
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
        PacketDistributor.sendToPlayer(player,
                new SyncAchievementProgressS2CPacket(SyncAchievementProgressS2CPacket.FORMAT_VERSION,
                        progress, counters, stats, biomes, dimensions, completed));
    }

    /**
     * 向「正在追踪该佩戴者的人 + 佩戴者本人」广播结界状态。
     *
     * <p>用「追踪实体含自身」而不是只发给自己：结界是可见的世界特效，
     * 旁观者也要立刻看到/看到它消失，否则要等下一次状态变化才同步。</p>
     */
    public static void broadcastBarrier(ServerPlayer wearer, int remainingTicks, double radius) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(wearer,
                new SyncZhenWoBarrierS2CPacket(wearer.getId(), remainingTicks, encodeRadius(radius)));
    }

    /** 把某个佩戴者的结界状态只发给一个接收者（登录补发用，避免 O(n²) 广播）。 */
    public static void syncBarrierTo(ServerPlayer receiver, ServerPlayer wearer, int remainingTicks, double radius) {
        if (receiver == null || wearer == null) {
            return;
        }
        PacketDistributor.sendToPlayer(receiver,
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
        PacketDistributor.sendToPlayer(player, new ResetRavenChargeS2CPacket());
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
        PacketDistributor.sendToPlayer(player, new SyncLootrHighlightsS2CPacket(positions));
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
        PacketDistributor.sendToPlayer(player, new SyncSpawnerHighlightsS2CPacket(positions));
    }

    // ================================================================== C2S 发送

    /** 客户端按键：请求服务端执行探索高亮（服务端会复核变体佩戴与扫描半径）。 */
    public static void requestHighlight() {
        PacketDistributor.sendToServer(new ActivateHighlightC2SPacket());
    }

    /** 客户端按键：请求服务端执行真我结界（服务端会复核佩戴与激活状态）。 */
    public static void requestZhenWoBarrier() {
        PacketDistributor.sendToServer(new ActivateZhenWoBarrierC2SPacket());
    }

    /** 客户端按键：请求服务端执行伊甸系列光环（服务端会复核佩戴/枪械/冷却）。 */
    public static void requestEdenSkill() {
        PacketDistributor.sendToServer(new EdenSeriesSkillC2SPacket());
    }
}
