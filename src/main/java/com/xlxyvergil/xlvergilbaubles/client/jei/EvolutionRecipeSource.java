package com.xlxyvergil.xlvergilbaubles.client.jei;

import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.XlvbClientAchievementView;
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
 * 进化路径展示条目的数据源：把<b>合并后的定义表</b>里的每条 {@code reward.type = evolve}
 * 解析成 {@link EvolutionRecipe}（主链 36 条 + 联动 12 条，共 48 条）。
 *
 * <p><b>数据从哪来</b>：优先用服务端下发的只读快照
 * （{@link XlvbClientAchievementView}，登录与 {@code /reload} 后各同步一次）；还没收到快照时
 * （例如刚开客户端、JEI 在资源重载里跑得比进世界早）回落到 jar 内种子
 * {@code xlvergilbaubles_defaults/achievement_definitions.json}。两者同构，抽边逻辑只写一份。</p>
 *
 * <p><b>变体 id → 宿主物品：</b>定义里写的是变体 id（{@code xlvergilbaubles:xiora}），
 * 而 {@link VariantStacks#of(Item, String)} 要宿主 {@link Item}。本工程没有「变体 id → 宿主」的静态表，
 * 唯一权威来源是数据包里的变体定义本身：{@link VariantDefinition#icon()} 就是宿主物品 id。
 * 客户端覆盖层（服务端下发）由 {@link VariantDatapackSource#get(String)} 优先命中，所以联机时也成立。</p>
 *
 * <p><b>线程：</b>只在 JEI 的 {@code registerRecipes} 与渲染线程量宽度时被调用，二者都在客户端主线程。</p>
 */
public final class EvolutionRecipeSource {

    /** jar 内种子（与服务端释放到 config 的文件同构）。 */
    public static final String SEED_PATH = "xlvergilbaubles_defaults/achievement_definitions.json";

    /** 种子解析结果只依赖 jar 内资源，解析一次即可复用；网络快照到达后不再使用。 */
    @Nullable
    private static volatile List<XlvbClientAchievementView.EvolutionEdge> cachedSeedEdges;

    /** 「jar 内缺种子」只 warn 一次。 */
    private static volatile boolean warnedMissingSeed;

    private EvolutionRecipeSource() {
    }

    /**
     * 生成全部展示条目：每条主链一条（带成就 id），每条 {@code linkedEvolves} 联动一条（无成就 id）。
     *
     * <p>每次调用都重新解析：JEI 在资源重载后会再次进 {@code registerRecipes}，而变体定义可能到
     * 首帧之后才同步到位，缓存会把「首帧为空」永久固化。</p>
     *
     * @return 不可变列表；定义文件读不到时为空表（不是 {@code null}）
     */
    public static List<EvolutionRecipe> build() {
        List<XlvbClientAchievementView.EvolutionEdge> edges = currentEdges();
        List<EvolutionRecipe> recipes = new ArrayList<>();
        List<String> unresolved = new ArrayList<>();
        for (XlvbClientAchievementView.EvolutionEdge edge : edges) {
            addIfResolved(recipes, unresolved, edge.from(), edge.to(), edge.achievement());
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
     * 当前数据源里出现的全部成就 id（36 条主链各一个，顺序即文件顺序）。
     *
     * <p>类别宽度要靠它量出最宽的「成就：<名称>」行，所以与 {@link #build()} 分开提供。</p>
     *
     * @return 不可变列表；定义文件读不到时为空表
     */
    public static List<String> achievementIds() {
        List<String> ids = new ArrayList<>();
        for (XlvbClientAchievementView.EvolutionEdge edge : currentEdges()) {
            String achievement = edge.achievement();
            if (achievement != null && !achievement.isEmpty() && !ids.contains(achievement)) {
                ids.add(achievement);
            }
        }
        return List.copyOf(ids);
    }

    // ------------------------------------------------------------------ 内部

    /**
     * 当前可用的进化路径：优先服务端快照，未同步时退回 jar 内种子。
     *
     * <p>用 {@link XlvbClientAchievementView#isSynced()} 而不是「快照非空」判断：服务端确实没有
     * 进化链时也必须以服务端为准，不能一直显示 jar 内的旧链。</p>
     */
    private static List<XlvbClientAchievementView.EvolutionEdge> currentEdges() {
        if (XlvbClientAchievementView.isSynced()) {
            return XlvbClientAchievementView.edges();
        }
        return seedEdges();
    }

    /** jar 内种子解析（懒加载 + volatile 缓存；读不到就返回空表并 warn 一次）。 */
    private static List<XlvbClientAchievementView.EvolutionEdge> seedEdges() {
        List<XlvbClientAchievementView.EvolutionEdge> cached = cachedSeedEdges;
        if (cached != null) {
            return cached;
        }
        String text = readSeed();
        List<XlvbClientAchievementView.EvolutionEdge> parsed =
                text == null ? List.of() : XlvbClientAchievementView.parseEdges(text);
        List<XlvbClientAchievementView.EvolutionEdge> frozen = parsed == null ? List.of() : List.copyOf(parsed);
        cachedSeedEdges = frozen;
        return frozen;
    }

    @Nullable
    private static String readSeed() {
        try (InputStream stream = EvolutionRecipeSource.class.getResourceAsStream("/" + SEED_PATH)) {
            if (stream == null) {
                if (!warnedMissingSeed) {
                    warnedMissingSeed = true;
                    Xlvergilbaubles.LOGGER.warn("JEI：读不到种子 {}（jar 内缺该资源？），进化路径类别将为空", SEED_PATH);
                }
                return null;
            }
            StringBuilder builder = new StringBuilder();
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                char[] buffer = new char[8192];
                int read;
                while ((read = reader.read(buffer)) >= 0) {
                    builder.append(buffer, 0, read);
                }
            }
            // 解析交给 XlvbClientAchievementView.parseEdges（与网络快照同一份逻辑，坏文件返回 null）
            return builder.toString();
        } catch (Exception exception) {
            Xlvergilbaubles.LOGGER.warn("JEI：读取种子 {} 失败", SEED_PATH, exception);
            return null;
        }
    }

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
}
