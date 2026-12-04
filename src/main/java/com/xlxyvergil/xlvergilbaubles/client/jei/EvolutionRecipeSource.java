package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 进化路径展示条目的数据源：从 <b>classpath</b> 直读 {@code data/xlvergilbaubles/achievements/evolves.json}，
 * 逐条解析成 {@link EvolutionRecipe}。
 *
 * <p><b>为什么读 classpath 而不是 {@code XlDefinitionReloadListener} 的内存数据：</b>玩家连服务器时
 * 客户端不会触发 {@code AddReloadListenerEvent}，evolves.json 只存在于服务端的 reload listener 里；
 * 客户端能稳定拿到的只有 jar 内资源。这与本工程崩坏结晶类别读 tag JSON 是同一套取舍。</p>
 *
 * <p><b>变体 id → 宿主物品：</b>evolves.json 写的是变体 id（{@code xlvergilbaubles:xiora}），
 * 而 {@link VariantStacks#of(Item, String)} 要宿主 {@link Item}。本工程没有「变体 id → 宿主」的静态表
 * （{@code XlItems} 只按系列列宿主，{@code XlCreativeTab} 的两两映射是私有的创造页数据），
 * 唯一的权威来源是数据包里的变体定义本身：{@link VariantDefinition#icon()} 就是宿主物品 id。
 * 客户端覆盖层（服务端下发）由 {@link VariantDatapackSource#get(String)} 优先命中，所以联机时也成立。
 * 与 {@code XlEvolutionExecutor#variantStack} 同一口径，只是这里把逐条日志汇总成一条，避免首帧
 * 变体还没同步时刷屏。</p>
 *
 * <p><b>线程：</b>只在 JEI 的 {@code registerRecipes} 与渲染线程量宽度时被调用，二者都在客户端主线程。</p>
 */
public final class EvolutionRecipeSource {

    /** 进化链数据在 jar 内的路径（与服务端 reload listener 读的是同一个文件）。 */
    public static final String EVOLVES_PATH = "data/xlvergilbaubles/achievements/evolves.json";

    /** 成就 id 列表只依赖 jar 内资源，解析一次即可复用。 */
    @Nullable
    private static volatile List<String> cachedAchievementIds;

    private EvolutionRecipeSource() {
    }

    /**
     * 生成全部展示条目：每条主链一条（带成就 id），每条 {@code linked} 联动一条（无成就 id）。
     *
     * <p>每次调用都重新解析：JEI 在资源重载后会再次进 {@code registerRecipes}，而变体定义可能到
     * 首帧之后才同步到位，缓存会把「首帧为空」永久固化。</p>
     *
     * @return 不可变列表；数据文件读不到时为空表（不是 {@code null}）
     */
    public static List<EvolutionRecipe> build() {
        JsonObject root = readRoot();
        if (root == null) {
            return List.of();
        }
        JsonElement evolvesElement = root.get("evolves");
        if (evolvesElement == null || !evolvesElement.isJsonArray()) {
            Xlvergilbaubles.LOGGER.warn("JEI：进化数据 {} 缺少 evolves 数组", EVOLVES_PATH);
            return List.of();
        }

        List<EvolutionRecipe> recipes = new ArrayList<>();
        List<String> unresolved = new ArrayList<>();
        for (JsonElement element : evolvesElement.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject chain = element.getAsJsonObject();
            String sourceId = string(chain, "from");
            addIfResolved(recipes, unresolved, sourceId, string(chain, "to"), string(chain, "achievement"));

            // 联动链：JSON 里的来源是 linked[].item（不是主链的 from），且没有独立成就
            JsonElement linkedElement = chain.get("linked");
            if (linkedElement == null || !linkedElement.isJsonArray()) {
                continue;
            }
            for (JsonElement linkElement : linkedElement.getAsJsonArray()) {
                if (!linkElement.isJsonObject()) {
                    continue;
                }
                JsonObject link = linkElement.getAsJsonObject();
                String linkedSourceId = string(link, "item");
                addIfResolved(recipes, unresolved,
                        linkedSourceId == null ? sourceId : linkedSourceId,
                        string(link, "to"), null);
            }
        }

        if (!unresolved.isEmpty()) {
            // 汇总一条：变体定义没同步时这里可能有几十条，逐条 warn 会把日志刷满
            int shown = Math.min(unresolved.size(), 8);
            String suffix = unresolved.size() > shown ? "…" : "";
            Xlvergilbaubles.LOGGER.warn("JEI：进化路径有 {} 条变体栈解析失败（客户端变体定义未同步？），已跳过：{}{}",
                    unresolved.size(), unresolved.subList(0, shown), suffix);
        }
        // 一条 info 便于在客户端日志里确认本类别真的产出了条目（JEI 视觉无法自动化验证）
        Xlvergilbaubles.LOGGER.info("JEI：进化路径已生成 {} 条展示配方", recipes.size());
        return List.copyOf(recipes);
    }

    /**
     * 数据文件里出现的全部成就 id（36 条主链各一个，顺序即文件顺序）。
     *
     * <p>类别宽度要靠它量出最宽的「成就：<名称>」行，所以与 {@link #build()} 分开提供。</p>
     *
     * @return 不可变列表；数据文件读不到时为空表
     */
    public static List<String> achievementIds() {
        List<String> cached = cachedAchievementIds;
        if (cached != null) {
            return cached;
        }
        JsonObject root = readRoot();
        List<String> ids = new ArrayList<>();
        if (root != null) {
            JsonElement evolvesElement = root.get("evolves");
            if (evolvesElement != null && evolvesElement.isJsonArray()) {
                for (JsonElement element : evolvesElement.getAsJsonArray()) {
                    if (!element.isJsonObject()) {
                        continue;
                    }
                    String id = string(element.getAsJsonObject(), "achievement");
                    if (id != null && !id.isEmpty()) {
                        ids.add(id);
                    }
                }
            }
        }
        List<String> frozen = List.copyOf(ids);
        cachedAchievementIds = frozen;
        return frozen;
    }

    // ------------------------------------------------------------------ 内部

    /**
     * 变体 id → 带 NBT 的物品栈。
     *
     * @return 宿主物品未注册 / 变体定义缺失 / NBT 回读失败时返回 {@link ItemStack#EMPTY}
     */
    private static ItemStack stackOf(@Nullable String variantId) {
        if (variantId == null || variantId.isEmpty()) {
            return ItemStack.EMPTY;
        }
        VariantDefinition definition = VariantDatapackSource.get(variantId);
        if (definition == null || definition.icon() == null) {
            return ItemStack.EMPTY;
        }
        Optional<Item> host = BuiltInRegistries.ITEM.getOptional(definition.icon());
        if (host.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return VariantStacks.of(host.get(), definition.id().toString());
    }

    private static void addIfResolved(List<EvolutionRecipe> recipes, List<String> unresolved,
                                      @Nullable String fromId, @Nullable String toId,
                                      @Nullable String achievementId) {
        ItemStack from = stackOf(fromId);
        ItemStack to = stackOf(toId);
        // 空栈塞进 JEI 会直接崩，必须在这里挡掉
        if (from.isEmpty() || to.isEmpty()) {
            unresolved.add(String.valueOf(fromId) + " -> " + String.valueOf(toId));
            return;
        }
        recipes.add(new EvolutionRecipe(from, to, achievementId));
    }

    @Nullable
    private static JsonObject readRoot() {
        try (InputStream stream = EvolutionRecipeSource.class.getResourceAsStream("/" + EVOLVES_PATH)) {
            if (stream == null) {
                Xlvergilbaubles.LOGGER.warn("JEI：读不到进化数据 {}（jar 内缺该资源？），进化路径类别将为空",
                        EVOLVES_PATH);
                return null;
            }
            JsonElement root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            if (!root.isJsonObject()) {
                Xlvergilbaubles.LOGGER.warn("JEI：进化数据 {} 不是 JSON 对象", EVOLVES_PATH);
                return null;
            }
            return root.getAsJsonObject();
        } catch (Exception exception) {
            Xlvergilbaubles.LOGGER.warn("JEI：读取进化数据 {} 失败", EVOLVES_PATH, exception);
            return null;
        }
    }

    @Nullable
    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        return element.getAsString();
    }
}
