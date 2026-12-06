package com.xlxyvergil.xlvergilbaubles.altar;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「拿到某件物品」类成就。
 *
 * <p>触发条件不是"完成了某个操作"，而是<b>玩家身上出现了这件物品</b>。所以不论物品是
 * 祭坛做的、别人交易给的、地上捡的、还是从箱子里翻出来的，只要 NBT 对得上就发。</p>
 *
 * <h3>为什么用事件而不是 tick 扫描</h3>
 * <p>背包里多出东西，能触发的事件一共五类，全都在这里接住：</p>
 * <table border="1">
 *   <tr><th>事件</th><th>覆盖场景</th></tr>
 *   <tr><td>{@code PlayerEvent.ItemPickupEvent}</td><td>地上捡起</td></tr>
 *   <tr><td>{@code PlayerEvent.ItemCraftedEvent}</td><td>工作台合成</td></tr>
 *   <tr><td>{@code PlayerEvent.ItemSmeltedEvent}</td><td>熔炉取出</td></tr>
 *   <tr><td>{@code PlayerContainerEvent.Close}</td><td>关闭容器 —— 从箱子/漏斗/别的模组界面拖进背包</td></tr>
 * </table>
 * <p>没有 tick 轮询：原版背包不是 {@code IItemHandler}，没有"内容变化"回调，但上面五个事件
 * 已经覆盖了所有玩家能主动把物品弄进背包的路径。</p>
 *
 * <h3>为什么不用原版 inventory_changed</h3>
 * <p>原版物品谓词的 NBT 判定走 {@code NbtPredicate} → {@code NbtUtils.compareNbt(want, have, true)}，
 * 那个 {@code true} 是 <b>Fuzzy 模式，先比键的数量</b>。饰品一绑定就多出
 * {@code IsBound} / {@code BoundPlayer} / {@code BoundPlayerName} 三个键，单键 NBT 立刻失效。
 * 这里复用 {@link ItemReq} 的<b>子集匹配</b>。</p>
 *
 * <h3>配置文件</h3>
 * <p>{@code config/xlvergilbaubles/item_achievements.json}，首次启动生成模板：</p>
 * <pre>
 * [
 *   {"advancement": "xlvergilbaubles:obtain_kalpas_t2",
 *    "item": "xlvergilbaubles:kalpas",
 *    "nbt": "{tcc_variant:\"huajie_zhiyan\"}"}
 * ]
 * </pre>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID)
public final class XlItemAchievements {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Map<UUID, List<ResourceLocation>> AWARDED = new ConcurrentHashMap<>();

    private static List<Entry> entries = List.of();
    private static boolean loaded = false;

    private XlItemAchievements() {
    }

    /** 一条「拿到什么就发什么」。 */
    public record Entry(ResourceLocation advancement, ItemReq requirement) {
    }

    // ------------------------------------------------------------------ 加载

    private static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve(Xlvergilbaubles.MODID).resolve("item_achievements.json");
    }

    public static void loadIfNeeded() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path path = configPath();
        if (!Files.exists(path)) {
            writeTemplate(path);
            entries = List.of();
            return;
        }
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement root = JsonParser.parseString(text);
            if (!root.isJsonArray()) {
                Xlvergilbaubles.LOGGER.warn("[XLVB] item_achievements.json 根节点必须是数组");
                entries = List.of();
                return;
            }
            JsonArray arr = root.getAsJsonArray();
            List<Entry> loadedEntries = new ArrayList<>();
            for (JsonElement element : arr) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject json = element.getAsJsonObject();
                String advId = json.get("advancement").getAsString();
                ResourceLocation adv = ResourceLocation.tryParse(advId);
                if (adv == null) {
                    Xlvergilbaubles.LOGGER.warn("[XLVB] 物品成就的 advancement 非法: {}", advId);
                    continue;
                }
                try {
                    loadedEntries.add(new Entry(adv, ItemReq.fromJson(json)));
                } catch (RuntimeException e) {
                    Xlvergilbaubles.LOGGER.warn("[XLVB] 物品成就条目解析失败: {}", e.getMessage());
                }
            }
            entries = List.copyOf(loadedEntries);
            Xlvergilbaubles.LOGGER.info("[XLVB] 物品成就：载入 {} 条", entries.size());
        } catch (IOException | RuntimeException e) {
            Xlvergilbaubles.LOGGER.error("[XLVB] 读取 item_achievements.json 失败", e);
            entries = List.of();
        }
    }

    private static void writeTemplate(Path path) {
        try {
            Files.createDirectories(path.getParent());
            JsonArray arr = new JsonArray();
            JsonObject sample = new JsonObject();
            sample.addProperty("advancement", "xlvergilbaubles:obtain_example");
            sample.addProperty("item", "minecraft:stone");
            sample.addProperty("nbt", "{tcc_variant:\"example\"}");
            arr.add(sample);
            Files.writeString(path, GSON.toJson(arr), StandardCharsets.UTF_8);
            Xlvergilbaubles.LOGGER.info("[XLVB] 已生成 item_achievements.json 模板: {}", path);
        } catch (IOException e) {
            Xlvergilbaubles.LOGGER.error("[XLVB] 无法生成 item_achievements.json 模板", e);
        }
    }

    // ------------------------------------------------------------------ 判定

    public static void onItemGained(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty() || entries.isEmpty()) {
            return;
        }
        for (Entry entry : entries) {
            if (entry.requirement().test(stack)) {
                award(player, entry.advancement());
            }
        }
    }

    /** 整包扫一遍。容器关闭、登录时调。 */
    public static void scan(ServerPlayer player) {
        if (entries.isEmpty()) {
            return;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            onItemGained(player, inv.getItem(i));
        }
        onItemGained(player, player.getOffhandItem());
    }

    private static void award(ServerPlayer player, ResourceLocation advancementId) {
        List<ResourceLocation> done = AWARDED.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
        if (done.contains(advancementId)) {
            return;
        }
        var advancement = player.server.getAdvancements().getAdvancement(advancementId);
        if (advancement == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB] 物品成就引用了不存在的进度: {}", advancementId);
            return;
        }
        if (!player.getAdvancements().getOrStartProgress(advancement).isDone()) {
            player.getAdvancements().award(advancement, "step_1");
            Xlvergilbaubles.LOGGER.debug("[XLVB] 物品成就达成: {} → {}",
                    player.getName().getString(), advancementId);
        }
        done.add(advancementId);
    }

    // ------------------------------------------------------------------ 事件

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        loaded = false;
        loadIfNeeded();
    }

    /** 地上捡起。 */
    @SubscribeEvent
    public static void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            loadIfNeeded();
            onItemGained(player, event.getStack());
        }
    }

    /** 工作台 / 合成表产出。 */
    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            loadIfNeeded();
            onItemGained(player, event.getCrafting());
        }
    }

    /** 熔炉取出。 */
    @SubscribeEvent
    public static void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            loadIfNeeded();
            onItemGained(player, event.getSmelting());
        }
    }

    /**
     * 关闭容器。
     *
     * <p>这是"从箱子里拖进背包"唯一能接住的地方 —— 拖拽过程没有事件，
     * 但 GUI 关闭时背包已经定型了，扫一遍就能发现新东西。</p>
     */
    @SubscribeEvent
    public static void onContainerClose(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            loadIfNeeded();
            scan(player);
        }
    }

    // 登录不补扫：成就只在"物品进背包的那一刻"发。登录时背包里已经有的东西，
    // 要么当初进包时发过了，要么根本不是通过游戏行为拿到的 —— 补扫等于给漏洞。
}
