package com.xlxyvergil.xlvergilbaubles.shop;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.fragment.RecordFragmentRegistry;
import com.xlxyvergil.xlvergilbaubles.items.RecordFragment;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * 泰辛商店的一条商品：数据包 {@code data/<ns>/recipes/shop/*.json}。
 *
 * <p>字段面与 TaczCurios 的 {@code tcc:shop_entry} 保持一致：
 * {@code item} / {@code variant} / {@code currency} / {@code price}，出货固定 1 件。</p>
 *
 * <p><b>为什么做成 {@link Recipe}</b>：原版 {@code RecipeManager} 会把配方随登录/换维度同步到
 * 客户端，于是「客户端界面显示的商品」与「服务端结算读取的商品」天然是同一份数据，不存在
 * 「看着能买、点下去被拒」；{@code /reload} 也直接生效。</p>
 *
 * <p><b>出货栈现造</b>：变体定义（{@code curio_variants/*.json}）与残片表
 * （{@code record_fragments/*.json}）由各自的重载监听器加载，与配方重载的先后顺序不保证，
 * 所以 {@link #stack()} 每次现造，不在加载期缓存栈。</p>
 */
public class ShopEntryRecipe implements Recipe<Container> {

    private final ResourceLocation id;
    private final Item item;
    /**
     * 可选标识：事件饰品上是变体 id（{@code event_kill}），记录残片上是残片 id（{@code gun_sniper}）。
     * 两者都不带命名空间时按本模组解析。语义由宿主物品类型决定 —— 不额外加字段。
     */
    @Nullable
    private final String variantId;
    private final Item currency;
    private final int price;
    /** JSON {@code nbt} 字段原样写进出货栈，例如商店成品的安装标记。 */
    @Nullable
    private final CompoundTag extraNbt;

    public ShopEntryRecipe(ResourceLocation id, Item item, @Nullable String variantId,
                           Item currency, int price, @Nullable CompoundTag extraNbt) {
        this.id = id;
        this.item = item;
        this.variantId = variantId;
        this.currency = currency;
        this.price = price;
        this.extraNbt = extraNbt == null || extraNbt.isEmpty() ? null : extraNbt.copy();
    }

    public Item item() {
        return this.item;
    }

    @Nullable
    public String variantId() {
        return this.variantId;
    }

    public Item currency() {
        return this.currency;
    }

    public int price() {
        return this.price;
    }

    @Nullable
    public CompoundTag extraNbt() {
        return this.extraNbt == null ? null : this.extraNbt.copy();
    }

    /**
     * 出货栈（数量 1）。
     *
     * <ul>
     *   <li>宿主是记录残片：{@link #variantId} 当作残片 id，走残片表造栈（写 {@code xlvb_fragment}）；</li>
     *   <li>其他宿主带 variantId：走 {@link ItemVariantStacks#of}；</li>
     *   <li>没有 variantId：直接 {@code new ItemStack(item)}（任意普通商品）。</li>
     * </ul>
     *
     * <p>数据缺失时退回宿主本体，保证界面与出货流程都不会拿到空栈。</p>
     */
    public ItemStack stack() {
        ItemStack stack = baseStack();
        if (!stack.isEmpty() && this.extraNbt != null && !this.extraNbt.isEmpty()) {
            com.xlxyvergil.tcclib.util.ItemNbtHelper.updateTag(stack,
                    tag -> tag.merge(this.extraNbt.copy()));
        }
        return stack;
    }

    private ItemStack baseStack() {
        if (this.variantId != null && !this.variantId.isBlank()) {
            if (this.item instanceof RecordFragment) {
                ItemStack fragment = RecordFragmentRegistry.stack(this.variantId);
                if (!fragment.isEmpty()) {
                    return fragment;
                }
            } else {
                ResourceLocation variant = ResourceLocation.tryParse(
                        this.variantId.indexOf(':') >= 0 ? this.variantId
                                : Xlvergilbaubles.MODID + ":" + this.variantId);
                if (variant != null) {
                    ItemStack stack = ItemVariantStacks.of(this.item, variant);
                    if (!stack.isEmpty()) {
                        return stack;
                    }
                }
            }
        }
        return new ItemStack(this.item);
    }

    /** 商店条目只借用配方系统做数据包与同步，不参与合成。 */
    @Override
    public boolean matches(Container container, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(Container container, RegistryAccess access) {
        return stack();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess access) {
        return stack();
    }

    @Override
    public ResourceLocation getId() {
        return this.id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return XlShopRecipes.SHOP_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return XlShopRecipes.SHOP_TYPE.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }
}
