package com.xlxyvergil.xlvergilbaubles.event;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.items.RecordFragment;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import com.xlxyvergil.xlvergilbaubles.curio.XlvbCurioVariantItem;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 铁砧铭刻：事件饰品 + 记录残片 → 带上这段条件的同一件饰品。
 *
 * <p><b>为什么不用 Mixin</b>：{@link AnvilUpdateEvent} 是 NeoForge 的官方入口，
 * {@code setOutput / setCost / setMaterialCost} 足够表达「自定义产物 + 消耗右槽一件」，
 * 去改 {@code AnvilMenu} 只会把版本差异揽到自己身上。</p>
 *
 * <h2>合并规则</h2>
 * <ul>
 *   <li>起点 = 变体出厂条件 ∪ 物品已有的 {@code eventCond}（已经打过的残片不能丢）；</li>
 *   <li>等值字段（{@code target} / {@code dimension} / {@code gunTypes}）：新片覆盖旧值 ——
 *       同一个 compound 里一个键只能有一个值，旧值留不住；</li>
 *   <li>区间字段（{@code distance} / {@code height}）：{@code min} 取大、{@code max} 取小，
 *       即「更严」；{@code 0} 表示不限，不参与比较；</li>
 *   <li>单侧条件：{@code effects} 取并集，{@code positiveMin / negativeMin / healthMin} 取大，
 *       {@code healthMax} 取小，布尔项新片覆盖旧值。</li>
 * </ul>
 *
 * <p><b>不校验组合是否可满足</b>：恒假是玩家自己的组合结果（例如在挖掘饰品上盖枪械残片），
 * 与数据包写错条件同性质，不给额外提示。</p>
 *
 * <p><b>1.21.1 迁移点</b>：事件类改为 {@code net.neoforged.neoforge.event.AnvilUpdateEvent}；
 * {@code ItemStack#getTag/setTag} 已删除，读写一律走 {@link ItemNbtHelper}
 * （底层 {@code minecraft:custom_data}）。</p>
 */
public final class RecordFragmentAnvilHandler {

    /** 每次铭刻消耗的经验等级。 */
    private static final int COST_LEVELS = 1;

    private RecordFragmentAnvilHandler() {
    }

    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (left.isEmpty() || right.isEmpty()) {
            return;
        }
        if (!(left.getItem() instanceof EventCharm) || !(right.getItem() instanceof RecordFragment)) {
            return;
        }
        RecordFragmentRegistry.Fragment fragment = RecordFragmentRegistry.of(RecordFragment.fragmentId(right));
        if (fragment == null) {
            return;
        }
        ItemVariantDefinition definition = XlvbCurioVariantItem.definitionOf(left);
        if (definition == null) {
            return;
        }

        CompoundTag merged = XlEventVariantDefinition.eventConditionOf(definition.id()).toNbt();
        CompoundTag existing = existingCondition(left);
        if (existing != null) {
            merged = merge(merged, existing);
        }
        merged = merge(merged, fragment.condition().toNbt());

        ItemStack output = left.copy();
        output.setCount(1);
        CompoundTag result = merged;
        // 只替换 eventCond，其余键（event_count / tcc_series / 绑定信息 / 改名）原样保留。
        ItemNbtHelper.updateTag(output, tag -> {
            if (result.isEmpty()) {
                tag.remove(XlEventWitness.TAG_EVENT_COND);
            } else {
                tag.put(XlEventWitness.TAG_EVENT_COND, result.copy());
            }
        });

        event.setOutput(output);
        event.setCost(COST_LEVELS);
        // 右槽消耗一件残片（原版铁砧按 materialCost 从 right 里扣）。
        event.setMaterialCost(1);
    }

    @Nullable
    private static CompoundTag existingCondition(ItemStack stack) {
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (tag == null || !tag.contains(XlEventWitness.TAG_EVENT_COND, Tag.TAG_COMPOUND)) {
            return null;
        }
        CompoundTag cond = tag.getCompound(XlEventWitness.TAG_EVENT_COND);
        return cond.isEmpty() ? null : cond;
    }

    // ---------------------------------------------------------------- 合并

    /** 把 {@code add} 合进 {@code base}，返回新 compound（不修改入参）。仅铁砧铭刻使用。 */
    static CompoundTag merge(@Nullable CompoundTag base, @Nullable CompoundTag add) {
        CompoundTag out = base == null ? new CompoundTag() : base.copy();
        if (add == null || add.isEmpty()) {
            return out;
        }
        // 等值字段：后者覆盖
        for (String key : List.of("target", "dimension")) {
            if (add.contains(key, Tag.TAG_STRING)) {
                out.putString(key, add.getString(key));
            }
        }
        if (add.contains("gunTypes", Tag.TAG_LIST)) {
            out.put("gunTypes", add.getList("gunTypes", Tag.TAG_STRING).copy());
        }
        // 区间字段：更严者胜
        for (String key : List.of("distance", "height")) {
            CompoundTag range = mergeRange(out.getCompound(key), add.getCompound(key));
            if (range.isEmpty()) {
                out.remove(key);
            } else {
                out.put(key, range);
            }
        }
        // 单侧条件
        for (String key : List.of("attacker", "victim")) {
            CompoundTag side = mergeSide(out.getCompound(key), add.getCompound(key));
            if (side.isEmpty()) {
                out.remove(key);
            } else {
                out.put(key, side);
            }
        }
        // 其它未列出的键：后者覆盖（向前兼容新字段）
        for (String key : add.getAllKeys()) {
            if (List.of("target", "dimension", "gunTypes", "distance", "height", "attacker", "victim").contains(key)) {
                continue;
            }
            out.put(key, add.get(key).copy());
        }
        return out;
    }

    /** {@code min} 取大、{@code max} 取小；{@code 0} 表示不限。 */
    private static CompoundTag mergeRange(CompoundTag base, CompoundTag add) {
        double min = Math.max(base.getDouble("min"), add.getDouble("min"));
        double maxA = base.getDouble("max");
        double maxB = add.getDouble("max");
        double max;
        if (maxA <= 0.0D) {
            max = maxB;
        } else if (maxB <= 0.0D) {
            max = maxA;
        } else {
            max = Math.min(maxA, maxB);
        }
        CompoundTag out = new CompoundTag();
        if (min > 0.0D) {
            out.putDouble("min", min);
        }
        if (max > 0.0D) {
            out.putDouble("max", max);
        }
        return out;
    }

    private static CompoundTag mergeSide(CompoundTag base, CompoundTag add) {
        CompoundTag out = base.copy();
        if (add.isEmpty()) {
            return out;
        }
        if (add.contains("effects", Tag.TAG_LIST)) {
            Set<String> merged = new LinkedHashSet<>();
            for (Tag tag : out.getList("effects", Tag.TAG_STRING)) {
                merged.add(tag.getAsString());
            }
            for (Tag tag : add.getList("effects", Tag.TAG_STRING)) {
                merged.add(tag.getAsString());
            }
            ListTag list = new ListTag();
            for (String id : merged) {
                list.add(StringTag.valueOf(id));
            }
            if (!list.isEmpty()) {
                out.put("effects", list);
            }
        }
        // 下限取大、上限取小（healthMax 是上限，越严越小）
        for (String key : List.of("positiveMin", "negativeMin", "healthMin")) {
            double value = Math.max(out.getDouble(key), add.getDouble(key));
            if (value > 0.0D) {
                out.putDouble(key, value);
            }
        }
        double maxA = out.getDouble("healthMax");
        double maxB = add.getDouble("healthMax");
        double healthMax;
        if (maxA <= 0.0D) {
            healthMax = maxB;
        } else if (maxB <= 0.0D) {
            healthMax = maxA;
        } else {
            healthMax = Math.min(maxA, maxB);
        }
        if (healthMax > 0.0D) {
            out.putDouble("healthMax", healthMax);
        } else {
            out.remove("healthMax");
        }
        // 布尔项：新片存在即覆盖
        for (String flag : List.of("sneaking", "mounted", "airborne", "inWater", "inRain", "fullHealth")) {
            if (add.contains(flag, Tag.TAG_BYTE)) {
                out.putBoolean(flag, add.getBoolean(flag));
            }
        }
        return out;
    }

    /** 调试/文档用：把合并后的条件摊成可读文本，避免各处重复实现。 */
    public static List<String> describeKeys(CompoundTag cond) {
        List<String> keys = new ArrayList<>(cond.getAllKeys());
        keys.sort(String::compareTo);
        return keys;
    }
}
