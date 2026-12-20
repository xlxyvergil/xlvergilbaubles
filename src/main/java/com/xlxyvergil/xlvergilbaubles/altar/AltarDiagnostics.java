package com.xlxyvergil.xlvergilbaubles.altar;

import com.xlxyvergil.xlvergilbaubles.items.XlBoundCurioItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 祭坛「目标物 + 材料对不上任何配方」时的诊断消息。
 *
 * <p>原来的提示只有一句「不构成任何配方（扫到 %s 个基座）」，玩家既不知道差什么，也不知道
 * 哪一格放错了。这里改成一条多行消息：先找「目标物最接近的那条配方」，再把它的材料与基座
 * 逐个做差 —— 缺哪些、哪一格数据不对、哪些是多放的。</p>
 *
 * <p><b>为什么不能只拿第一条配方</b>：T1 的 {@code minecraft:netherite_ingot} 是 24 条配方
 * 共用的目标物，随便挑一条会指错方向。所以这里对每条目标物吻合的配方都算一次差异分
 * （缺的 + 多的，平手再比谁的缺失更少），取最接近的一条来报。</p>
 *
 * <p><b>为什么差异用两遍贪心</b>：{@link AltarRecipe#matchesPedestals} 本身就是「按要求顺序、
 * 每项找第一个能匹配的基座」。这里第一遍先让严格匹配的占位（行为与匹配器完全一致），
 * 第二遍才把「同物品、数据不符」的基座指出来 —— 否则可能先被一条错误数据占掉后面的名额，
 * 报出来的「缺失」就不准了。</p>
 *
 * <p>消息走聊天栏而不是 action bar：action bar 只显示一行，多行诊断会被截断。</p>
 */
public final class AltarDiagnostics {

    private static final String KEY = "message.xlvergilbaubles.altar.no_match.";

    /** 缺失/多余条目最多展开这么多个，剩下的折成「…等 N 项」。 */
    private static final int MAX_LISTED = 8;

    private AltarDiagnostics() {
    }

    /**
     * 构造「没有配方匹配」的诊断消息。{@code all} 是全部祭坛配方，{@code filled} 只含非空基座。
     */
    public static Component explain(ItemStack held, List<AltarPedestals.Slot> filled,
                                    List<AltarRecipe> all, @Nullable Player player) {
        List<AltarRecipe> targetMatched = new ArrayList<>();
        for (AltarRecipe recipe : all) {
            if (recipe.matchesTarget(held)) {
                targetMatched.add(recipe);
            }
        }
        if (targetMatched.isEmpty()) {
            return targetMismatch(held, all);
        }
        // 材料其实齐了，只是目标物没绑在本人身上（require_owner 配方）
        for (AltarRecipe recipe : targetMatched) {
            if (recipe.requireOwner() && recipe.matchesPedestals(filled) && !ownerMatches(held, player)) {
                return Component.translatable(KEY + "need_owner", itemName(held))
                        .withStyle(ChatFormatting.RED);
            }
        }
        AltarRecipe bestRecipe = null;
        Diff bestDiff = null;
        for (AltarRecipe recipe : targetMatched) {
            Diff diff = diff(recipe, filled);
            if (bestDiff == null || diff.betterThan(bestDiff)) {
                bestDiff = diff;
                bestRecipe = recipe;
            }
        }
        return render(bestRecipe, bestDiff);
    }

    /**
     * 目标物是否绑在「这个人」身上。与 AltarBlock 里的判断同口径，挪到这里方便诊断复用。
     */
    public static boolean ownerMatches(ItemStack targetStack, @Nullable Player player) {
        if (player == null || targetStack.isEmpty()) {
            return false;
        }
        // 武器改装件在配方产出时绑定触发玩家；祭坛 require_owner Evolution 只允许归属玩家操作。
        String bound = XlBoundCurioItem.boundPlayerId(targetStack);
        return bound != null && !bound.isEmpty() && bound.equals(player.getStringUUID());
    }

    // ------------------------------------------------------------------ 目标物层

    private static Component targetMismatch(ItemStack held, List<AltarRecipe> all) {
        List<String> seen = new ArrayList<>();
        List<Component> expected = new ArrayList<>();
        for (AltarRecipe recipe : all) {
            ItemReq target = recipe.getTarget();
            // 物品层判定走 testItem：标签目标判成员资格，单物品目标判物品相等。
            if (target == null || held.isEmpty() || !target.testItem(held)) {
                continue;
            }
            Component detail = target.requirementComponent();
            String key = detail.getString();
            if (!key.isEmpty() && !seen.contains(key)) {
                seen.add(key);
                expected.add(detail);
            }
        }
        if (expected.isEmpty()) {
            return Component.translatable(KEY + "target_unknown", itemName(held))
                    .withStyle(ChatFormatting.RED);
        }
        // 同一个物品的不同变体各列一条，最多 3 条，避免消息过长
        MutableComponent joined = Component.empty();
        for (int i = 0; i < expected.size() && i < 3; i++) {
            if (i > 0) {
                joined.append(" / ");
            }
            joined.append(expected.get(i));
        }
        if (expected.size() > 3) {
            joined.append(" …");
        }
        return Component.translatable(KEY + "target_data", itemName(held), joined)
                .withStyle(ChatFormatting.RED);
    }

    // ------------------------------------------------------------------ 材料层

    private static Diff diff(AltarRecipe recipe, List<AltarPedestals.Slot> filled) {
        boolean[] used = new boolean[filled.size()];
        List<ItemReq> reqs = recipe.rawIngredients();
        boolean[] matched = new boolean[reqs.size()];

        // 第一遍：严格匹配，顺序与 AltarRecipe#matchesPedestals 的贪心完全一致
        for (int r = 0; r < reqs.size(); r++) {
            ItemReq req = reqs.get(r);
            for (int i = 0; i < filled.size(); i++) {
                if (!used[i] && req.test(filled.get(i).stack())) {
                    used[i] = true;
                    matched[r] = true;
                    break;
                }
            }
        }
        // 第二遍：第一遍没匹配上的要求，如果基座上有「同物品（或同标签成员）但数据不符」的，单独指出来
        List<ItemReq> missing = new ArrayList<>();
        List<WrongData> wrong = new ArrayList<>();
        for (int r = 0; r < reqs.size(); r++) {
            if (matched[r]) {
                continue;
            }
            ItemReq req = reqs.get(r);
            missing.add(req);
            for (int i = 0; i < filled.size(); i++) {
                if (!used[i] && req.testItem(filled.get(i).stack())) {
                    used[i] = true;
                    wrong.add(new WrongData(filled.get(i), req));
                    break;
                }
            }
        }

        List<AltarPedestals.Slot> surplus = new ArrayList<>();
        for (int i = 0; i < filled.size(); i++) {
            if (!used[i]) {
                surplus.add(filled.get(i));
            }
        }
        return new Diff(missing, wrong, surplus);
    }

    private static Component render(AltarRecipe recipe, Diff diff) {
        // copy_target 的 getResult() 是占位壳（BARRIER），诊断标题改用目标物的展示名，
        // 否则玩家会看到「最接近的配方是『屏障』」这种误导文案。
        Component resultName = recipe.isCopyTarget()
                ? new ItemStack(recipe.getTarget().displayItem()).getHoverName()
                : itemName(recipe.getResult());
        MutableComponent out = Component.translatable(KEY + "header", resultName)
                .withStyle(ChatFormatting.RED);
        if (!diff.missing().isEmpty()) {
            out.append("\n").append(Component.translatable(KEY + "missing", joinRequirements(diff.missing()))
                    .withStyle(ChatFormatting.YELLOW));
        }
        for (WrongData wrong : diff.wrong()) {
            out.append("\n").append(Component.translatable(KEY + "wrong_data",
                            Component.literal(wrong.slot().pos().toShortString()),
                            itemName(wrong.slot().stack()),
                            wrong.req().requirementComponent(),
                            wrong.req().actualComponent(wrong.slot().stack()))
                    .withStyle(ChatFormatting.GOLD));
        }
        if (!diff.surplus().isEmpty()) {
            out.append("\n").append(Component.translatable(KEY + "surplus", joinSurplus(diff.surplus()))
                    .withStyle(ChatFormatting.GRAY));
        }
        return out;
    }

    // ------------------------------------------------------------------ 显示

    private static Component itemName(ItemStack stack) {
        return stack.getHoverName();
    }

    private static Component joinRequirements(List<ItemReq> reqs) {
        // 同要求合并成「变体名｛条件｝×N」，按首次出现顺序输出
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, ItemReq> first = new LinkedHashMap<>();
        for (ItemReq req : reqs) {
            String key = req.requirementComponent().getString();
            counts.merge(key, 1, Integer::sum);
            first.putIfAbsent(key, req);
        }
        MutableComponent out = Component.empty();
        int listed = 0;
        boolean needSeparator = false;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (listed >= MAX_LISTED) {
                out.append("…等 " + (counts.size() - listed) + " 项");
                break;
            }
            if (needSeparator) {
                out.append("；");
            }
            needSeparator = true;
            ItemReq req = first.get(entry.getKey());
            MutableComponent label = Component.empty().append(req.requirementComponent());
            if (entry.getValue() > 1) {
                label.append("×" + entry.getValue());
            }
            out.append(label);
            listed++;
        }
        return out;
    }

    private static Component joinSurplus(List<AltarPedestals.Slot> surplus) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, ItemStack> first = new LinkedHashMap<>();
        for (AltarPedestals.Slot slot : surplus) {
            String key = slot.stack().getItem().getDescriptionId();
            counts.merge(key, 1, Integer::sum);
            first.putIfAbsent(key, slot.stack());
        }
        MutableComponent out = Component.empty();
        int listed = 0;
        boolean needSeparator = false;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (listed >= MAX_LISTED) {
                out.append("…等 " + (counts.size() - listed) + " 项");
                break;
            }
            if (needSeparator) {
                out.append("；");
            }
            needSeparator = true;
            MutableComponent item = Component.empty().append(first.get(entry.getKey()).getHoverName());
            if (entry.getValue() > 1) {
                item.append("×" + entry.getValue());
            }
            out.append(item);
            listed++;
        }
        return out;
    }

    // ------------------------------------------------------------------ 数据结构

    private record WrongData(AltarPedestals.Slot slot, ItemReq req) {
    }

    private record Diff(List<ItemReq> missing, List<WrongData> wrong,
                        List<AltarPedestals.Slot> surplus) {

        int score() {
            return missing.size() + surplus.size();
        }

        /** 差异越小越接近；平手时再比「缺的少」优先，最后比「多的少」。 */
        boolean betterThan(Diff other) {
            if (score() != other.score()) {
                return score() < other.score();
            }
            if (missing.size() != other.missing.size()) {
                return missing.size() < other.missing.size();
            }
            return surplus.size() < other.surplus.size();
        }
    }
}
