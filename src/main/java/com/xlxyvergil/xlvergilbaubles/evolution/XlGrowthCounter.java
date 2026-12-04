package com.xlxyvergil.xlvergilbaubles.evolution;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.registry.KeyTier;
import com.xlxyvergil.xlvergilbaubles.util.ItemVariantKey;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * 档位成长计数键（S13）：{@code Progress_*} 与 {@code CapCounter_*} 的唯一计算与写入口。
 *
 * <p><b>键的形状</b>（{@code WORKBREAKDOWN.md} §9.2 / §9.3 的定案，不在本类里重新发明）：</p>
 * <ul>
 *   <li>进度键 <b>跨档共用</b>：{@code Progress_<variant_id>}，例如 {@code Progress_vill_v}。
 *       身份的取法是变体 id（见 {@link ItemVariantKey}），与旧工程的物品 id 同空间 ——
 *       旧存档里的 {@code Progress_*} 因此能直接继承。</li>
 *   <li>闸门键 <b>每档一份</b>：{@code CapCounter_<variant_id>_<tier>_<attr>}，例如
 *       {@code CapCounter_vill_v_t2_imaginary}。闸门的意思是「本档已经计入过多少」，
 *       所以必须与档位绑定：否则 T2 规则会继承 T1 的满计数，当场永久失效。</li>
 * </ul>
 *
 * <p><b>为什么是代码推导而不是读规则数据</b>：旧工程的键来自
 * {@code tcc_defaults/evolution_rules.json} 的 {@code nbtKey} / {@code capCounterKey}
 * 字段。那份 25 条成长规则（击杀 / 生存天数 / 维度停留 / 附魔 → 虚数抗性）<b>已按设计决定舍弃</b>，
 * 不会移植，所以本工程不存在也不会有该数据文件；键的形状只能由代码自身定义，本类即单一事实来源。</p>
 *
 * <p><b>舍弃后本类仍然有用</b>：进化时要把旧存档可能残留的 {@code Progress_*} / {@code CapCounter_*}
 * 清掉（{@code XlEvolutionExecutor} 会调 {@link #reset}），否则旧键会跟着整份 NBT 复制到新变体上。</p>
 *
 * <p><b>本类只做键与读写，不决定 cap 是多少</b>：cap 由加规则的调用方传入
 * （§9 的旧数据里统一是 20.0）。</p>
 */
public final class XlGrowthCounter {

    /** 进度键前缀（={@code "Progress_"} + 物品 id，跨档共用）。 */
    public static final String PROGRESS_PREFIX = "Progress_";
    /** 闸门键前缀（={@code "CapCounter_"} + 物品 id + 档位 + 属性，每档一份）。 */
    public static final String COUNTER_PREFIX = "CapCounter_";
    /** §9 的模板里属性短名恒为 {@code imaginary}（旧规则 25 条全是虚数抗性）。 */
    public static final String IMAGINARY = "imaginary";

    private XlGrowthCounter() {
    }

    /**
     * 一份饰品的两个键。
     *
     * @param progressKey 跨档共用的进度键
     * @param counterKey  只属于当前档位的闸门键
     */
    public record Keys(String progressKey, String counterKey) {
    }

    /** 按当前物品 + 当前变体档位推导两个键；栈为空时回落到占位键名（调用方应先判空）。 */
    public static Keys keysOf(ItemStack stack) {
        String itemPath = "<empty>";
        KeyTier tier = KeyTier.NONE;
        if (stack != null && !stack.isEmpty()) {
            // 键里的身份必须是变体 id（旧工程物品 id 空间）：同宿主的 T1/T2 若共用宿主 path，
            // 两条不同变体会互相吃进度。没有变体的物品由 ItemVariantKey 回落到物品注册名。
            String key = ItemVariantKey.of(stack);
            ResourceLocation parsed = key == null ? null : ResourceLocation.tryParse(key);
            itemPath = parsed == null ? "<unregistered>" : parsed.getPath();
            tier = KeyTier.tierOf(stack);
        }
        return new Keys(
                PROGRESS_PREFIX + itemPath,
                COUNTER_PREFIX + itemPath + "_" + tierTag(tier) + "_" + IMAGINARY);
    }

    /** 档位 → 键里的短标签（{@code t1}/{@code t2}/{@code t3}/{@code special}/{@code none}）。 */
    public static String tierTag(KeyTier tier) {
        return switch (tier) {
            case T1 -> "t1";
            case T2 -> "t2";
            case T3 -> "t3";
            case SPECIAL -> "special";
            case NONE -> "none";
        };
    }

    /**
     * 确保本档的闸门键存在（缺键补 {@code 0.0}，已有值原样保留）。
     *
     * <p>对应旧 {@code BoundCurioItem:192-196} 那段「规则里声明的键不存在就补 0」，
     * 也对应 §9.4「{@code onEquip} 的 {@code ensureCapCounters} 只补本档 capCounterKey」。
     * 只补闸门键、不补进度键：进度缺键本来就被读成 0，多写一个 0 只是噪音。</p>
     */
    public static void ensure(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        String counterKey = keysOf(stack).counterKey();
        ItemNbtHelper.updateTag(stack, tag -> {
            if (!tag.contains(counterKey)) {
                tag.putDouble(counterKey, 0.0D);
            }
        });
    }

    /**
     * 把本档闸门键归零（进化时对<b>目标</b>档调用）。
     *
     * <p>为什么必须做：进化 {@code tag.copy()} 会把源档的 {@code CapCounter_*_t1_*} 一起搬过去，
     * 目标档自己的闸门键却不存在 —— 不归零就等于「目标档一出生就顶着源档的已计入量」，
     * 表现为进化后 cap 直接满（旧 {@code AnvilEvolutionHandler:57-58} 的
     * {@code resetCapCountersForItem} 就是干这件事）。</p>
     *
     * <p>只归零<b>本档</b>键（§9.4），源档的键留着不动：玩家包里有源档物品时它还是满的，
     * 这符合「每档独立计数」的语义。</p>
     */
    public static void reset(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        String counterKey = keysOf(stack).counterKey();
        ItemNbtHelper.updateTag(stack, tag -> tag.putDouble(counterKey, 0.0D));
    }

    /** 读跨档共用的进度值（缺键 = 0）。 */
    public static double progress(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0.0D;
        }
        return ItemNbtHelper.getTag(stack).getDouble(keysOf(stack).progressKey());
    }

    /** 读本档闸门值（缺键 = 0）。 */
    public static double counter(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0.0D;
        }
        return ItemNbtHelper.getTag(stack).getDouble(keysOf(stack).counterKey());
    }

    /**
     * 进度写入（旧 {@code incrementProgress} 的等价实现，给 S6 的击杀/统计写入方用）。
     *
     * <p>闸门语义：本档已计入量 {@code counter} 达到 {@code cap} 后不再增长；
     * 否则两个键同时加上 {@code min(delta, cap - counter)}，保证进度与闸门永远同步。</p>
     *
     * @return 本次是否真的写入了（{@code delta <= 0} / {@code cap <= 0} / 已满 / 空栈 → {@code false}）
     */
    public static boolean addProgress(ItemStack stack, double delta, double cap) {
        if (stack == null || stack.isEmpty() || delta == 0.0D || cap <= 0.0D) {
            return false;
        }
        Keys keys = keysOf(stack);
        boolean[] written = {false};
        ItemNbtHelper.updateTag(stack, tag -> {
            double current = tag.getDouble(keys.counterKey());
            if (current >= cap) {
                return;
            }
            double step = Math.min(Math.abs(delta), cap - current);
            tag.putDouble(keys.counterKey(), current + step);
            tag.putDouble(keys.progressKey(), tag.getDouble(keys.progressKey()) + step);
            written[0] = true;
        });
        return written[0];
    }
}
