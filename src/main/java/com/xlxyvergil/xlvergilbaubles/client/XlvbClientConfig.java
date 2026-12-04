package com.xlxyvergil.xlvergilbaubles.client;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.network.SyncXlvbConfigS2CPacket;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.io.StringReader;

/**
 * 客户端侧的<b>只读配置视图</b>：服务端下发的整份 TOML，在这里解析成功后才对外提供数值。
 *
 * <p>为什么不用写盘 + 本地 {@code ForgeConfigSpec} 那套：那会把服务端的配置覆盖到本地
 * 玩家自己的文件上，玩家每次进不同服务器都会丢自己的设置。这里只保留一份内存快照，
 * 断线即清空（{@link #clear()}），本地文件一个字节都不动。</p>
 *
 * <p>三条硬约束：</p>
 * <ul>
 *   <li><b>解析失败保留旧值</b>：新载荷解析不出来时继续用上一份成功快照，绝不把半套值暴露出去；</li>
 *   <li><b>绝不抛</b>：所有对外读取都用 {@code fallback} 兜底，tooltip 渲染路径上不会有异常逃逸；</li>
 *   <li><b>版本不符直接丢</b>：载荷格式版本与本端不一致时保留旧值并 warning 一次 —— 混搭版本时
 *       显示过期数字远好于显示错位字段。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class XlvbClientConfig {

    /** 当前生效的只读视图；未同步时为 null（调用方应回落到本模组的本地默认值）。 */
    private static volatile CommentedConfig view;
    /** 原始 TOML 文本（留给需要原样展示/调试的调用方）。 */
    private static volatile String rawToml = "";
    /** 是否已经收到过一次有效的服务端配置。 */
    private static volatile boolean synced;

    /** 同一个错误只 warning 一次，避免每 tick 刷屏。 */
    private static boolean warnedFormatMismatch;
    private static boolean warnedParseFailure;

    private XlvbClientConfig() {
    }

    // ============================================================== 生命周期

    /**
     * 落地一份服务端下发的整份 TOML（由 {@code SyncXlvbConfigS2CPacket} 调用）。
     *
     * @param toml          服务端配置全文
     * @param formatVersion 载荷格式版本（必须等于 {@link SyncXlvbConfigS2CPacket#FORMAT_VERSION}）
     */
    public static void applySynced(String toml, int formatVersion) {
        if (formatVersion != SyncXlvbConfigS2CPacket.FORMAT_VERSION) {
            if (!warnedFormatMismatch) {
                warnedFormatMismatch = true;
                Xlvergilbaubles.LOGGER.warn(
                        "Config sync payload format {} != local {}; keeping previous values (update the mod on both sides)",
                        formatVersion, SyncXlvbConfigS2CPacket.FORMAT_VERSION);
            }
            return;
        }
        if (toml == null || toml.isBlank()) {
            return;
        }
        CommentedConfig parsed;
        try {
            parsed = new TomlParser().parse(new StringReader(toml));
        } catch (RuntimeException e) {
            // 解析失败：保留旧快照
            if (!warnedParseFailure) {
                warnedParseFailure = true;
                Xlvergilbaubles.LOGGER.warn("Failed to parse synced TOML config ({} chars); keeping previous values", toml.length(), e);
            }
            return;
        }
        if (parsed == null) {
            return;
        }
        view = parsed;
        rawToml = toml;
        synced = true;
        warnedParseFailure = false;
        Xlvergilbaubles.LOGGER.debug("Applied synced TOML config ({} chars)", toml.length());
    }

    /** 断开连接时清空：回到「未同步」，让调用方回落到本地默认值。 */
    public static void clear() {
        view = null;
        rawToml = "";
        synced = false;
        warnedFormatMismatch = false;
        warnedParseFailure = false;
    }

    /** 是否已收到过服务端的配置。 */
    public static boolean isSynced() {
        return synced && view != null;
    }

    /** 服务端下发的原始 TOML 文本（未同步时为空串）。 */
    public static String rawToml() {
        return rawToml;
    }

    // ============================================================== 只读取值

    /**
     * 读一个浮点值，路径形如 {@code "zhen_wo.barrierRadius"}（TOML 表名 + 键名）。
     *
     * <p>night-config 的 {@code UnmodifiableConfig} 没有 getDouble，这里统一走
     * {@code get(Object)} 后按 {@link Number} 转换；路径不存在、类型不符一律回落 fallback。</p>
     */
    public static double getDouble(String path, double fallback) {
        Object raw = rawValue(path);
        return raw instanceof Number number ? number.doubleValue() : fallback;
    }

    /** 读一个整数值，语义同 {@link #getDouble}。 */
    public static int getInt(String path, int fallback) {
        Object raw = rawValue(path);
        return raw instanceof Number number ? number.intValue() : fallback;
    }

    /** 读一个字符串值，缺失或类型不符返回 null。 */
    @Nullable
    public static String getString(String path) {
        Object raw = rawValue(path);
        return raw instanceof String text ? text : null;
    }

    /** 该路径在服务端配置里是否存在。 */
    public static boolean has(String path) {
        CommentedConfig current = view;
        if (current == null || path == null) {
            return false;
        }
        try {
            return current.contains(path);
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Nullable
    private static Object rawValue(String path) {
        CommentedConfig current = view;
        if (current == null || path == null) {
            return null;
        }
        try {
            return current.get(path);
        } catch (RuntimeException e) {
            // 路径穿过非表节点时会抛 ConfigException，等价于「没这个键」
            return null;
        }
    }
}
