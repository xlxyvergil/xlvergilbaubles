package com.xlxyvergil.xlvergilbaubles.util;

import net.minecraft.world.item.ItemStack;

/**
 * tooltip 读取配置值的统一入口。
 *
 * <p>服务端直接使用 {@code XlvbConfig} 的权威值；客户端优先读
 * {@code XlvbClientConfig} 中由 {@code SyncXlvbConfigS2CPacket} / {@code XlvbNetSync} 下发的
 * 服务端配置全文视图，尚未同步或路径缺失时回落本地 {@code XlvbConfig} 值。
 * 不新建缓存，每次显示都现读，因此配置重载后的下一次同步会立即反映到 tooltip。</p>
 */
public final class XlvbSyncedConfig {

    private XlvbSyncedConfig() {
    }

    /**
     * @param path           服务端 TOML 路径，例如 {@code "kalpas.imaginaryResistance"}
     * @param localFallback  本地 {@code XlvbConfig} 当前值（服务端与客户端未同步时使用）
     */
    public static double getDouble(String path, double localFallback) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            return ClientView.getDouble(path, localFallback);
        }
        return localFallback;
    }

    /**
     * tooltip 用：仅客户端且当前持有者主手武器确实安装了本神之键同物品同变体、并实际搭配同组逐火之蛾改装件时，
     * 返回武器 NBT 中实际安装的逐火件栈（权威来源，保留其自身 NBT）；服务端、独立物品栏或无实际配对件时返回空栈。
     * 绝不回退到配置默认值推算具体数值。
     */
    public static ItemStack resolveInstalledPairForTooltip(ItemStack tooltipStack, Class<?> flameMothType) {
        if (tooltipStack == null || tooltipStack.isEmpty() || flameMothType == null) {
            return ItemStack.EMPTY;
        }
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            return ClientView.resolveInstalledPair(tooltipStack, flameMothType);
        }
        return ItemStack.EMPTY;
    }

    private static final class ClientView {
        private ClientView() {
        }

        private static double getDouble(String path, double localFallback) {
            return com.xlxyvergil.xlvergilbaubles.client.XlvbClientConfig.getDouble(path, localFallback);
        }

        private static ItemStack resolveInstalledPair(ItemStack tooltipStack, Class<?> flameMothType) {
            return com.xlxyvergil.xlvergilbaubles.client.LibClientTooltip.resolveInstalledPair(
                    tooltipStack, flameMothType);
        }
    }
}
