package com.xlxyvergil.xlvergilbaubles.altar;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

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
 * <p>触发条件是<b>玩家身上出现了这件物品</b>，不看出处：祭坛做的、交易给的、地上捡的、
 * 箱子里翻出来的，只要 NBT 对得上就发。</p>
 *
 * <h3>为什么用事件而不是 tick 扫描</h3>
 * <p>原版背包不是 {@code IItemHandler}，没有内容变化回调；把物品弄进背包的入口共四类，
 * 全都在这里接住：</p>
 * <ul>
 *   <li>{@code PlayerEvent.ItemPickupEvent} —— 地上捡起；</li>
 *   <li>{@code PlayerEvent.ItemCraftedEvent} —— 工作台合成；</li>
 *   <li>{@code PlayerEvent.ItemSmeltedEvent} —— 熔炉取出；</li>
 *   <li>{@code PlayerContainerEvent.Close} —— 关闭容器，覆盖从箱子/漏斗/别的模组界面拖进背包。</li>
 * </ul>
 *
 * <h3>为什么不用原版 inventory_changed</h3>
 * <p>原版物品谓词的 NBT 判定走 {@code NbtPredicate} → {@code NbtUtils.compareNbt(want, have, true)}，
 * 那个 {@code true} 是 <b>Fuzzy 模式，先比键的数量</b>。改装件一绑定就多出
 * {@code IsBound} / {@code BoundPlayer} / {@code BoundPlayerName} 三个键，单键 NBT 立刻失效。
 * 这里复用 {@link ItemReq} 的<b>子集匹配</b>。</p>
 *
 * <h3>配置文件</h3>
 * <p>{@code config/xlvergilbaubles/item_achievements.json}，首次启动生成模板：</p>
 * <pre>
 * [
 *   {"advancement": "xlvergilbaubles:obtain_kalpas_t2",
 *    "item": "xlvergilbaubles:kalpas",
 *    "nbt": "{xlvlib_variant:\"huajie_zhiyan\"}"}
 * ]
 * </pre>
 *
 * <p><b>1.21.1 迁移点</b>：本类<b>不再</b>用 {@code @Mod.EventBusSubscriber}（本工程的事件接线
 * 只有一个入口 {@code XlvbEvents#register}），改由 {@code gameBus.register(XlItemAchievements.class)}
 * 挂载；事件包名换成 NeoForge 的 {@code net.neoforged.neoforge.event.*}；
 * {@code FMLPaths.CONFIGDIR} 在 1.21.1 仍在（{@code net.neoforged.fml.loading}）。
 * 数据源侧（谁在什么时刻把 {@code advancement} 发下去）不变：它发的就是
 * {@link AltarRecipe#advancementMet} 那道进阶门所查的同一个进度。</p>
 */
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
            sample.addProperty("nbt", "{xlvlib_variant:\"example\"}");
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
        AdvancementHolder advancement = player.server.getAdvancements().get(advancementId);
        if (advancement == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB] 物品成就引用了不存在的进度: {}", advancementId);
            return;
        }
        if (grant(player, advancement) > 0) {
            Xlvergilbaubles.LOGGER.debug("[XLVB] 物品成就达成: {} → {}",
                    player.getName().getString(), advancementId);
        }
        done.add(advancementId);
    }

    /**
     * 把这个进度的<b>全部</b> criterion 逐个点亮。
     *
     * <p>criterion 名由 JSON 决定，不是常量：原版物品类成就惯用 {@code has_item}，
     * 但根节点用的是 {@code tick}，将来也可能出现别的名字。名字对不上时
     * {@code AdvancementProgress.grantProgress} 只是返回 {@code false}，不抛异常
     * —— 写死名字就会变成"成就永远不亮且没有任何日志"的静默故障。
     * 这里直接读服务端已解析好的 {@code AdvancementHolder.value().criteria()}。</p>
     *
     * <p>已完成直接跳过，避免重复触发奖励。</p>
     *
     * @return 本次真正点亮了几条 criterion，0 表示原本已完成
     */
    private static int grant(ServerPlayer player, AdvancementHolder advancement) {
        var advancements = player.getAdvancements();
        if (advancements.getOrStartProgress(advancement).isDone()) {
            return 0;
        }
        int granted = 0;
        for (String criterion : advancement.value().criteria().keySet()) {
            if (advancements.award(advancement, criterion)) {
                granted++;
            }
        }
        return granted;
    }

    // ------------------------------------------------------------------ 事件

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        loaded = false;
        loadIfNeeded();
    }

    /**
     * 地上捡起。
     *
     * <p>1.21.1：{@code PlayerEvent.ItemPickupEvent} 已删除，改听
     * {@link ItemEntityPickupEvent.Post}（只在真正进了背包之后触发，比 Pre 更贴合语义）。</p>
     */
    @SubscribeEvent
    public static void onItemPickup(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer() instanceof ServerPlayer player) {
            loadIfNeeded();
            onItemGained(player, event.getItemEntity().getItem());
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
