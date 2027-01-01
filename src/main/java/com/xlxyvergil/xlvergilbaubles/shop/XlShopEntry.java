package com.xlxyvergil.xlvergilbaubles.shop;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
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
 * 商店条目（只读视图；权威数据是数据包配方 {@code recipes/shop/*.json}）。
 *
 * <p>{@link #key} 的语义由宿主物品决定，与 {@link ShopEntryRecipe#variantId()} 同口径：
 * 事件改装件是变体全 id，记录残片是残片 id，普通商品为空串。</p>
 *
 * <p>{@link #id} 是配方 id，购买请求就按它发送（与 TaczCurios 同口径）：
 * 客户端与服务端的目录即使排序不同，也不会买错货。</p>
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
        if (this.host == null || this.key == null) {
            return ItemStack.EMPTY;
        }
        // 记录残片：走残片表（写 xlvb_fragment）
        if (this.host instanceof RecordFragment) {
            return applyExtra(RecordFragmentRegistry.stack(this.key));
        }
        // 事件改装件：变体栈 + 出厂条件；event_charm 是 stacksTo(1)
        if (this.host == com.xlxyvergil.xlvergilbaubles.registry.XlItems.EVENT_RECORD.get()) {
            // 数据包 variant 常写裸路径（event_breed）；xlvlib 变体 id 必须带本模组命名空间。
            // 直接 tryParse 会得到 minecraft:event_breed，查不到定义，整行显示成空气。
            ResourceLocation variant = ResourceLocation.tryParse(
                    this.key.indexOf(':') >= 0 ? this.key : Xlvergilbaubles.MODID + ":" + this.key);
            if (variant == null) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = ItemVariantStacks.of(this.host, variant);
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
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
            return stack;
        }
        // 普通商品：直接造栈
        return applyExtra(new ItemStack(this.host));
    }

    private ItemStack applyExtra(ItemStack stack) {
        if (!stack.isEmpty() && this.extraNbt != null && !this.extraNbt.isEmpty()) {
            ItemNbtHelper.updateTag(stack, tag -> tag.merge(this.extraNbt.copy()));
        }
        return stack;
    }
}
