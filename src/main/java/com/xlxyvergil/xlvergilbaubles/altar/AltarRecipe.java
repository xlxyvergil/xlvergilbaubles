package com.xlxyvergil.xlvergilbaubles.altar;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 祭坛配方：12 个基座上的物品集合 → 一件产物。
 *
 * <p>匹配规则（沿用 Goety 的核心不变式）：</p>
 * <ol>
 *   <li><b>数量严格相等</b>——材料 3 个就必须恰好 3 个基座有物品，多摆一个无关物品不触发；</li>
 *   <li><b>集合匹配</b>——顺序无关，同一个 Ingredient 匹配一个物品，每个物品只用一次；</li>
 *   <li>材料数可以少于 12，低阶配方不必摆满一圈。</li>
 * </ol>
 *
 * <p>不走 {@code Recipe#matches(Container)}——祭坛没有容器，真匹配在
 * {@link #matchesPedestals} 里做。{@code matches} 恒返回 false 是为了让
 * 原版配方书不会误认它。</p>
 */
public class AltarRecipe implements Recipe<Container> {

    private final ResourceLocation id;
    private final List<ItemReq> ingredients;
    private final ItemStack result;
    @Nullable
    private final ResourceLocation advancement;
    /**
     * 祭坛自己那个槽里必须放的东西。可省略 —— 不写就是"不看目标槽"。
     *
     * <p>这是"把某件东西处理成另一件"的入口：源物品放祭坛、材料放基座。
     * 产物要带源物品的 NBT 时，配方 result 里写 {@code {"type":"xlvergilbaubles:copy_target"}}
     * 之类的占位，由 {@link #assemble} 处理。</p>
     */
    @Nullable
    private final ItemReq target;


    /** 产物是否继承祭坛槽里目标物的 NBT。默认 false。 */
    private final boolean inheritTarget;

    /**
     * 目标物必须绑定给「触发仪式的那个人」。
     *
     * <p>开这个开关时，配方会去读目标物的 {@code BoundPlayer}，和当前操作者比对；
     * 不相等就拒绝开始（并在放入/启动两处各判一次）。用于「别人打出来的饰品不能替你升级」。</p>
     */
    private final boolean requireOwner;


    /** 配方的构造器。{@code resultAdvancement} 已移除 —— 成就不再由配方发。 */
    public AltarRecipe(ResourceLocation id, List<ItemReq> ingredients,
                       ItemStack result, @Nullable ResourceLocation advancement,
                       @Nullable ItemReq target,
                       boolean inheritTarget, boolean requireOwner) {
        this.id = id;
        this.ingredients = ingredients;
        this.result = result;
        this.advancement = advancement;
        this.target = target;
        this.inheritTarget = inheritTarget;
        this.requireOwner = requireOwner;
    }

    public boolean requireOwner() {
        return requireOwner;
    }

    /**
     * 原版接口要求返回 {@code Ingredient}，但我们的真实要求是 {@link ItemReq}（物品 + NBT 子集）。
     *
     * <p>这里只把物品这一层转成 {@code Ingredient.of(item)}，<b>仅供 JEI 之类的原版配方查询
     * 显示用</b>；祭坛的真正匹配走 {@link #matchesPedestals}，不需要也不应该经过这个列表。</p>
     */
    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        for (ItemReq req : ingredients) {
            list.add(Ingredient.of(req.item()));
        }
        return list;
    }

    /** 原始要求列表（含 NBT 条件），祭坛匹配用这个。 */
    public List<ItemReq> rawIngredients() {
        return ingredients;
    }

    public ItemStack getResult() {
        return result;
    }

    @Nullable
    public ResourceLocation getAdvancement() {
        return advancement;
    }

    @Nullable
    public ItemReq getTarget() {
        return target;
    }

    /**
     * 祭坛槽的匹配。没写 {@code target} 的配方要求祭坛槽为空。
     */
    public boolean matchesTarget(ItemStack stack) {
        if (target == null) {
            return stack.isEmpty();
        }
        return target.test(stack);
    }

    /**
     * 真正的匹配：基座上非空的物品必须和材料表一一对应。
     *
     * @param filled 已放物品的基座
     */
    public boolean matchesPedestals(List<AltarPedestals.Slot> filled) {
        if (filled.size() != ingredients.size()) {
            return false;
        }
        boolean[] used = new boolean[filled.size()];
        for (ItemReq req : ingredients) {
            boolean hit = false;
            for (int i = 0; i < filled.size(); i++) {
                if (!used[i] && req.test(filled.get(i).stack())) {
                    used[i] = true;
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                return false;
            }
        }
        return true;
    }

    /** 进阶门：需要玩家已达成指定成就。没写 advancement 的配方不受限。 */
    public boolean advancementMet(Player player) {
        if (advancement == null) {
            return true;
        }
        // 进度只存在于服务端玩家身上，客户端 Player 直接判否
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
            return false;
        }
        var adv = serverPlayer.server.getAdvancements().getAdvancement(advancement);
        if (adv == null) {
            return false;
        }
        return serverPlayer.getAdvancements().getOrStartProgress(adv).isDone();
    }

    @Override
    public boolean matches(Container container, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(Container container, RegistryAccess access) {
        return result.copy();
    }

    /**
     * 带目标物的产物组装 —— 祭坛唯一实际使用的入口。
     *
     * <p>三步：</p>
     * <ol>
     *   <li>{@code inheritTarget = true} 时以目标物为底板（保留绑定键、计数、附魔等）；</li>
     *   <li>把 {@code result} 的物品换成配方指定的那件（变体系统只认 item + tcc_variant）；</li>
     *   <li>然后用 {@code result.nbt} 覆盖 —— 产物自己是完整的，不靠外部补丁。</li>
     * </ol>
     *
     * <p>不继承时直接用 {@code result.copy()}，行为和之前一致。</p>
     */
    /**
     * 组装产物。
     *
     * <p>产物由 {@code result} 完整定义 —— {@code item} / {@code count} / {@code nbt} 三件套，
     * 和原版 {@code crafting_shaped} 的写法完全一致。{@code result.nbt} 走
     * {@code ShapedRecipe.itemStackFromJson}，它本身就支持 {@code nbt} 键。</p>
     *
     * <p>{@code inherit_target = true} 时，先把祭坛槽里那件物品的 NBT 当底，
     * 再用 {@code result.nbt} 覆盖 —— 这样绑定信息、击杀计数之类的东西能带到新形态上，
     * 而变体键由配方显式指定。</p>
     */
    public ItemStack assembleWithTarget(ItemStack targetStack, RegistryAccess access) {
        ItemStack shell = result.copy();
        shell.setCount(1);

        if (!inheritTarget || targetStack.isEmpty()) {
            return shell;
        }

        net.minecraft.nbt.CompoundTag merged = targetStack.hasTag()
                ? targetStack.getTag().copy()
                : new net.minecraft.nbt.CompoundTag();
        if (shell.hasTag()) {
            merged.merge(shell.getTag());   // 产物显式写的键优先
        }
        // 换物品：变体系统靠 item + tcc_variant 两级定位，只改 NBT 是不够的
        return new ItemStack(shell.getItem(), 1, merged);
    }

    @Nullable


    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess access) {
        return result;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return XlAltarRecipes.ALTAR_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return XlAltarRecipes.ALTAR_TYPE.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static class Serializer implements RecipeSerializer<AltarRecipe> {

        @Override
        public AltarRecipe fromJson(ResourceLocation id, JsonObject json) {
            JsonArray arr = GsonHelper.getAsJsonArray(json, "ingredients");
            List<ItemReq> ingredients = new ArrayList<>();
            for (int i = 0; i < arr.size(); i++) {
                ingredients.add(ItemReq.fromJson(arr.get(i)));
            }
            if (ingredients.isEmpty()) {
                throw new IllegalArgumentException("祭坛配方 " + id + " 没有任何 ingredients");
            }
            if (ingredients.size() > AltarLayout.SLOT_COUNT) {
                throw new IllegalArgumentException("祭坛配方 " + id + " 材料数 "
                        + ingredients.size() + " 超过 " + AltarLayout.SLOT_COUNT + " 个基座");
            }
            ItemStack result = net.minecraft.world.item.crafting.ShapedRecipe
                    .itemStackFromJson(GsonHelper.getAsJsonObject(json, "result"));
            ResourceLocation adv = json.has("advancement")
                    ? new ResourceLocation(GsonHelper.getAsString(json, "advancement"))
                    : null;
            ItemReq target = json.has("target")
                    ? ItemReq.fromJson(json.get("target"))
                    : null;

            boolean inherit = GsonHelper.getAsBoolean(json, "inherit_target", false);
            boolean requireOwner = GsonHelper.getAsBoolean(json, "require_owner", false);

            return new AltarRecipe(id, ingredients, result, adv, target, inherit, requireOwner);
        }

        @Nullable
        @Override
        public AltarRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            int count = buf.readVarInt();
            List<ItemReq> ingredients = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                ingredients.add(ItemReq.fromNetwork(buf));
            }
            ItemStack result = buf.readItem();
            ResourceLocation adv = buf.readBoolean() ? buf.readResourceLocation() : null;
            ItemReq target = buf.readBoolean() ? ItemReq.fromNetwork(buf) : null;

            boolean inherit = buf.readBoolean();
            boolean requireOwner = buf.readBoolean();
            return new AltarRecipe(id, ingredients, result, adv, target, inherit, requireOwner);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, AltarRecipe recipe) {
            buf.writeVarInt(recipe.ingredients.size());
            for (ItemReq req : recipe.ingredients) {
                req.toNetwork(buf);
            }
            buf.writeItem(recipe.result);
            if (recipe.advancement != null) {
                buf.writeBoolean(true);
                buf.writeResourceLocation(recipe.advancement);
            } else {
                buf.writeBoolean(false);
            }
            if (recipe.target != null) {
                buf.writeBoolean(true);
                recipe.target.toNetwork(buf);
            } else {
                buf.writeBoolean(false);
            }

            buf.writeBoolean(recipe.inheritTarget);
            buf.writeBoolean(recipe.requireOwner);
        }
    }
}
