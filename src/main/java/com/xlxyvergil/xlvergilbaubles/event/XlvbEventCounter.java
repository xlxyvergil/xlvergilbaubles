package com.xlxyvergil.xlvergilbaubles.event;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.curio.XlvbCurioSearch;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.util.ItemVariantKey;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * 事件饰品计数器（S3）。
 *
 * <p>只累加「佩戴中的事件饰品」：从玩家身上找变体 {@code eventType} 与本次事件同名的饰品，
 * 把根 tag 的 {@code event_count} 加 {@code delta}，上限 {@link #MAX_COUNT}。
 * 没佩戴就不计数 —— 这是与旧成就系统最大的区别（旧系统全局记录，新系统只有戴着的才算）。</p>
 *
 * <p><b>只做累加</b>：本类不判 {@code eventGoal}（那是 tooltip / 祭坛 {@code nbt_min} 的事），
 * 也不发网络包（计数随物品 NBT 走）。高频路径，故全程不打日志。</p>
 *
 * <p><b>写入方式</b>：所有 NBT 读写都走 {@link ItemNbtHelper}（{@code getTag} 返回副本、
 * {@code updateTag} 就地改）。1.21.1 已无 {@code ItemStack#getTag()}，自定义 NBT 存在
 * {@code minecraft:custom_data} 组件里，本类不直接碰组件。</p>
 *
 * <p><b>去重边界</b>：本类只负责「写」；「一个 eventType 只由一个事件源写」由调用方保证
 * （{@code gunkill}/{@code headshot} 只来自 TACZ 的 {@code EntityKillByGunEvent}，
 * {@code kill*} 只来自 {@code LivingDeathEvent}）。同一死亡被二次投递的防护在
 * {@link XlvbLivingDeathHandler} / {@link XlvbGunKillHandler} 各自的 victim 去重表里。</p>
 */
public final class XlvbEventCounter {

    /** 计数 NBT 键：根 tag 平铺的 IntTag。 */
    public static final String TAG_EVENT_COUNT = "event_count";

    /** 单件饰品的计数上限，防止长期挂机把 int 撑爆。 */
    public static final int MAX_COUNT = 1_000_000;

    private XlvbEventCounter() {
    }

    /**
     * 给玩家身上所有匹配 {@code eventType} 的事件饰品加计数。
     *
     * @param player    玩家（女仆载体由调用方解析成主人后再传进来；本方法只认 {@link ServerPlayer}）
     * @param eventType 事件类型串，必须与变体 JSON 的 {@code eventType} 逐字相等
     * @param delta     增量，非正数直接返回
     */
    public static void add(@Nullable ServerPlayer player, @Nullable String eventType, int delta) {
        addFiltered(player, eventType, delta, null);
    }

    /**
     * 给玩家身上所有匹配 {@code eventType} <b>且目标符合</b>的事件饰品加计数。
     *
     * <p><b>限定来自出厂 NBT，不来自事件</b>：商店造货时已把变体的 {@code eventCond}
     * 写进物品自身（见 {@code XlShopEntry#stack}），这里只按 {@code effectiveCondition}
     * 判定本次事件是否计入 —— 计数过程<b>不再写任何条件快照</b>。想要别的限定就买对应
     * 限定的那一枚，而不是靠第一次击杀来「定型」。</p>
     *
     * @param acceptor 变体侧判定，入参是「变体定义」与「这件物品自己的 NBT」（1.21.1 上是
     *                 {@code custom_data} 组件的副本）；{@code null} 表示不筛（用于
     *                 {@code raid} / {@code fishing} 这类没有击杀对象的类型）。物品 NBT 传进来
     *                 是为了让出厂写入的 {@code eventCond} 能覆盖变体默认条件
     */
    public static void addFiltered(@Nullable ServerPlayer player, @Nullable String eventType,
                                   int delta,
                                   @Nullable java.util.function.BiPredicate<XlEventVariantDefinition, CompoundTag> acceptor) {
        if (player == null || eventType == null || eventType.isEmpty() || delta <= 0) {
            return;
        }
        if (player.level().isClientSide) {
            return;
        }
        boolean changed = false;
        // equippedStacks 返回的是槽位里的「活引用」：直接改 NBT 即可，不需要 setStackInSlot 回写。
        for (ItemStack stack : XlvbCurioSearch.equippedStacks(player)) {
            if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof EventCharm)) {
                continue;
            }
            ResourceLocation variantId = variantIdOf(stack);
            if (variantId == null) {
                continue;
            }
            if (!eventType.equals(XlEventVariantDefinition.eventTypeOf(variantId))) {
                continue;
            }
            // eventTarget / eventCond 全部由 acceptor 自己判；传 null 的实现直接放行，保持 add() 原有语义。
            if (acceptor != null
                    && !acceptor.test(XlEventVariantDefinition.of(variantId), ItemNbtHelper.getTag(stack))) {
                continue;
            }
            if (addToStack(stack, delta)) {
                changed = true;
            }
        }
        // 写完再失效查询缓存：迭代中失效会改变正在遍历的集合。
        if (changed) {
            XlvbCurioSearch.invalidate(player);
        }
    }

    /**
     * 直接给单个 stack 加计数（供 {@code survival_time} 的时间结算复用）。
     *
     * <p>与 {@link #add} 一样只做「clamp + 写 NBT」，不校验变体类型 —— 调用方必须自己确认
     * 这个 stack 是该变体的宿主。</p>
     *
     * @return 计数是否真的变了（已满 / 空栈 / delta ≤ 0 时返回 {@code false}）
     */
    public static boolean addToStack(@Nullable ItemStack stack, int delta) {
        if (stack == null || stack.isEmpty() || delta <= 0) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        int current = tag.getInt(TAG_EVENT_COUNT);
        if (current >= MAX_COUNT) {
            return false;
        }
        // 先升到 long 再 clamp：current + delta 在 int 上可能溢出成负数。
        int next = (int) Math.min((long) MAX_COUNT, (long) current + delta);
        if (next <= current) {
            return false;
        }
        ItemNbtHelper.updateTag(stack, mutable -> mutable.putInt(TAG_EVENT_COUNT, next));
        return true;
    }

    /**
     * 把玩家当前所在维度写进所有 {@code dimension_visit} 饰品的 NBT。
     *
     * <p>存在 {@code dimension} 这一个键上，值是完整维度 id（例如 {@code minecraft:the_end}），
     * 每次佩戴直接覆盖 —— 语义就是「最后戴着它的那个维度」。配方用 {@code nbt} 子集匹配即可指定维度。</p>
     *
     * <p><b>出厂限定的维度过滤</b>：变体写了 {@code eventCond.dimension} 的（商店卖的
     * 「下界行者」「末地行者」），只在玩家身处该维度时才记录 —— 否则通用版会被任意维度
     * 覆盖，限定版就失去意义。没写维度限定的通用版照旧任意维度覆盖。</p>
     */
    public static void recordDimension(@Nullable ServerPlayer player) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        String dimension = player.level().dimension().location().toString();
        boolean changed = false;
        for (ItemStack stack : XlvbCurioSearch.equippedStacks(player)) {
            if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof EventCharm)) {
                continue;
            }
            ResourceLocation variantId = variantIdOf(stack);
            if (variantId == null) {
                continue;
            }
            XlEventVariantDefinition def = XlEventVariantDefinition.of(variantId);
            if (def == null || !XlvbEventCurioEvents.EVENT_DIMENSION_VISIT.equals(
                    XlEventVariantDefinition.eventTypeOf(variantId))) {
                continue;
            }
            // 出厂限定维度：不在目标维度就不记录（限定版只认自己的维度）。
            ResourceLocation required = def.effectiveCondition(ItemNbtHelper.getTag(stack)).dimension();
            if (required != null && !required.toString().equals(dimension)) {
                continue;
            }
            if (dimension.equals(ItemNbtHelper.getTag(stack).getString(EventCharm.TAG_DIMENSION))) {
                continue;
            }
            // 只记「最后到访的维度」供 tooltip / nbt 子集匹配；不再写 eventCond 快照 ——
            // 限定一律来自商店出厂 NBT（见 XlShopEntry#stack）。
            ItemNbtHelper.updateTag(stack, tag -> tag.putString(EventCharm.TAG_DIMENSION, dimension));
            changed = true;
        }
        if (changed) {
            XlvbCurioSearch.invalidate(player);
        }
    }

    /** 读计数；空栈/无 NBT 视为 0。 */
    public static int count(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        return Math.max(0, ItemNbtHelper.getTag(stack).getInt(TAG_EVENT_COUNT));
    }

    /** 读该 stack 的变体 id；没有变体 NBT 返回 {@code null}。 */
    @Nullable
    static ResourceLocation variantIdOf(@Nullable ItemStack stack) {
        String key = ItemVariantKey.of(stack);
        if (key == null) {
            return null;
        }
        return ResourceLocation.tryParse(key);
    }
}
