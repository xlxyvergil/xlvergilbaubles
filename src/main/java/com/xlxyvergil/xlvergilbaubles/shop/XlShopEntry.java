package com.xlxyvergil.xlvergilbaubles.shop;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;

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

    /** 单件（{@code count = 1}）。 */
    public ItemStack stack() {
        return stack(1);
    }

    /**
     * 造一个带变体 NBT 的栈。
     *
     * <p><b>禁止用 {@code new ItemStack(item, count, CompoundTag)}</b>：Forge 1.20.1 的三参
     * 构造把第三个参数写进 {@code capNBT} 而不是 {@code tag}，{@code getTag()} 读不到，
     * 结果就是一个「看起来有 NBT、实际没有」的栈。一律
     * {@code new ItemStack(item, count)} + {@code setTag(tag)}。</p>
     *
     * <p>{@code event_count} 必须写成 {@code 0}：商店卖的是「还没打过任何事件」的初始形态。</p>
     *
     * <p><b>绝不退化</b>：{@link VariantStacks#of} 返回空栈时原样返回 {@link ItemStack#EMPTY}。
     * 参考工程 {@code TccShopEntry#stack()} 在变体缺失时退回 {@code new ItemStack(host)}，
     * 发出去的是紫黑格空壳 —— 宁可整单失败也不能发那种东西。</p>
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
        ItemNbtHelper.updateTag(stack, tag -> tag.putInt(EventCharm.TAG_EVENT_COUNT, 0));
        return stack;
    }
}
