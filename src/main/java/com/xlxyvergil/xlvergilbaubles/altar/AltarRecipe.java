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
import com.xlxyvergil.tcclib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.event.XlEventWitness;
import com.xlxyvergil.xlvergilbaubles.event.XlvbEventCounter;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventCondition;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
 * <p><b>copy_target 动态产物</b>：{@code "result": {"type": "xlvergilbaubles:copy_target"}}
 * （可选 {@code count}，默认 1；可选 {@code components}）。产物物品 = <b>实际匹配到的目标槽
 * 物品</b>，数量按 {@code count}，组件继承走 {@link #assembleWithTarget} 的全组件路径。
 * <b>附魔语义：产出=输入物本体，只多附魔</b> —— 配方作者在 {@code components} 里声明的附魔等
 * 内容照旧最高优先覆盖，本模组<b>不做任何等级上限/互斥管理</b>。没有 {@code target} 的配方
 * 不允许 copy_target（构造期中文报错）。静态 result 写法行为一字不改。</p>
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

    /** 动态产物的 result.type 值：产物物品由实际目标槽物品决定。 */
    public static final String COPY_TARGET_TYPE = Xlvergilbaubles.MODID + ":copy_target";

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

    /**
     * copy_target 动态产物标志。true 时 {@link #result} 只是占位壳
     * （BARRIER + 作者显式组件 + count），产物物品在组装/展示时由目标槽决定。
     */
    private final boolean copyTarget;

    /** 配方的构造器（静态产物，行为与旧版完全一致）。 */
    public AltarRecipe(List<ItemReq> ingredients, ItemStack result,
                       @Nullable ResourceLocation advancement,
                       @Nullable ItemReq target, boolean requireOwner) {
        this(ingredients, result, advancement, target, requireOwner, false);
    }

    /** 配方的构造器；{@code copyTarget=true} 时产物物品由目标槽决定，必须搭配 target。 */
    public AltarRecipe(List<ItemReq> ingredients, ItemStack result,
                       @Nullable ResourceLocation advancement,
                       @Nullable ItemReq target, boolean requireOwner, boolean copyTarget) {
        if (copyTarget && target == null) {
            throw new IllegalArgumentException("copy_target 动态产物必须搭配 target：没有目标物就没有产物物品");
        }
        this.ingredients = ingredients;
        this.result = result;
        this.advancement = advancement;
        this.target = target;
        this.requireOwner = requireOwner;
        this.copyTarget = copyTarget;
    }

    /** 玩家绑定已移除：祭坛合成不再要求目标物绑定到操作者（旧 require_owner 字段仅保留网络/数据占位，始终视为 false）。 */
    public boolean requireOwner() {
        return false;
    }

    /** 是否 copy_target 动态产物（产物物品 = 实际目标槽物品）。 */
    public boolean isCopyTarget() {
        return copyTarget;
    }

    /**
     * 原版接口要求返回 {@code Ingredient}，真实要求是 {@link ItemReq}（物品 + NBT 子集）。
     *
     * <p>这里只把物品/标签这一层转成 {@code Ingredient}（单物品 {@code Ingredient.of(item)}，
     * 标签 {@code Ingredient.of(tag)}），仅供 JEI 之类的原版配方查询显示；
     * 祭坛匹配走 {@link #matchesPedestals}，不经过这个列表。</p>
     */
    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        for (ItemReq req : ingredients) {
            list.add(req.toItemIngredient());
        }
        return list;
    }

    /** 原始要求列表（含 NBT 条件），祭坛匹配用这个。 */
    public List<ItemReq> rawIngredients() {
        return ingredients;
    }

    /**
     * 静态产物栈。<b>copy_target 配方返回的是占位壳</b>（BARRIER + 作者组件 + count），
     * 仅供序列化与组装内部使用；给玩家看的展示栈请走 {@link #getResultItem}。
     */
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
        return target.test(stack) && (!isEventInscription() || canInscribe(stack));
    }

    /** 有目标物、且产物声明了事件条件的配方是一次性刻印，不走目标数据继承。 */
    private boolean isEventInscription() {
        return target != null && result.getItem() instanceof EventCharm
                && ItemNbtHelper.getTag(result).contains(XlEventWitness.TAG_EVENT_COND);
    }

    private boolean canInscribe(ItemStack stack) {
        if (!(stack.getItem() instanceof EventCharm)
                || ItemNbtHelper.getTag(stack).contains(XlEventWitness.TAG_EVENT_COND)) {
            return false;
        }
        ResourceLocation variant = XlvbEventCounter.variantIdOf(stack);
        String type = XlEventVariantDefinition.eventTypeOf(variant);
        if (type == null || !Xlvergilbaubles.id("event_" + type).equals(variant)) {
            return false;
        }
        CompoundTag conditionTag = ItemNbtHelper.getTag(result).getCompound(XlEventWitness.TAG_EVENT_COND);
        XlEventCondition condition = XlEventCondition.fromNbt(conditionTag);
        if (condition.isEmpty()) {
            return false;
        }
        // 只让能够复核该条件的事件类型使用配方，避免给不读条件的生活事件刻印。
        return switch (type) {
            case "kill" -> condition.gunTypes().isEmpty();
            case "gunkill", "headshot" -> true;
            case "dimension_visit" -> condition.dimension() != null && conditionTag.size() == 1;
            default -> false;
        };
    }

    /**
     * 真正的匹配：基座上非空的物品必须和材料表一一对应。
     *
     * <p>用增广路求最大二分匹配：只要「材料需求 ↔ 已放基座」之间存在一个一一对应的
     * 完美匹配就接受，因此结果与材料顺序、基座摆放顺序无关，每个基座最多分配给一条需求。
     * 不处理「材料完全相同但产物不同」的配方之间的歧义（那由配方选择逻辑决定）。</p>
     *
     * @param filled 已放物品的基座
     */
    public boolean matchesPedestals(List<AltarPedestals.Slot> filled) {
        if (filled.size() != ingredients.size()) {
            return false;
        }
        int count = filled.size();
        boolean[][] canUse = new boolean[count][count];
        for (int reqIndex = 0; reqIndex < count; reqIndex++) {
            ItemReq req = ingredients.get(reqIndex);
            for (int slot = 0; slot < count; slot++) {
                canUse[reqIndex][slot] = req.test(filled.get(slot).stack());
            }
        }
        return PedestalMatcher.hasPerfectMatching(canUse);
    }

    /**
     * 纯 Java 的二分图匹配核心：左侧是材料需求，右侧是基座，{@code canUse[r][s]} 表示
     * 第 r 条需求能接受第 s 个基座上的物品。用 Kuhn 增广路求最大匹配 —— 匹配是否存在与
     * 行/列枚举顺序无关，每个基座在匹配里最多占用一次。
     *
     * <p>{@link AltarDiagnostics} 复用同一个 {@link #maximumMatching(boolean[][])} 结果来
     * 判断哪些需求缺失、哪些基座多余，保证「匹配判定」与「失败提示」不会各说各话。</p>
     *
     * <p>故意做成不引用任何 Minecraft 类型的静态嵌套类：零依赖自测可以在没有游戏运行时的
     * 测试 classpath 上直接验证算法本身；真实 JSON / ItemReq 的端到端验证由测试类在
     * Minecraft bootstrap 下完成。</p>
     */
    static final class PedestalMatcher {

        private PedestalMatcher() {
        }

        /**
         * 对任意 {@code reqCount × slotCount} 兼容矩阵求最大匹配，返回每条需求分到的基座下标；
         * 没匹配上的需求为 {@code -1}。同一个基座至多分配给一条需求。
         */
        static int[] maximumMatching(boolean[][] canUse) {
            int reqCount = canUse.length;
            int slotCount = reqCount == 0 ? 0 : canUse[0].length;
            int[] slotOwner = new int[slotCount];
            java.util.Arrays.fill(slotOwner, -1);
            for (int reqIndex = 0; reqIndex < reqCount; reqIndex++) {
                // 每条需求各找一次增广路：已占用的基座可通过重排让给更合适的需求。
                augment(reqIndex, new boolean[slotCount], slotOwner, canUse, slotCount);
            }
            int[] reqToSlot = new int[reqCount];
            java.util.Arrays.fill(reqToSlot, -1);
            for (int slot = 0; slot < slotCount; slot++) {
                if (slotOwner[slot] != -1) {
                    reqToSlot[slotOwner[slot]] = slot;
                }
            }
            return reqToSlot;
        }

        static boolean hasPerfectMatching(boolean[][] canUse) {
            int[] reqToSlot = maximumMatching(canUse);
            for (int slot : reqToSlot) {
                if (slot == -1) {
                    return false;
                }
            }
            return true;
        }

        /**
         * 为 {@code reqIndex} 找一条到达空闲基座的交错路，沿途把已占用的基座改派给原先
         * 占用它的需求。{@code visited} 防止同一次搜索里重复访问基座。
         */
        private static boolean augment(int reqIndex, boolean[] visited, int[] slotOwner,
                                       boolean[][] canUse, int slotCount) {
            boolean[] accepts = canUse[reqIndex];
            for (int slot = 0; slot < slotCount; slot++) {
                if (visited[slot] || !accepts[slot]) {
                    continue;
                }
                visited[slot] = true;
                if (slotOwner[slot] == -1
                        || augment(slotOwner[slot], visited, slotOwner, canUse, slotCount)) {
                    slotOwner[slot] = reqIndex;
                    return true;
                }
            }
            return false;
        }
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
        // 原版入口从不被调用（matches 恒 false，祭坛走 assembleWithTarget）。
        // copy_target 的动态物品需要真实目标栈，这里给不出，保持原样。
        return result.copy();
    }

    /**
     * 组装产物 —— 祭坛唯一实际使用的入口。
     *
     * <p><b>全组件继承语义</b>（对齐 1.20.1 版「无条件继承目标物全部数据 + result 显式键最高优先 +
     * 进化即修复」）：</p>
     * <ol>
     *   <li><b>全组件换壳</b>：以目标物的全部数据组件为底，换成 {@code result} 的物品与数量
     *       （{@code ItemStack#transmuteCopy(ItemLike, int)}）。target 身上的附魔、改名等
     *       原版组件与自定义组件一并保留；</li>
     *   <li><b>custom_data 键级合并</b>：{@code minecraft:custom_data}（绑定 UUID、
     *       {@code tcc_variant}、{@code event_count} 等本模组数据全部经 tcclib
     *       {@link ItemNbtHelper} 存在这里）以 target 的标签为底，用 {@code result} 显式写的键
     *       逐键覆盖。这里<b>不能</b>整组件替换：{@code result} 通常只写 {@code tcc_variant}
     *       一个键，整块替换会把目标物上的绑定 UUID 等其它键全部抹掉；</li>
     *   <li><b>其它显式组件覆盖</b>：只应用 {@code result} 的 {@link ItemStack#getComponentsPatch()}，
     *       它只含 {@code result} 显式声明/显式移除的组件，不会把产物物品的默认组件盖到目标物上
     *       （否则 target 上没写的组件会被产物物品的默认值冲掉）；</li>
     *   <li><b>耐久清零</b>：最后移除 {@code minecraft:damage} 组件 —— 「进化即修复」，
     *       {@code result} 显式写了 damage 也不许覆盖这一条。</li>
     * </ol>
     *
     * <p>不设开关：target 是崩坏结晶时继承到的是一个空标签（结晶本身无状态），等于没继承；
     * target 是饰品本体时继承到的是绑定 UUID、击杀计数、精炼等级这些必须留住的东西。
     * 没有哪种情况下"继承"会带来错误结果，所以没必要让配方作者去选。</p>
     *
     * <p>产物物品由 {@code result} 决定，数据从 target 来 —— 即使两者不是同一个
     * 物品也照此处理，语义是"把 A 交给祭坛，得到带 A 痕迹的 B"。</p>
     *
     * <p><b>copy_target 动态产物</b>：换壳物品改用<b>实际目标槽物品</b>（数量按配方的
     * count），其余继承步骤一字不改。<b>附魔语义：产出=输入物本体，只多附魔</b> ——
     * 作者在 {@code components} 里写的附魔与 target 已有附魔<b>键级合并</b>（同 id 取作者等级，
     * 不同 id 保留 target 的），不会抹掉物品原有的其它附魔；不做任何等级上限/互斥管理。
     * target 为空栈时返回空栈（{@code AltarStructureBlockEntity#start} 据此拒绝启动）。</p>
     *
     * <p>静态 result 且 target 为空栈时保持旧行为：直接返回 {@code result.copy()}。</p>
     */
    public ItemStack assembleWithTarget(ItemStack targetStack, HolderLookup.Provider registries) {
        if (isEventInscription()) {
            if (!matchesTarget(targetStack)) {
                return ItemStack.EMPTY;
            }
            ItemStack fresh = ItemVariantStacks.of(result.getItem(), XlvbEventCounter.variantIdOf(targetStack));
            if (fresh.isEmpty()) {
                return ItemStack.EMPTY;
            }
            fresh.setCount(result.getCount());
            fresh.applyComponents(result.getComponentsPatch().forget(type -> type == DataComponents.CUSTOM_DATA));
            ItemNbtHelper.updateTag(fresh, tag -> {
                tag.put(XlEventWitness.TAG_EVENT_COND,
                        ItemNbtHelper.getTag(result).getCompound(XlEventWitness.TAG_EVENT_COND).copy());
                tag.putInt(EventCharm.TAG_EVENT_COUNT, 0);
            });
            return fresh;
        }
        ItemStack shell = result.copy();

        if (targetStack.isEmpty()) {
            // copy_target 没有目标物就没有产物物品：返回空栈让 start 拒绝启动。
            return copyTarget ? ItemStack.EMPTY : shell;
        }

        // ① 全组件换壳：以目标物的全部数据组件为底，换成产物的物品与数量。
        //    语义对齐 1.20.1 的「无条件继承 target 全部数据」，target 上的附魔、改名、
        //    绑定 UUID 等组件全部保留。变体系统靠 item + tcc_variant 两级定位，只改 NBT 不够。
        //    copy_target：壳物品改用实际目标槽物品（占位壳的 BARRIER 永不落地）；
        //    静态 result：照旧用 result 的物品。数量两者都按壳的 count。
        Item shellItem = copyTarget ? targetStack.getItem() : shell.getItem();
        ItemStack out = targetStack.transmuteCopy(shellItem, shell.getCount());

        // ② result 显式声明的组件（CUSTOM_DATA / ENCHANTMENTS 除外）覆盖 target。
        //    这里只应用 getComponentsPatch()：它只含 result 显式声明/显式移除的条目，
        //    不会把产物物品的默认组件盖到 target 上（target 没写的组件必须原样保留）。
        //    CUSTOM_DATA 与 ENCHANTMENTS 都要键级合并（见 ③ / ②b），不能整组件替换。
        DataComponentPatch patch = shell.getComponentsPatch();
        out.applyComponents(patch.forget(type ->
                type == DataComponents.CUSTOM_DATA || type == DataComponents.ENCHANTMENTS));

        // ②b 附魔键级合并：target 已有附魔为底，result 声明的附魔逐条覆盖/新增。
        //    绝不能整组件替换 —— 否则「给物品加附魔」会把物品原有的其它附魔全部抹掉。
        //    同 id 取 result 的等级（作者显式覆盖），不同 id 保留 target 的；不做互斥/上限管理。
        Optional<? extends ItemEnchantments> shellEnchants = patch.get(DataComponents.ENCHANTMENTS);
        if (shellEnchants != null) {
            if (shellEnchants.isEmpty()) {
                // 显式移除语法：清空全部附魔
                out.remove(DataComponents.ENCHANTMENTS);
            } else {
                ItemEnchantments base = out.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
                ItemEnchantments.Mutable merged = new ItemEnchantments.Mutable(base);
                for (var entry : shellEnchants.get().entrySet()) {
                    merged.set(entry.getKey(), entry.getIntValue());
                }
                out.set(DataComponents.ENCHANTMENTS, merged.toImmutable());
            }
        }

        // ③ custom_data 键级合并：target 的标签为底，result 显式写的键逐键覆盖。
        //    绝不能整组件替换 —— result 通常只写 tcc_variant 一个键，整块替换会把
        //    target 上的绑定 UUID、击杀计数等其它键全部抹掉。
        Optional<? extends CustomData> shellCustomData = patch.get(DataComponents.CUSTOM_DATA);
        if (shellCustomData != null) {
            if (shellCustomData.isEmpty()) {
                // 显式移除语法（patch 中为 Optional.empty）：移除整个 custom_data 组件
                out.remove(DataComponents.CUSTOM_DATA);
            } else {
                CompoundTag shellTag = shellCustomData.get().copyTag();
                ItemNbtHelper.updateTag(out, merged -> merged.merge(shellTag));
            }
        }

        // ④ 耐久清零，放在最后：进化即修复，result 显式写 damage 也不许覆盖。
        //    1.20.1 对应 remove("Damage")，1.21.1 起耐久是 minecraft:damage 组件。
        out.remove(DataComponents.DAMAGE);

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
        if (copyTarget) {
            // copy_target 没有静态产物物品：用 target 的首个标签成员（或单物品）构造展示栈，
            // 走与静态产物同一条 VariantDisplay 路径；作者显式声明的组件（附魔等）照常盖上，
            // custom_data 已由 displayStack 合并，这里排除以免整组件覆盖键级数据。
            // target 必非空：构造器已拒绝 copy_target + 无 target。
            ItemStack copyDisplay = com.xlxyvergil.xlvergilbaubles.variant.VariantDisplay
                    .displayStack(target.displayItem(), ItemNbtHelper.getTag(result));
            copyDisplay.applyComponents(result.getComponentsPatch()
                    .forget(type -> type == DataComponents.CUSTOM_DATA));
            copyDisplay.setCount(result.getCount());
            return copyDisplay;
        }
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

    /**
     * 解析 copy_target 产物的 {@code components} 字段 —— KubeJS 组件与数据包 JSON 共用的唯一入口。
     *
     * <p>走 {@link DataComponentPatch#CODEC}（附魔等内容作者自定，本模组不做等级上限/互斥管理）。
     * 字段缺省或为 null 时返回 {@link DataComponentPatch#EMPTY}；解析失败抛中文错误，
     * 由配方加载器 / KubeJS 把整条配方标出来。</p>
     */
    public static DataComponentPatch parseCopyTargetComponents(@Nullable JsonElement componentsJson) {
        return parseCopyTargetComponents(componentsJson, JsonOps.INSTANCE);
    }

    /**
     * 带注册表上下文的解析入口：{@code ops} 为 RegistryOps 时附魔等 holder 引用才能解析。
     * 数据包加载（CODEC.decode）与 KubeJS 组件都应走这个重载。
     */
    public static <T> DataComponentPatch parseCopyTargetComponents(@Nullable JsonElement componentsJson, DynamicOps<T> ops) {
        if (componentsJson == null || componentsJson.isJsonNull()) {
            return DataComponentPatch.EMPTY;
        }
        T componentsOps = JsonOps.INSTANCE.convertTo(ops, componentsJson);
        return DataComponentPatch.CODEC.parse(ops, componentsOps)
                .result()
                .orElseThrow(() -> new IllegalArgumentException(
                        "copy_target 产物的 components 无法解析: " + componentsJson));
    }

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
                    // 关键：保留传入的 ops（RecipeManager 给的是 RegistryOps，含注册表上下文）。
                    // 附魔等组件的 codec 需要注册表引用才能解析 holder —— 早期写法把 ops
                    // convertTo 成裸 JsonOps 会丢掉上下文，导致 minecraft:enchantments 解析失败。
                    // 这里把整张 map 转成 JsonElement 但**沿用原 ops 的注册表上下文**：
                    // RegistryOps.convertTo(JsonOps) 仍丢上下文，所以 result/components 的解析
                    // 必须直接用 ops（见 fromJson 的 ops 参数），Gson 字段才转 JsonObject。
                    JsonElement element = ops.convertTo(JsonOps.INSTANCE, ops.createMap(input.entries()));
                    return DataResult.success(fromJson(element.getAsJsonObject(), ops));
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
         * <p>{@code result} 另支持动态写法 {@code {"type":"xlvergilbaubles:copy_target",
         * "count":..,"components":..}}：产物物品由目标槽决定，count 默认 1，components
         * 走 {@link DataComponentPatch#CODEC}（附魔等内容作者自定，不做等级上限/互斥管理）。</p>
         *
         * <p>数据包里的自定义 NBT 一律落在 {@code minecraft:custom_data} 组件下 ——
         * 与 {@link ItemNbtHelper} 同一条路径，所以 {@code tag.getInt(...)} 这类读取代码
         * 在 1.20.1 / 1.21.1 两边写法一致。</p>
         */
        public static AltarRecipe fromJson(JsonObject json) {
            // 无注册表上下文的兜底入口（KubeJS 旧路径 / 测试用）：附魔等含注册表引用的组件
            // 会解析失败；数据包加载走 CODEC.decode → fromJson(json, registryOps)。
            return fromJson(json, JsonOps.INSTANCE);
        }

        /**
         * JSON → 配方。{@code ops} 携带注册表上下文（RecipeManager 传入 RegistryOps），
         * result / components 的 codec 解析必须用它，否则附魔等 holder 引用解析失败。
         * ingredients / target 仍走 Gson（只解析 item id / tag / nbt 字符串，不涉及注册表组件）。
         */
        public static <T> AltarRecipe fromJson(JsonObject json, DynamicOps<T> ops) {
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
            boolean copyTarget = false;
            ItemStack result;
            if (resultJson.has("type")) {
                String type = GsonHelper.getAsString(resultJson, "type");
                if (!COPY_TARGET_TYPE.equals(type)) {
                    throw new IllegalArgumentException(
                            "祭坛配方 result.type 只支持 " + COPY_TARGET_TYPE + ": " + type);
                }
                if (resultJson.has("id")) {
                    throw new IllegalArgumentException(
                            "copy_target 产物不允许再写 id（物品由目标槽决定）: " + resultJson);
                }
                copyTarget = true;
                int count = GsonHelper.getAsInt(resultJson, "count", 1);
                if (count < 1) {
                    throw new IllegalArgumentException("copy_target 产物的 count 必须 ≥ 1: " + count);
                }
                // components 解析抽到 parseCopyTargetComponents：KubeJS 的 result 组件复用同一条路径。
                DataComponentPatch patch = parseCopyTargetComponents(resultJson.get("components"), ops);
                // 占位壳：物品位用 BARRIER 占位 —— AIR 会让 isEmpty()/copy() 判空丢组件。
                // 组装（assembleWithTarget）与展示（getResultItem）都会用目标物替换它，
                // 玩家永远见不到这个占位物品。
                result = new ItemStack(Items.BARRIER, count);
                result.applyComponents(patch);
            } else {
                // 用带注册表上下文的 ops 解析 ItemStack（附魔等组件需要 holder 引用）。
                T resultOps = JsonOps.INSTANCE.convertTo(ops, resultJson);
                result = ItemStack.CODEC.parse(ops, resultOps)
                        .result()
                        .orElseThrow(() -> new IllegalArgumentException(
                                "祭坛配方的 result 无法解析: " + resultJson));
            }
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

            return new AltarRecipe(ingredients, result, adv, target, requireOwner, copyTarget);
        }

        public static AltarRecipe fromNetwork(RegistryFriendlyByteBuf buf) {
            int count = buf.readVarInt();
            List<ItemReq> ingredients = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                ingredients.add(ItemReq.fromNetwork(buf));
            }
            ItemStack result = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            // copy_target 标志位紧跟产物栈（协议号已随之 +1）。
            boolean copyTarget = buf.readBoolean();
            ResourceLocation adv = buf.readBoolean() ? buf.readResourceLocation() : null;
            ItemReq target = buf.readBoolean() ? ItemReq.fromNetwork(buf) : null;
            boolean requireOwner = buf.readBoolean();
            return new AltarRecipe(ingredients, result, adv, target, requireOwner, copyTarget);
        }

        public static void toNetwork(RegistryFriendlyByteBuf buf, AltarRecipe recipe) {
            buf.writeVarInt(recipe.ingredients.size());
            for (ItemReq req : recipe.ingredients) {
                req.toNetwork(buf);
            }
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, recipe.result);
            buf.writeBoolean(recipe.copyTarget);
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
