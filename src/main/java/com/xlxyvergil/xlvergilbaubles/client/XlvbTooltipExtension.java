package com.xlxyvergil.xlvergilbaubles.client;

import com.xlxyvergil.tcclib.client.LibClientTooltip;
import com.xlxyvergil.tcclib.client.TooltipBuilder;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import com.xlxyvergil.xlvergilbaubles.util.ItemVariantKey;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 挂在 tcclib tooltip 扩展点上的「服务端同步数值」行。
 *
 * <p>物品自己的 tooltip（{@code items/} 下各类的 {@code appendHoverText}）读的是本地
 * {@code XlvbConfig}，在多人服务器上那可能是玩家自己的旧配置。本扩展额外追加一行，
 * 数值一律取自 {@link XlvbClientConfig}（= 服务端下发的 TOML），从而做到「双端同源」：
 * 玩家看到的半径/持续时间/冷却就是服务端真正在跑的值。</p>
 *
 * <p>注册入口是 {@link LibClientTooltip#registerExtension}; tcclib 的
 * {@code CurioTooltipHandler} 会在每个本库饰品的 tooltip 末尾回调这里，
 * 单个扩展抛异常只记日志，不会让整个 tooltip 消失。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class XlvbTooltipExtension implements LibClientTooltip.TooltipExtension {

    /** 已注册标记：{@code registerExtension} 本身幂等，这里再加一层避免持有两个实例。 */
    private static boolean registered;

    private XlvbTooltipExtension() {
    }

    /** 由 {@code XlClientInit} 在客户端初始化阶段调用一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        LibClientTooltip.registerExtension(new XlvbTooltipExtension());
    }

    @Override
    public void append(ItemStack stack, TooltipBuilder builder) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (stack.getItem() instanceof ZhenWo) {
            appendZhenWo(builder);
        } else if (stack.getItem() instanceof Eden) {
            appendEden(stack, builder);
        }
    }

    // ============================================================== 具体条目

    private static void appendZhenWo(TooltipBuilder builder) {
        double radius = synced("zhen_wo.barrierRadius", XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get());
        int duration = syncedInt("zhen_wo.barrierDurationSeconds", XlvbConfig.ZHEN_WO_BARRIER_DURATION_SECONDS.get());
        double factor = synced("zhen_wo.damageTakenFactor", XlvbConfig.ZHEN_WO_DAMAGE_TAKEN_FACTOR.get());
        builder.blank();
        // ZHEN_WO_DAMAGE_TAKEN_FACTOR 名字叫"承伤"、实际语义是**减伤比例**：
        // retainFactor = 1 - factor = 0.2 表示只承受 20% 伤害，也就是减伤 80%。
        // 所以"减伤百分比"直接是 factor*100（与物品自带的 damage_reduction 行同一算法）。
        builder.line(Component.translatable("tooltip.xlvergilbaubles.zhen_wo.sync_line",
                prefixText(), radius, duration, factor * 100.0D)
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void appendEden(ItemStack stack, TooltipBuilder builder) {
        String table = edenTable(stack);
        double range = synced(table + ".auraRange", XlvbConfig.EDEN_AURA_RANGE.get());
        int duration = syncedInt(table + ".buffDurationSeconds", XlvbConfig.EDEN_BUFF_DURATION_SECONDS.get());
        builder.blank();
        // 冷却秒数不进 tooltip：它是按键节奏参数，不是玩家读 tooltip 时会用到的信息
        builder.line(Component.translatable("tooltip.xlvergilbaubles.eden.sync_line",
                prefixText(), range, duration).withStyle(ChatFormatting.DARK_GRAY));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.eden.immunity_suffocation")
                .withStyle(ChatFormatting.GRAY));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.eden.immunity_drowning")
                .withStyle(ChatFormatting.GRAY));
        builder.line(Component.translatable("tooltip.xlvergilbaubles.eden.immunity_cramming")
                .withStyle(ChatFormatting.GRAY));
    }

    // ============================================================== 内部工具

    /** 已同步则标「服务端同步」，未同步标「本地默认」——前缀文本走语言文件，en_us 玩家不会看到中文。 */
    private static String prefixText() {
        return Component.translatable(XlvbClientConfig.isSynced()
                ? "tooltip.xlvergilbaubles.sync.prefix"
                : "tooltip.xlvergilbaubles.sync.prefix_local").getString();
    }

    private static double synced(String path, double fallback) {
        return XlvbClientConfig.getDouble(path, fallback);
    }

    private static int syncedInt(String path, int fallback) {
        return XlvbClientConfig.getInt(path, fallback);
    }

    /**
     * 三档共用 {@link Eden} 类，靠变体 id 决定读哪张 TOML 表
     * （{@code eden} / {@code cuiyao_zhi_ge} / {@code huangjin}，与 XlvbConfig 的表名一一对应）。
     *
     * <p><b>修复（2026-12）</b>：旧版本直接拿 NBT 里的<b>裸值</b>比 {@code "cuiyao_zhi_ge"}，但变体 NBT
     * 存的是全 id（{@code xlvergilbaubles:cuiyao_zhi_ge}），于是三条字符串比较恒为 {@code false}，
     * 三档永远读 {@code eden} 表。现在统一走 {@link ItemVariantKey#of}（变体 id → 物品注册名回落，
     * 裸路径自动补本模组命名空间），比较前再取一次路径段，两种写法（裸值 / 全 id）都能命中。</p>
     */
    private static String edenTable(ItemStack stack) {
        String id = ItemVariantKey.of(stack);
        if (id == null) {
            return "eden";
        }
        int colon = id.indexOf(':');
        String path = colon >= 0 ? id.substring(colon + 1) : id;
        if ("cuiyao_zhi_ge".equals(path)) {
            return "cuiyao_zhi_ge";
        }
        if ("huangjin".equals(path)) {
            return "huangjin";
        }
        return "eden";
    }
}
