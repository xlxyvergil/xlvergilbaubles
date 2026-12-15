package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.shop.XlShopEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * 本模组唯一的网络通道：{@code xlvergilbaubles:main}。
 *
 * <p>协议版本由常量 {@link #PROTOCOL_VERSION} 自管，两端不同时 Forge 会在握手阶段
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

    /**
     * 通道协议版本：任何包的字段增删都必须改这里，否则新旧端会解出错误字段。
     * 10：ItemReq 网络格式加了标签标志位；11：AltarRecipe 帧尾追加 copy_target 动态标志
     * （祭坛配方随原版 RecipeManager 同步，两轮都只升版本号、不兼容旧端）。
     * 12：新增 SyncRecordFragmentsS2CPacket（残片表服务端→客户端同步）。
     */
    public static final String PROTOCOL_VERSION = "12";

    /** 通道名（{@code xlvergilbaubles:main}）。 */
    private static final String CHANNEL_PATH = "main";

    /** 与 tcclib 同一种写法：SimpleChannel 自带事件驱动收发，无需另建 channel 实现。 */
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Xlvergilbaubles.MODID, CHANNEL_PATH),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    /** 包 id 自增游标；Forge 要求同一通道内 id 不重复且两侧相同。 */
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

        // 成就/进化定义下发（旧 id 5）与成就进度下发（旧 id 6）随成就链在 S5 整链删除。
        // id 5/6 永久空出、不得复用：后续所有包（从下面的 ResetRavenCharge 起）的 id 必须保持
        // 必须与已发布版本相同，否则旧客户端会按错位的 id 解包。
        nextMessageId += 2;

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
        // 祭坛配方的 nbt_min 改了 ItemReq 的网络格式（本包把 PROTOCOL_VERSION 提到 7）。
        // 旧客户端连新服务端会在配方同步阶段读到错位的字节，所以只升版本号、不兼容旧端。
        CHANNEL.registerMessage(nextMessageId++, SyncSpawnerHighlightsS2CPacket.class,
                SyncSpawnerHighlightsS2CPacket::encode, SyncSpawnerHighlightsS2CPacket::decode,
                SyncSpawnerHighlightsS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        // 泰辛商店（追加 id 11/12）：C2S 只传「商品配方 id + 件数」，价格、货币与货品
        // 一律由服务端按 id 重查；S2C 只回结果码。
        CHANNEL.registerMessage(nextMessageId++, ShopBuyC2SPacket.class,
                ShopBuyC2SPacket::encode, ShopBuyC2SPacket::decode,
                ShopBuyC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(nextMessageId++, ShopResultS2CPacket.class,
                ShopResultS2CPacket::encode, ShopResultS2CPacket::decode,
                ShopResultS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        // 商店目录不再单独下发：条目本身就是原版配方，随 RecipeManager 自动同步到客户端
        // （与 TaczCurios 同口径）。原先的 SyncShopCatalogS2CPacket 已删除。

        // 伊甸·矿物牵引（追加 id 14，本包把 PROTOCOL_VERSION 提到 9）：空载荷 C2S 意图，
        // 服务端复核佩戴/冷却后搬运矿石。
        CHANNEL.registerMessage(nextMessageId++, EdenMineralC2SPacket.class,
                EdenMineralC2SPacket::encode, EdenMineralC2SPacket::decode,
                EdenMineralC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));

        // ItemReq 支持标签匹配后，配方网络格式首位多了标签标志位（PROTOCOL_VERSION 提到 10）；
        // copy_target 动态产物又在 AltarRecipe 帧尾追加了动态标志（本次提到 11）。
        // 祭坛配方随原版 RecipeManager 同步，旧客户端会按旧格式解出错位字节，
        // 所以只升版本号、不兼容旧端 —— 与 nbt_min 提到 7 时同一先例。

        // 记录残片表同步（追加 id，PROTOCOL_VERSION 提到 12）：客户端 AddReloadListenerEvent
        // 不触发，残片表必须靠本包从服务端补齐，否则创造页无残片、getName 显示通用名。
        CHANNEL.registerMessage(nextMessageId++, SyncRecordFragmentsS2CPacket.class,
                SyncRecordFragmentsS2CPacket::encode, SyncRecordFragmentsS2CPacket::decode,
                SyncRecordFragmentsS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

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
     * 把整份「记录残片表」JSON 发给单个玩家（客户端残片名字/创造页的唯一数据来源）。
     *
     * <p>空表照发：{@code {"fragments":[]}} 是合法载荷，让客户端把旧快照覆盖成空。</p>
     */
    public static void sendFragments(@Nullable ServerPlayer player, @Nullable String json) {
        if (player == null) {
            return;
        }
        String payload = json == null || json.isBlank() ? "{\"fragments\":[]}" : json;
        if (payload.length() > SyncRecordFragmentsS2CPacket.MAX_JSON_LENGTH) {
            Xlvergilbaubles.LOGGER.warn(
                    "Skip record fragment sync to {}: payload {} chars exceeds limit {}",
                    player.getGameProfile().getName(), payload.length(), SyncRecordFragmentsS2CPacket.MAX_JSON_LENGTH);
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SyncRecordFragmentsS2CPacket(payload, SyncRecordFragmentsS2CPacket.FORMAT_VERSION));
    }

    // ================================================================== 复位包（客户端 → 服务端）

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

    /** 客户端按键：请求服务端执行伊甸·矿物牵引（服务端会复核佩戴/冷却）。 */
    public static void requestEdenMineral() {
        CHANNEL.sendToServer(new EdenMineralC2SPacket());
    }

    /** 客户端点击商品：按商品配方 id 请求购买 {@code count} 件。 */
    public static void requestShopBuy(net.minecraft.resources.ResourceLocation entryId, int count) {
        CHANNEL.sendToServer(new ShopBuyC2SPacket(List.of(new ShopBuyC2SPacket.Line(entryId, count))));
    }

    /**
     * 客户端下单：整张购物车一次发出。
     *
     * <p>一行一个商品配方 id，同 id 由服务端合并；空列表不发 —— 服务端对空单只会回
     * {@code CODE_INVALID}，没必要浪费一趟往返。</p>
     */
    public static void sendShopBuy(@Nullable List<ShopBuyC2SPacket.Line> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        CHANNEL.sendToServer(new ShopBuyC2SPacket(List.copyOf(lines)));
    }

    /** 下单回执：成功与否 + 失败码（余额由客户端按自己背包现数，不随包传）。 */
    public static void sendShopResult(@Nullable ServerPlayer player, boolean success, int code) {
        if (player == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new ShopResultS2CPacket(success, code));
    }
}
