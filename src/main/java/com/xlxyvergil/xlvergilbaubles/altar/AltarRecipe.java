package com.xlxyvergil.xlvergilbaubles.altar;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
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
 * <p>匹配规则：</p>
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



    /**
     * 目标物必须绑定给「触发仪式的那个人」。
     *
     * <p>开这个开关时，配方会去读目标物的 {@code BoundPlayer}，和当前操作者比对；
     * 不相等就拒绝开始（并在放入/启动两处各判一次）。用于「别人打出来的饰品不能替你升级」。</p>
     */
    private final boolean requireOwner;


    /** 配方的构造器。 */
    public AltarRecipe(ResourceLocation id, List<ItemReq> ingredients,
                       ItemStack result, @Nullable ResourceLocation advancement,
                       @Nullable ItemReq target, boolean requireOwner) {
        this.id = id;
        this.ingredients = ingredients;
        this.result = result;
        this.advancement = advancement;
        this.target = target;
        this.requireOwner = requireOwner;
    }

    public boolean requireOwner() {
        return requireOwner;
    }

    /**
     * 原版接口要求返回 {@code Ingredient}，真实要求是 {@link ItemReq}（物品 + NBT 子集）。
     *
     * <p>这里只把物品这一层转成 {@code Ingredient.of(item)}，仅供 JEI 之类的原版配方查询显示；
     * 祭坛匹配走 {@link #matchesPedestals}，不经过这个列表。</p>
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
     * 组装产物 —— 祭坛唯一实际使用的入口。
     *
     * <p>产物由 {@code result} 完整定义：{@code item} / {@code count} / {@code nbt}，
     * 写法同原版 {@code crafting_shaped}，{@code result.nbt} 走 {@code ShapedRecipe.itemStackFromJson}。</p>
     *
     * <p>产物<b>无条件继承目标物的 NBT</b>，再用 {@code result.nbt} 里的键覆盖。</p>
     *
     * <p>不设开关：这个行为对两种配方形态都成立。target 是崩坏结晶时继承到的是
     * 一个空标签（结晶本身无状态），等于没继承；target 是饰品本体时继承到的是
     * 绑定 UUID、击杀计数、精炼等级这些必须留住的东西。没有哪种情况下"继承"
     * 会带来错误结果，所以没必要让配方作者去选。</p>
     *
     * <p>产物物品由 {@code result.item} 决定，NBT 从 target 来 —— 即使两者不是同一个
     * 物品也照此处理，语义是"把 A 交给祭坛，得到带 A 痕迹的 B"。</p>
     */
    public ItemStack assembleWithTarget(ItemStack targetStack, RegistryAccess access) {
        ItemStack shell = result.copy();
        shell.setCount(1);

        if (targetStack.isEmpty()) {
            return shell;
        }

        net.minecraft.nbt.CompoundTag merged = targetStack.hasTag()
                ? targetStack.getTag().copy()
                : new net.minecraft.nbt.CompoundTag();
        Xlvergilbaubles.LOGGER.warn("[altar] assemble shell.nbt={} target.nbt={}",
                shell.getTag(), targetStack.getTag());
        if (shell.hasTag()) {
            merged.merge(shell.getTag());   // ① 身份：产物显式写的键最高优先
        }
        merged.remove("Damage");            // ② 伤病：进化即修复，耐久清零

        // 换物品：变体系统靠 item + tcc_variant 两级定位，只改 NBT 是不够的。
        //
        // 这里**不能**用 new ItemStack(item, 1, merged)：Forge 的三参构造器把第三个参数
        // 写进了 capNBT（capability 容器），而 ItemStack#getTag() 读的是 tag 字段，
        // 两者不是同一个字段 —— 结果就是产物明明有 NBT，getTag() 却返回 null。
        // 必须先构造空栈再 setTag。
        ItemStack out = new ItemStack(shell.getItem(), 1);
        out.setTag(merged);
        Xlvergilbaubles.LOGGER.warn("[altar] assembled merged={} out.nbt={}", merged, out.getTag());
        return out;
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
            Xlvergilbaubles.LOGGER.warn("[altar] 解析配方 {} result={} nbt={} json={}",
                    id, result, result.getTag(), json.get("result"));
            ResourceLocation adv = json.has("advancement")
                    ? new ResourceLocation(GsonHelper.getAsString(json, "advancement"))
                    : null;
            // 目标物必填：祭坛的工作方式是"把一样东西处理成另一样"，
            // 没有目标物的配方等于凭空产出，不允许存在。
            if (!json.has("target")) {
                throw new JsonParseException("祭坛配方必须有 target：" + id);
            }
            ItemReq target = ItemReq.fromJson(json.get("target"));

            boolean requireOwner = GsonHelper.getAsBoolean(json, "require_owner", false);

            return new AltarRecipe(id, ingredients, result, adv, target, requireOwner);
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

            boolean requireOwner = buf.readBoolean();
            return new AltarRecipe(id, ingredients, result, adv, target, requireOwner);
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

            buf.writeBoolean(recipe.requireOwner);
        }
    }
}
