package com.xlxyvergil.xlvergilbaubles.recipe;

import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;
import com.xlxyvergil.xlvergilbaubles.util.CollapseCrystalData;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 崩坏结晶合成：1 个结晶 + 若干同组素材饰品 → 记录进度（按素材去重）；集满 12 种产出终章饰品。
 *
 * <p><b>为什么是无参 {@link CustomRecipe}：</b>配方 JSON 里没有任何字段，判定完全靠类里的逻辑；
 * 一次投入几件素材、素材是哪 12 种都由 tag 决定，用 shaped/shapeless 表达不出来。</p>
 *
 * <p><b>产物为什么必须 {@link VariantStacks#of}：</b>新工程 26 个物品是「系列宿主 + NBT 变体」，
 * 终章 {@code zhen_wo} / {@code heiyuan_baihua} 只是宿主物品的一个变体；裸 {@code new ItemStack(item)}
 * 得到的是没有变体 NBT 的空壳（无稀有度、无模型、无槽位），玩家拿到手是蓝紫方块。</p>
 *
 * <p><b>安全分支：</b>变体定义来自数据包，理论上可能缺失（数据包写错 / 被别的包过滤）。此时
 * {@code VariantStacks.of} 返回 {@code EMPTY}；绝不能「素材被消耗、结果槽空着」，所以把进度回退到
 * {@code REQUIRED_COUNT - 1} 并退还结晶 —— 玩家损失一件素材，但结晶仍可再次合成，不会变成死物品。</p>
 */
public class CollapseCrystalCraftRecipe extends CustomRecipe {

    /** 真我组终章的变体 id。 */
    private static final String TRUE_SELF_VARIANT = "zhen_wo";
    /** 黑渊白花组终章的变体 id。 */
    private static final String HEIYUAN_VARIANT = "heiyuan_baihua";

    public CollapseCrystalCraftRecipe(ResourceLocation id) {
        super(id, CraftingBookCategory.MISC);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        ItemStack crystal = ItemStack.EMPTY;
        List<ItemStack> materials = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (CollapseCrystalData.isCrystal(stack)) {
                // 结果槽的产物由 (水晶 NBT + 本组 12 种素材) 唯一决定，两颗水晶说不清用哪份 NBT
                if (!crystal.isEmpty()) {
                    return false;
                }
                crystal = stack;
            } else if (CollapseCrystalData.groupOf(stack) != null) {
                materials.add(stack);
            } else {
                // 有不认识的物品：合成台里放杂物不该命中本配方
                return false;
            }
        }
        if (crystal.isEmpty() || materials.isEmpty()) {
            return false;
        }

        CollapseCrystalData.Group group = CollapseCrystalData.groupOf(materials.get(0));
        if (group == null) {
            return false;
        }
        // 素材必须同组，不允许真我/黑渊混搭（两组各自 12 种，混搭会让计数永远到不了 12）
        for (int i = 1; i < materials.size(); i++) {
            if (CollapseCrystalData.groupOf(materials.get(i)) != group) {
                return false;
            }
        }

        // 已锁定组的结晶只能与该组素材合成
        CollapseCrystalData.Group bound = CollapseCrystalData.getBoundGroup(crystal);
        if (bound != null && bound != group) {
            return false;
        }

        // 至少要有一个「本组还没记录过」的素材，否则合成只是白吞素材
        for (ItemStack material : materials) {
            if (!CollapseCrystalData.isRecorded(crystal, group, material.getItem())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess registryAccess) {
        ItemStack crystal = ItemStack.EMPTY;
        List<ItemStack> materials = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (CollapseCrystalData.isCrystal(stack)) {
                crystal = stack;
            } else if (CollapseCrystalData.groupOf(stack) != null) {
                materials.add(stack);
            }
        }
        if (crystal.isEmpty() || materials.isEmpty()) {
            return ItemStack.EMPTY;
        }
        CollapseCrystalData.Group group = CollapseCrystalData.groupOf(materials.get(0));
        if (group == null) {
            return ItemStack.EMPTY;
        }
        CollapseCrystalData.Group bound = CollapseCrystalData.getBoundGroup(crystal);
        if (bound != null && bound != group) {
            return ItemStack.EMPTY;
        }

        ItemStack updated = crystal.copy();
        updated.setCount(1);
        // 首次合成锁定组别（旧逻辑：锁定后另一组就再也记不进去了）
        if (bound == null) {
            CollapseCrystalData.bindGroup(updated, group);
        }
        for (ItemStack material : materials) {
            CollapseCrystalData.record(updated, group, material.getItem());
        }

        int recorded = CollapseCrystalData.getRecordedCount(updated, group);
        if (recorded < CollapseCrystalData.REQUIRED_COUNT) {
            return updated;
        }

        ItemStack product = VariantStacks.of(hostFor(group), variantFor(group));
        if (!product.isEmpty()) {
            return product;
        }

        // 变体定义缺失：不吞素材、也不交出空结果，进度回退一个以免结晶卡死在「已满但不能换」的状态
        Xlvergilbaubles.LOGGER.warn(
                "崩坏结晶合成：终章变体 {} 解析失败（数据包缺失 curio_variants 定义？），"
                        + "本次合成回退还结晶并把进度停在 {}/{}",
                variantFor(group), CollapseCrystalData.REQUIRED_COUNT - 1,
                CollapseCrystalData.REQUIRED_COUNT);
        ItemStack fallback = crystal.copy();
        fallback.setCount(1);
        if (CollapseCrystalData.getBoundGroup(fallback) == null) {
            CollapseCrystalData.bindGroup(fallback, group);
        }
        for (ItemStack material : materials) {
            if (CollapseCrystalData.getRecordedCount(fallback, group)
                    >= CollapseCrystalData.REQUIRED_COUNT - 1) {
                break;
            }
            CollapseCrystalData.record(fallback, group, material.getItem());
        }
        return fallback;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        // 最少也要 1 水晶 + 1 素材；2×1 是能装下两者的最小网格
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return XlRecipes.COLLAPSE_CRYSTAL_CRAFT.get();
    }

    /** 水晶与全部素材都被消耗：结果槽里的记录后结晶本身就是「剩下的东西」，不能再返还输入。 */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer container) {
        return NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
    }

    private static net.minecraft.world.item.Item hostFor(CollapseCrystalData.Group group) {
        return group == CollapseCrystalData.Group.TRUE_SELF
                ? XlItems.ZHEN_WO.get()
                : XlItems.HEIYUAN_BAIHUA.get();
    }

    /** 变体 id 统一带命名空间：{@code VariantStacks#of} 允许裸路径唯一匹配，但跨库同 id 时会歧义。 */
    private static String variantFor(CollapseCrystalData.Group group) {
        return Xlvergilbaubles.id(group == CollapseCrystalData.Group.TRUE_SELF
                ? TRUE_SELF_VARIANT
                : HEIYUAN_VARIANT).toString();
    }
}
