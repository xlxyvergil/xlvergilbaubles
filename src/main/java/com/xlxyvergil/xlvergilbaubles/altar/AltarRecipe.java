package com.xlxyvergil.xlvergilbaubles.altar;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.event.XlEventWitness;
import com.xlxyvergil.xlvergilbaubles.event.XlvbEventCounter;
import com.xlxyvergil.xlvergilbaubles.items.EventCharm;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventCondition;
import com.xlxyvergil.xlvergilbaubles.variant.XlEventVariantDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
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
     * 产物就是源物品本体时，配方 result 里写 {@code {"type":"xlvergilbaubles:copy_target"}}：
     * 产物物品取实际匹配到的目标槽物品，NBT 继承由 {@link #assembleWithTarget} 处理。</p>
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
     * 动态产物开关：{@code result} 写 {@code {"type":"xlvergilbaubles:copy_target"}} 时为 true。
     *
     * <p>此时 {@link #result} 只是「展示壳」：物品取 target 的首个候选（单物品或标签首成员），
     * 数量与显式 NBT 来自 JSON；真实产物的物品在 {@link #assembleWithTarget} 里换成
     * 实际匹配到的目标槽物品。静态配方恒为 false，行为与从前完全一致。</p>
     */
    private final boolean copyTarget;


    /** 配方的构造器（静态产物，兼容旧调用点）。 */
    public AltarRecipe(ResourceLocation id, List<ItemReq> ingredients,
                       ItemStack result, @Nullable ResourceLocation advancement,
                       @Nullable ItemReq target, boolean requireOwner) {
        this(id, ingredients, result, advancement, target, requireOwner, false);
    }

    /** 配方的构造器。{@code copyTarget} 为 true 时必须有 target（动态产物没有目标物就没有产物）。 */
    public AltarRecipe(ResourceLocation id, List<ItemReq> ingredients,
                       ItemStack result, @Nullable ResourceLocation advancement,
                       @Nullable ItemReq target, boolean requireOwner, boolean copyTarget) {
        if (copyTarget && target == null) {
            throw new IllegalArgumentException("祭坛配方 " + id + " 使用了 copy_target，但没有 target：动态产物必须指定目标物");
        }
        this.id = id;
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

    /** 是否动态产物（result 写了 {@code xlvergilbaubles:copy_target}）。 */
    public boolean isCopyTarget() {
        return copyTarget;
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
            // 标签写法转成标签 Ingredient（原版查询能列出全部成员），单物品写法照旧。
            list.add(req.tag() != null ? Ingredient.of(req.tag()) : Ingredient.of(req.item()));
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
     * <p>静态产物：物品由 {@code result.item} 决定，NBT 从 target 来 —— 即使两者不是同一个
     * 物品也照此处理，语义是"把 A 交给祭坛，得到带 A 痕迹的 B"。</p>
     *
     * <p><b>copy_target 动态产物</b>：{@code result} 写 {@code {"type":"xlvergilbaubles:copy_target"}}
     * （可选 {@code count}，默认 1；可选 {@code nbt}）。产物物品 = <b>实际匹配到的目标槽物品</b>，
     * 不是 result 写死的物品；NBT 继承走与静态产物完全相同的流程（target tag 为底 →
     * result.nbt 键覆盖 → remove("Damage")），result 显式 nbt 照旧最高优先。</p>
     *
     * <p><b>附魔语义：产出 = 输入物本体，只多附魔</b>。配方作者把附魔写进 result.nbt，
     * 例如 {@code "nbt": "{Enchantments:[{id:\"minecraft:sharpness\",lvl:5s}]}"}；
     * 附魔与 target 已有附魔<b>键级合并</b>（同 id 取作者等级，不同 id 保留 target 的），
     * 不会抹掉物品原有的其它附魔；这里<b>不做任何等级上限 / 互斥管理</b>，写什么给什么。
     * 目标槽为空时返回空栈，{@code AltarStructureBlockEntity#start} 据此拒绝开始仪式。</p>
     */
    public ItemStack assembleWithTarget(ItemStack targetStack, RegistryAccess access) {
        if (isEventInscription()) {
            if (!matchesTarget(targetStack)) {
                return ItemStack.EMPTY;
            }
            ItemStack fresh = ItemVariantStacks.of(result.getItem(), XlvbEventCounter.variantIdOf(targetStack));
            if (fresh.isEmpty()) {
                return ItemStack.EMPTY;
            }
            fresh.setCount(result.getCount());
            ItemNbtHelper.updateTag(fresh, tag -> {
                tag.put(XlEventWitness.TAG_EVENT_COND,
                        ItemNbtHelper.getTag(result).getCompound(XlEventWitness.TAG_EVENT_COND).copy());
                tag.putInt(EventCharm.TAG_EVENT_COUNT, 0);
            });
            return fresh;
        }
        // copy_target 没有目标物就没有产物：返回空栈让仪式拒绝开始（序列化期已拦过一道，
        // 这里兜住「配方合法但启动瞬间目标槽被抽空」的竞态）。
        if (copyTarget && targetStack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack shell = result.copy();
        if (copyTarget) {
            // 动态物品喂进现有继承流程：只保留 result 壳的数量与显式 NBT，
            // 物品换成实际目标物，随后走与静态配方一字不差的合并路径。
            shell = new ItemStack(targetStack.getItem(), result.getCount());
            if (result.hasTag()) {
                shell.setTag(result.getTag().copy());
            }
        }

        if (targetStack.isEmpty()) {
            return shell;
        }

        net.minecraft.nbt.CompoundTag merged = targetStack.hasTag()
                ? targetStack.getTag().copy()
                : new net.minecraft.nbt.CompoundTag();
        // 附魔先取出来单独键级合并：CompoundTag#merge 对 Enchantments 列表是整键替换，
        // 直接用会把 target 已有的其它附魔全部抹掉。「给物品加附魔」必须保留原有附魔。
        net.minecraft.nbt.ListTag targetEnchants = merged.getList("Enchantments", net.minecraft.nbt.Tag.TAG_COMPOUND);
        if (shell.hasTag()) {
            net.minecraft.nbt.CompoundTag shellTag = shell.getTag();
            net.minecraft.nbt.ListTag shellEnchants = shellTag.getList("Enchantments", net.minecraft.nbt.Tag.TAG_COMPOUND);
            merged.merge(shellTag);   // ① 身份：产物显式写的键最高优先
            // ①b 附魔键级合并：target 已有附魔为底，result 声明的逐条覆盖/新增（同 id 取 result 等级）。
            if (!shellEnchants.isEmpty()) {
                merged.put("Enchantments", mergeEnchantments(targetEnchants, shellEnchants));
            }
        }
        merged.remove("Damage");            // ② 伤病：进化即修复，耐久清零

        // 换物品：变体系统靠 item + tcc_variant 两级定位，只改 NBT 是不够的。
        //
        // 这里**不能**用 new ItemStack(item, 1, merged)：Forge 的三参构造器把第三个参数
        // 写进了 capNBT（capability 容器），而 ItemStack#getTag() 读的是 tag 字段，
        // 两者不是同一个字段 —— 结果就是产物明明有 NBT，getTag() 却返回 null。
        // 必须先构造空栈再 setTag。
        ItemStack out = new ItemStack(shell.getItem(), shell.getCount());
        out.setTag(merged);
        return out;
    }

    /**
     * 附魔列表键级合并：target 已有附魔为底，result 声明的逐条覆盖/新增。
     *
     * <p>同 id 取 result 的等级（作者显式覆盖），不同 id 保留 target 的；不做互斥/上限管理。
     * 与 1.21.1 的 {@code ItemEnchantments.Mutable} 合并语义对齐。每条附魔是
     * {@code {id:"minecraft:sharpness", lvl:5s}} 形式的 CompoundTag。</p>
     */
    private static net.minecraft.nbt.ListTag mergeEnchantments(
            net.minecraft.nbt.ListTag base, net.minecraft.nbt.ListTag override) {
        // 以 id 为键建表：先放 target 的，再用 result 的覆盖同 id 条目。
        java.util.Map<String, net.minecraft.nbt.CompoundTag> byId = new java.util.LinkedHashMap<>();
        for (int i = 0; i < base.size(); i++) {
            net.minecraft.nbt.CompoundTag e = base.getCompound(i);
            byId.put(e.getString("id"), e);
        }
        for (int i = 0; i < override.size(); i++) {
            net.minecraft.nbt.CompoundTag e = override.getCompound(i);
            byId.put(e.getString("id"), e);
        }
        net.minecraft.nbt.ListTag result = new net.minecraft.nbt.ListTag();
        for (net.minecraft.nbt.CompoundTag e : byId.values()) {
            result.add(e);
        }
        return result;
    }

    @Nullable


    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess access) {
        // 展示用：产物常常只写 item + eventCond（变体由祭坛槽里那件饰品继承），
        // 裸栈在 JEI / 界面上会显示「数据缺失，此物品无效」，这里补一个合法变体再返回。
        // 真实合成走 assembleWithTarget，不受影响。
        // copy_target：解析期标签可能未绑定（壳是 BARRIER 占位），渲染时标签已绑定，
        // 用 target 的当前首成员替换占位物品；单物品 target 则壳本就是它自己。
        net.minecraft.world.item.Item displayItem = result.getItem();
        if (copyTarget && target != null) {
            List<net.minecraft.world.item.Item> candidates = target.displayItems();
            if (!candidates.isEmpty()) {
                displayItem = candidates.get(0);
            }
        }
        ItemStack display = com.xlxyvergil.xlvergilbaubles.variant.VariantDisplay
                .displayStack(displayItem, result.hasTag() ? result.getTag() : null);
        display.setCount(result.getCount());
        return display;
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
            JsonObject resultJson = GsonHelper.getAsJsonObject(json, "result");
            // 动态产物标志：只认本模组的 type 值；其它写法（含不带 type）一律走静态路径，
            // 与从前完全一致（itemStackFromJson 本来就忽略未知键）。
            boolean copyTarget = resultJson.has("type")
                    && "xlvergilbaubles:copy_target".equals(GsonHelper.getAsString(resultJson, "type"));
            ResourceLocation adv = json.has("advancement")
                    ? new ResourceLocation(GsonHelper.getAsString(json, "advancement"))
                    : null;
            // 目标物必填：祭坛的工作方式是"把一件物品处理成另一件"，
            // 没有目标物的配方等于凭空产出，不允许存在。
            // copy_target 也靠这道闸拒绝「无 target 的动态产物」。
            if (!json.has("target")) {
                throw new JsonParseException("祭坛配方必须有 target：" + id);
            }
            ItemReq target = ItemReq.fromJson(json.get("target"));

            ItemStack result;
            if (copyTarget) {
                // 展示壳：物品取 target 的首个候选（单物品即其本身，标签取首成员）。
                // 注意：1.20.1 配方解析跑在标签绑定之前，此刻标签成员可能为空 ——
                // 不能因此报错（合法标签配方会被误杀）。空时用 BARRIER 占位，
                // getResultItem 渲染时标签已绑定，会换成 target 的当前首成员。
                List<net.minecraft.world.item.Item> candidates = target.displayItems();
                net.minecraft.world.item.Item shellItem = candidates.isEmpty()
                        ? net.minecraft.world.item.Items.BARRIER : candidates.get(0);
                int count = GsonHelper.getAsInt(resultJson, "count", 1);
                result = new ItemStack(shellItem, count);
                if (resultJson.has("nbt")) {
                    // 附魔等显式 NBT 由配方作者全权负责：不做等级上限/互斥管理。
                    try {
                        result.setTag(net.minecraft.nbt.TagParser.parseTag(
                                GsonHelper.getAsString(resultJson, "nbt")));
                    } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                        throw new JsonParseException("祭坛配方 " + id + " 的 result.nbt 写法有误", e);
                    }
                }
            } else {
                result = net.minecraft.world.item.crafting.ShapedRecipe.itemStackFromJson(resultJson);
            }

            boolean requireOwner = GsonHelper.getAsBoolean(json, "require_owner", false);

            return new AltarRecipe(id, ingredients, result, adv, target, requireOwner, copyTarget);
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
            // 动态标志追加在帧尾（既有字段顺序不动）；协议号随之提升。
            boolean copyTarget = buf.readBoolean();
            return new AltarRecipe(id, ingredients, result, adv, target, requireOwner, copyTarget);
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
            buf.writeBoolean(recipe.copyTarget);
        }
    }
}
