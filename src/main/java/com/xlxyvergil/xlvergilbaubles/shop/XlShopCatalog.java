package com.xlxyvergil.xlvergilbaubles.shop;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.xlxyvergil.xlvlib.registry.LibRarities;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.items.RecordFragment;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * 泰辛商店目录（服务端权威）。
 *
 * <p><b>数据源是数据包</b>：{@code data/<ns>/recipe/shop/*.json}，每个文件一条商品
 * （{@link ShopEntryRecipe}）。条目随原版配方一起加载、一起同步客户端 ——
 * 客户端直接读自己那份配方表（见 {@link XlShopClientCatalog}），
 * 所以<b>没有自定义目录同步包</b>，界面与结算天然同源。与 TaczCurios 的口径一致。</p>
 *
 * <p><b>排序</b>：稀有度固定顺序（LibRarities.orderOf）→ 价格升序 → 物品注册名的 path 字典序 → 配方 id 兜底。数据包里不写排序号。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code RecipeManager#getAllRecipesFor} 返回
 * {@code List<RecipeHolder<ShopEntryRecipe>>} —— 配方 id 由 holder 提供（配方本体不再持有 id）；
 * 物品注册表查询换成 {@code BuiltInRegistries.ITEM}；服务器实例改用 NeoForge 的
 * {@link ServerLifecycleHooks}。</p>
 */
public final class XlShopCatalog {

    /** 目录条数上限：防止数据包异常时把整份清单撑爆。 */
    public static final int MAX_ENTRIES = 256;

    /** 服务端快照；{@code volatile} 保证 reload 线程与游戏线程的可见性。 */
    private static volatile List<XlShopEntry> snapshot = List.of();

    private XlShopCatalog() {
    }

    /** 服务端当前在售清单（只读快照）。空表时惰性重建一次。 */
    public static List<XlShopEntry> snapshot() {
        List<XlShopEntry> current = snapshot;
        if (current.isEmpty()) {
            rebuild();
            current = snapshot;
        }
        return current;
    }

    /** 按配方 id 查条目；查不到返回 {@code null}。购买请求就按这个找货。 */
    public static XlShopEntry byId(ResourceLocation id) {
        if (id == null) {
            return null;
        }
        for (XlShopEntry entry : snapshot()) {
            if (id.equals(entry.id())) {
                return entry;
            }
        }
        return null;
    }

    /** 重算目录；由 reload / datapack sync / 首次访问触发。 */
    public static void rebuild() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            // 世界还没起来：保留上一份快照（启动期由 ServerStartedEvent 负责第一次构建）。
            return;
        }
        List<XlShopEntry> built = entriesOf(server.getRecipeManager());
        snapshot = built;
        int charms = 0;
        int fragments = 0;
        for (XlShopEntry entry : built) {
            if (entry.host() instanceof RecordFragment) {
                fragments++;
            } else if (entry.host() == com.xlxyvergil.xlvergilbaubles.registry.XlItems.EVENT_RECORD.get()) {
                charms++;
            }
        }
        Xlvergilbaubles.LOGGER.info("Rebuilt Teshin shop catalog: {} entries ({} charms + {} record fragments)",
                built.size(), charms, fragments);
    }

    /**
     * 从配方表构建目录（服务端与客户端共用，保证两边顺序完全一致）。
     *
     * <p>用 path 而不是完整注册名比较物品：同 modid 的物品前缀一样，只比 path 才符合直觉。</p>
     *
     * @param manager 配方表；{@code null} 时返回空表
     */
    public static List<XlShopEntry> entriesOf(RecipeManager manager) {
        if (manager == null) {
            return List.of();
        }
        List<RecipeHolder<ShopEntryRecipe>> holders =
                new ArrayList<>(manager.getAllRecipesFor(XlShopRecipes.SHOP_TYPE.get()));
        holders.sort(ORDER);

        List<XlShopEntry> built = new ArrayList<>(holders.size());
        for (RecipeHolder<ShopEntryRecipe> holder : holders) {
            ShopEntryRecipe recipe = holder.value();
            Item host = recipe.item();
            if (host == null || host == Items.AIR || recipe.currency() == null || recipe.currency() == Items.AIR
                    || recipe.price() <= 0) {
                continue;
            }
            String key = recipe.variantId() == null ? "" : recipe.variantId();
            built.add(new XlShopEntry(holder.id(), host, key, recipe.currency(), recipe.price(), recipe.extraNbt()));
            if (built.size() >= MAX_ENTRIES) {
                break;
            }
        }
        return List.copyOf(built);
    }

    /**
     * 稀有度固定顺序 → 价格升序 → 物品 path 字典序 → 配方 id 兜底。
     *
     * <p>两端都走这一个比较器，客户端与服务端的列表顺序因此逐条相同；
     * 即便不同，购买请求带的也是配方 id 而不是下标，不会买错货。</p>
     */
    private static final Comparator<RecipeHolder<ShopEntryRecipe>> ORDER = (a, b) -> {
        int byRarity = Integer.compare(LibRarities.orderOf(a.value().stack()), LibRarities.orderOf(b.value().stack()));
        if (byRarity != 0) {
            return byRarity;
        }
        int byPrice = Integer.compare(a.value().price(), b.value().price());
        if (byPrice != 0) {
            return byPrice;
        }
        ResourceLocation keyA = BuiltInRegistries.ITEM.getKey(a.value().item());
        ResourceLocation keyB = BuiltInRegistries.ITEM.getKey(b.value().item());
        int byItem = (keyA == null ? "" : keyA.getPath()).compareTo(keyB == null ? "" : keyB.getPath());
        if (byItem != 0) {
            return byItem;
        }
        return a.id().compareTo(b.id());
    };
}
