package com.xlxyvergil.xlvergilbaubles.shop;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.event.XlEventWitness;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 商店一条在售项：宿主物品 + 变体 id + 价格（下界合金碎片个数）。
 *
 * @param host      宿主物品（{@code event_charm}）
 * @param variantId 变体 id，<b>一律全 id 字符串</b>（{@code xlvergilbaubles:event_kill}），
 *                  与 {@code ItemVariantKey.normalize} 的口径一致
 * @param cost      价格，单位是下界合金碎片
 */
public record XlShopEntry(Item host, String variantId, int cost) {

    /**
     * 事件计数 NBT 键。
     *
     * <p>阶段 4 起直接引用源工程的 {@link EventCharm#TAG_EVENT_COUNT}：计数键只该有
     * 一个定义，商店卖出的初始形态与运行时累加必须写同一个键。</p>
     */
    private static final String EVENT_COUNT_TAG = EventCharm.TAG_EVENT_COUNT;

    /** 单件（{@code count = 1}）。 */
    public ItemStack stack() {
        return stack(1);
    }

    /**
     * 造一个带变体 NBT 的栈。
     *
     * <p>变体一律走 {@link VariantStacks#of}：1.21.1 的 {@code ItemStack} 已经没有
     * {@code setTag}，组件/NBT 的写入口径是 tcclib 的 {@link ItemNbtHelper}，手写
     * {@code new ItemStack(item, count, CompoundTag)} 在这里根本不存在。</p>
     *
     * <p>{@code event_count} 必须写成 {@code 0}：商店卖的是「还没打过任何事件」的初始形态。</p>
     *
     * <p><b>出厂限定</b>：变体 JSON 写了 {@code eventCond} 的，造货时把它序列化写进物品自身的
     * {@code eventCond} —— 这枚饰品从买到的那一刻就只按这套限定计数（例如「限狙击枪」），
     * 不再依赖首次击杀的事件快照来定型。没写 {@code eventCond} 的变体不写该键（= 不限定）。</p>
     *
     * <p><b>绝不退化</b>：{@link VariantStacks#of} 返回空栈时原样返回 {@link ItemStack#EMPTY}。
     * 变体缺失时退回 {@code new ItemStack(host)} 会发出紫黑格空壳 —— 宁可整单失败也不能发那种东西。</p>
     */
    public ItemStack stack(int count) {
        if (count <= 0 || this.host == null || this.variantId == null || this.variantId.isBlank()) {
            return ItemStack.EMPTY;
        }
        // variantId 契约上一定是全 id（见类 javadoc），解析不出就是坏数据，按「绝不退化」返回空栈
        ResourceLocation id = ResourceLocation.tryParse(this.variantId);
        if (id == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = VariantStacks.of(this.host, id);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        // event_charm 是 stacksTo(1)，多件由调用方展开成多个栈；这里仍按物品上限夹一次。
        stack.setCount(Math.min(count, stack.getMaxStackSize()));
        CompoundTag factoryCond = XlEventVariantDefinition.factoryCondNbt(id);
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.putInt(EVENT_COUNT_TAG, 0);
            if (!factoryCond.isEmpty()) {
                tag.put(XlEventWitness.TAG_EVENT_COND, factoryCond.copy());
            }
        });
        return stack;
    }
}
