package com.xlxyvergil.xlvergilbaubles.shop;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvergilbaubles.event.XlEventWitness;
import com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.items.RecordFragment;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 商店条目（只读视图；权威数据是数据包配方 {@code recipe/shop/*.json}）。
 *
 * <p>{@link #key} 的语义由宿主物品决定，与 {@link ShopEntryRecipe#variantId()} 同口径：
 * 事件改装件是变体 id（裸路径 {@code event_kill} 与全 id 都收，见 {@link #stack()}），
 * 记录残片是残片 id，普通商品为空串。</p>
 *
 * <p>{@link #id} 是配方 id，购买请求就按它发送（与 TaczCurios 同口径）：
 * 客户端与服务端的目录即使排序不同，也不会买错货。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code ItemStack#setTag} 已在 1.20.5 移除，自定义 NBT 一律经
 * {@link ItemNbtHelper#updateTag}（底层 {@code minecraft:custom_data}）；物品注册表查询换成
 * {@code BuiltInRegistries.ITEM}。</p>
 *
 * @param id       配方 id（商品 id）
 * @param host     宿主物品
 * @param key      变体 id / 残片 id；普通商品为空串
 * @param currency 货币物品（逐条目）
 * @param cost     单价
 */
public record XlShopEntry(ResourceLocation id, Item host, String key, Item currency, int cost,
                          @javax.annotation.Nullable CompoundTag extraNbt) {

    /** 单件（商店出货固定 1 件）。 */
    public ItemStack stack() {
        return stack(1);
    }

    /**
     * 造货。
     *
     * <p>记录残片：走残片表（写 {@code xlvb_fragment}）。事件改装件：变体栈 + 出厂条件 +
     * {@code event_count = 0}（商店卖的是「还没打过任何事件」的初始形态）。普通商品：直接造栈。</p>
     *
     * <p><b>绝不退化</b>：变体查不到时返回 {@link ItemStack#EMPTY}，而不是退回
     * {@code new ItemStack(host)} —— 后者会给玩家一个紫黑格空壳，宁可整单失败。</p>
     */
    public ItemStack stack(int count) {
        if (count <= 0 || this.host == null || this.currency == null) {
            return ItemStack.EMPTY;
        }
        String rawKey = this.key == null ? "" : this.key.trim();
        // 记录残片：走残片表（写 xlvb_fragment）
        if (this.host instanceof RecordFragment) {
            ItemStack fragment = RecordFragmentRegistry.stack(rawKey);
            if (fragment.isEmpty()) {
                return ItemStack.EMPTY;
            }
            fragment.setCount(Math.min(count, fragment.getMaxStackSize()));
            return applyExtra(fragment);
        }
        // 普通商品（没有 variant 字段）：直接造栈
        if (rawKey.isEmpty()) {
            ItemStack plain = new ItemStack(this.host, count);
            return plain.isEmpty() ? ItemStack.EMPTY : applyExtra(plain);
        }
        // 事件改装件等变体宿主：裸路径按本模组补命名空间后再造变体栈
        ResourceLocation variant = ShopEntryRecipe.qualify(rawKey);
        if (variant == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = ItemVariantStacks.of(this.host, variant);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        stack.setCount(Math.min(count, stack.getMaxStackSize()));
        if (this.host == com.xlxyvergil.xlvergilbaubles.registry.XlItems.EVENT_RECORD.get()) {
            CompoundTag factoryCond = XlEventVariantDefinition.factoryCondNbt(variant);
            ItemNbtHelper.updateTag(stack, tag -> {
                tag.putInt(EventCharm.TAG_EVENT_COUNT, 0);
                if (!factoryCond.isEmpty()) {
                    tag.put(XlEventWitness.TAG_EVENT_COND, factoryCond.copy());
                }
                if (this.extraNbt != null && !this.extraNbt.isEmpty()) {
                    tag.merge(this.extraNbt.copy());
                }
            });
        }
        return stack;
    }

    private ItemStack applyExtra(ItemStack stack) {
        if (this.extraNbt != null && !this.extraNbt.isEmpty()) {
            ItemNbtHelper.updateTag(stack, tag -> tag.merge(this.extraNbt.copy()));
        }
        return stack;
    }

    /** 补全后的变体全 id；没有变体或解析失败时返回 {@code null}。 */
    public ResourceLocation variantId() {
        return this.key == null || this.key.isBlank() ? null : ShopEntryRecipe.qualify(this.key);
    }
}
