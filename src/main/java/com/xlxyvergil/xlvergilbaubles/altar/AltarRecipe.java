package com.xlxyvergil.xlvergilbaubles.altar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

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
 * <p>不走 {@code Recipe#matches}——祭坛没有容器，真匹配在 {@link #matchesPedestals}
 * 里做。{@code matches} 恒返回 false 是为了让原版配方书不会误认它。</p>
 *
 * <p><b>1.21.1 改写点</b>：</p>
 * <ul>
 *   <li>配方 id 不再由配方持有 —— 外层 {@code RecipeHolder} 提供，因此本类删掉 id 字段，
 *       需要 id 的调用方直接用 {@code RecipeHolder#id()}；</li>
 *   <li>{@code Container} → {@link RecipeInput}，{@code RegistryAccess} → {@link HolderLookup.Provider}；</li>
 *   <li>三件套 {@code fromJson/fromNetwork/toNetwork} → {@link MapCodec} + {@link StreamCodec}。
 *       JSON 解析仍是同一套 Gson 逻辑（{@link ItemReq} 有自定义的「字符串或对象」写法，
 *       码表组合器表达不了），因此 {@code decode} 先把码表的 map 转成 {@link JsonOps}
 *       的 {@link JsonObject} 再走原解析路径；</li>
 *   <li>{@code ItemStack#getTag/setTag} → tcclib {@link ItemNbtHelper}。</li>
 * </ul>
 */
public class AltarRecipe implements Recipe<RecipeInput> {

    private final List<ItemReq> ingredients;
    private final ItemStack result;
    @Nullable
    private final ResourceLocation advancement;
    /**
     * 祭坛自己那个槽里必须放的东西。
     *
     * <p>这是"把某件东西处理成另一件"的入口：源物品放祭坛、材料放基座。
     * 产物要带源物品的 NBT 时由 {@link #assembleWithTarget} 负责继承。</p>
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
    public AltarRecipe(List<ItemReq> ingredients, ItemStack result,
                       @Nullable ResourceLocation advancement,
                       @Nullable ItemReq target, boolean requireOwner) {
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
        // 1.21 的服务端进度表只按 id 线性查，没有 1.20.1 的 getAdvancement(ResourceLocation)
        net.minecraft.advancements.AdvancementHolder found = null;
        for (net.minecraft.advancements.AdvancementHolder holder
                : serverPlayer.server.getAdvancements().getAllAdvancements()) {
            if (holder.id().equals(advancement)) {
                found = holder;
                break;
            }
        }
        if (found == null) {
            return false;
        }
        return serverPlayer.getAdvancements().getOrStartProgress(found).isDone();
    }

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    /**
     * 组装产物 —— 祭坛唯一实际使用的入口。
     *
     * <p>产物由 {@code result} 完整定义。产物<b>无条件继承目标物的 NBT</b>，再用
     * {@code result} 里的键覆盖。</p>
     *
     * <p>不设开关：target 是崩坏结晶时继承到的是一个空标签（结晶本身无状态），等于没继承；
     * target 是饰品本体时继承到的是绑定 UUID、击杀计数、精炼等级这些必须留住的东西。
     * 没有哪种情况下"继承"会带来错误结果，所以没必要让配方作者去选。</p>
     *
     * <p>产物物品由 {@code result} 决定，NBT 从 target 来 —— 即使两者不是同一个
     * 物品也照此处理，语义是"把 A 交给祭坛，得到带 A 痕迹的 B"。</p>
     */
    public ItemStack assembleWithTarget(ItemStack targetStack, HolderLookup.Provider registries) {
        ItemStack shell = result.copy();
        shell.setCount(1);

        if (targetStack.isEmpty()) {
            return shell;
        }

        CompoundTag merged = ItemNbtHelper.getTag(targetStack).copy();
        CompoundTag shellTag = ItemNbtHelper.getTag(shell);
        if (!shellTag.isEmpty()) {
            merged.merge(shellTag.copy());   // ① 身份：产物显式写的键最高优先
        }
        merged.remove("Damage");            // ② 伤病：进化即修复，耐久清零

        // 换物品：变体系统靠 item + tcc_variant 两级定位，只改 NBT 是不够的。
        // 1.21.1 起自定义 NBT 在 minecraft:custom_data 组件里，必须走 updateTag 写回。
        ItemStack out = new ItemStack(shell.getItem(), 1);
        CompoundTag written = merged;
        ItemNbtHelper.updateTag(out, custom -> custom.merge(written));
        return out;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        // 展示用：产物常常只写 item + eventCond（变体由祭坛槽里那件饰品继承），
        // 裸栈在 JEI / 界面上会显示「数据缺失，此物品无效」，这里补一个合法变体再返回。
        // 真实合成走 assembleWithTarget，不受影响。
        ItemStack display = com.xlxyvergil.xlvergilbaubles.variant.VariantDisplay
                .displayStack(result.getItem(), ItemNbtHelper.getTag(result));
        display.setCount(result.getCount());
        return display;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return XlAltarRecipes.ALTAR_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return XlAltarRecipes.ALTAR_TYPE.get();
    }

    // ---------------------------------------------------------------- 序列化

    public static class Serializer implements RecipeSerializer<AltarRecipe> {

        /**
         * 码表：解码时把整张 map 转回 {@link JsonObject}，交给与 1.20.1 同一套 Gson 解析。
         *
         * <p>{@code keys} 为空、{@code encode} 原样返回 —— 祭坛配方只被读取（数据包 → 服务端），
         * 没有回写路径，因此不需要可逆的编码器。</p>
         */
        public static final MapCodec<AltarRecipe> CODEC = new MapCodec<>() {
            @Override
            public <T> DataResult<AltarRecipe> decode(DynamicOps<T> ops, MapLike<T> input) {
                try {
                    JsonElement element = ops.convertTo(JsonOps.INSTANCE, ops.createMap(input.entries()));
                    return DataResult.success(fromJson(element.getAsJsonObject()));
                } catch (RuntimeException e) {
                    return DataResult.error(() -> String.valueOf(e.getMessage()));
                }
            }

            @Override
            public <T> RecordBuilder<T> encode(AltarRecipe input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                return prefix;
            }

            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.empty();
            }
        };

        public static final StreamCodec<RegistryFriendlyByteBuf, AltarRecipe> STREAM_CODEC =
                StreamCodec.of(Serializer::toNetwork, Serializer::fromNetwork);

        /**
         * JSON → 配方。字段与本模组 1.20.1 版一致（ingredients / result / advancement /
         * target / require_owner），仅 {@code result} 走 1.21 的原生写法
         * {@code {"id":..,"count":..,"components":..}}（{@link ItemStack#CODEC}）。
         *
         * <p>数据包里的自定义 NBT 一律落在 {@code minecraft:custom_data} 组件下 ——
         * 与 {@link ItemNbtHelper} 同一条路径，所以 {@code tag.getInt(...)} 这类读取代码
         * 在 1.20.1 / 1.21.1 两边写法一致。</p>
         */
        public static AltarRecipe fromJson(JsonObject json) {
            JsonArray arr = GsonHelper.getAsJsonArray(json, "ingredients");
            List<ItemReq> ingredients = new ArrayList<>();
            for (int i = 0; i < arr.size(); i++) {
                ingredients.add(ItemReq.fromJson(arr.get(i)));
            }
            if (ingredients.isEmpty()) {
                throw new IllegalArgumentException("祭坛配方没有任何 ingredients");
            }
            if (ingredients.size() > AltarLayout.SLOT_COUNT) {
                throw new IllegalArgumentException("祭坛配方材料数 "
                        + ingredients.size() + " 超过 " + AltarLayout.SLOT_COUNT + " 个基座");
            }
            JsonObject resultJson = GsonHelper.getAsJsonObject(json, "result");
            ItemStack result = ItemStack.CODEC.parse(JsonOps.INSTANCE, resultJson)
                    .result()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "祭坛配方的 result 无法解析: " + resultJson));
            ResourceLocation adv = json.has("advancement")
                    ? ResourceLocation.tryParse(GsonHelper.getAsString(json, "advancement"))
                    : null;
            // 目标物必填：祭坛的工作方式是"把一样东西处理成另一样"，
            // 没有目标物的配方等于凭空产出，不允许存在。
            if (!json.has("target")) {
                throw new IllegalArgumentException("祭坛配方必须有 target");
            }
            ItemReq target = ItemReq.fromJson(json.get("target"));

            boolean requireOwner = GsonHelper.getAsBoolean(json, "require_owner", false);

            return new AltarRecipe(ingredients, result, adv, target, requireOwner);
        }

        public static AltarRecipe fromNetwork(RegistryFriendlyByteBuf buf) {
            int count = buf.readVarInt();
            List<ItemReq> ingredients = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                ingredients.add(ItemReq.fromNetwork(buf));
            }
            ItemStack result = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            ResourceLocation adv = buf.readBoolean() ? buf.readResourceLocation() : null;
            ItemReq target = buf.readBoolean() ? ItemReq.fromNetwork(buf) : null;
            boolean requireOwner = buf.readBoolean();
            return new AltarRecipe(ingredients, result, adv, target, requireOwner);
        }

        public static void toNetwork(RegistryFriendlyByteBuf buf, AltarRecipe recipe) {
            buf.writeVarInt(recipe.ingredients.size());
            for (ItemReq req : recipe.ingredients) {
                req.toNetwork(buf);
            }
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, recipe.result);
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

        @Override
        public MapCodec<AltarRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AltarRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
