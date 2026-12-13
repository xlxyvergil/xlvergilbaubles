package com.xlxyvergil.xlvergilbaubles.shop;

import java.util.List;
import java.util.Optional;

import net.minecraft.client.Minecraft;

/**
 * 客户端目录。
 *
 * <p><b>不再收同步包</b>：商店条目本身就是原版配方（{@code recipe/shop/*.json}），
 * 登录/换维度时由 {@code RecipeManager} 自动同步到客户端，所以直接读<b>本端配方表</b>即可。
 * 与 TaczCurios 同口径，界面与服务端永远同一份数据。</p>
 *
 * <p>按配方表实例做一次缓存：配方表换掉（进新世界 / {@code /reload}）才重算，
 * 避免每帧重建整份目录。</p>
 *
 * <p>本类引用 {@link Minecraft}，因此<b>只允许在物理客户端加载</b>：服务端结算读的是
 * {@link XlShopCatalog#snapshot()}，不经过这里。</p>
 */
public final class XlShopClientCatalog {

    /** 上次构建用的配方表实例；变了就重建。 */
    private static Object cachedManager;

    /** 与配方表同生命周期；构建后不可变。 */
    private static volatile List<XlShopEntry> entries = List.of();

    private XlShopClientCatalog() {
    }

    /** 当前客户端目录（世界未加载时为空表）。 */
    public static List<XlShopEntry> entries() {
        Minecraft minecraft = Minecraft.getInstance();
        var manager = minecraft.level == null ? null : minecraft.level.getRecipeManager();
        if (manager != cachedManager) {
            cachedManager = manager;
            entries = XlShopCatalog.entriesOf(manager);
        }
        return entries;
    }

    /** 清空缓存（断线/退服）。 */
    public static void clear() {
        cachedManager = null;
        entries = List.of();
    }

    public static int size() {
        return entries().size();
    }

    public static Optional<XlShopEntry> get(int index) {
        List<XlShopEntry> current = entries();
        return index >= 0 && index < current.size() ? Optional.of(current.get(index)) : Optional.empty();
    }
}
