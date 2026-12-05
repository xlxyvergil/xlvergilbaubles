package com.xlxyvergil.xlvergilbaubles.evolution;

import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

import net.neoforged.neoforge.common.NeoForge;
import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.tcclib.variant.VariantNbt;
import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.XlBoundCurioItem;
import com.xlxyvergil.xlvergilbaubles.registry.XlItems;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * 进化执行器：结算<b>铁砧手动合成</b>的进化，以及成就 / 进化的发放动作。
 *
 * <p><b>为什么是铁砧</b>：旧工程 {@code evolution/AchievementRewards} 的 {@code evolve} 分支只有注释 +
 * {@code return false}，「达成成就自动原地进化」在原实现里就已经停用；真正的进化入口是
 * {@code evolution/AnvilEvolutionHandler#onAnvilUpdate}（铁砧左槽放已绑定的源饰品、右槽放崩坏结晶）。
 * 本类照抄那条路径，成就只负责发材料/凭证（见 {@link XlAchievementHandler#onAdvancementEarned}）。</p>
 *
 * <p><b>判定（逐条对齐旧 AnvilEvolutionHandler）</b>：</p>
 * <ol>
 *   <li>左右槽都非空（旧 :36）；</li>
 *   <li>左槽是本工程的变体物品，且<b>已绑定给操作者</b>（旧 :42-44
 *       {@code tag.getBoolean("IsBound")} + {@code BoundPlayer == player.getUUID()}）；</li>
 *   <li>右槽是<b>干净</b>的进化材料（旧 {@code isPlainCollapseCrystal}：类型对且 NBT 为空）；</li>
 *   <li>该进化边对应的成就<b>已达成</b>（旧 :52-53 + {@code RuleAdvancementMapping.isAdvancementDone}）——
 *       成就即「配方解锁」；</li>
 *   <li>目标变体在 {@code curio_variants} 里有定义、宿主物品已注册（旧 :52-53 同口径）。</li>
 * </ol>
 *
 * <p><b>消耗与输出</b>：输出 = 目标变体 stack，经验 {@code cost = 1} 级、材料 {@code materialCost = 1}
 * （旧 :61-63 原值）。任一条不满足就静默 return：不改输出、不扣经验、不扣材料（旧实现同样静默）。</p>
 *
 * <p><b>NBT 保留/丢弃语义</b>（旧 :55-59 {@code result.setTag(tag.copy())}）：</p>
 * <ul>
 *   <li>保留：源 stack 的<b>全部</b> NBT——包括绑定三键（{@code IsBound}/{@code BoundPlayer}/
 *       {@code BoundPlayerName}）与进度键（{@code Progress_*}，含 {@code KillCounts} 之外的成长计数）；</li>
 *   <li>丢弃：{@code KillCounts}（旧 {@code EvolutionNbtKeys.KILL_COUNTS}，旧 :57 {@code remove}）；</li>
 *   <li>重置 cap 计数器：旧 {@code LivingDeathEventHandler.resetCapCountersForItem(toId, result)}。
 *       本工程由 {@code XlGrowthCounter#reset} 清掉 {@code Progress_*} / {@code CapCounter_*}
 *       —— 成长规则已舍弃，这些键只为清旧存档残留而存在；</li>
 *   <li>变体 NBT：旧工程变体身份在<b>物品注册名</b>上，所以旧实现不需要改写 NBT；本工程变体身份在 NBT，
 *       因此必须先剥掉源的 {@code tcc_variant}/{@code tcc_series} 再写目标变体的两个键，否则会得到
 *       「宿主是新的、变体还是旧的」的错配状态。</li>
 * </ul>
 */
public final class XlEvolutionExecutor {

    /** 旧的击杀计数键（进化后丢弃）。 */
    public static final String KEY_KILL_COUNTS = "KillCounts";

    /** 进化材料的默认物品 path（旧工程 {@code tcc:collapse_crystal}）。只比 path、跨命名空间匹配。 */
    public static final String DEFAULT_MATERIAL_PATH = "collapse_crystal";

    private XlEvolutionExecutor() {
    }

    // ------------------------------------------------------------------ 铁砧入口

    /**
     * 结算一次铁砧更新：命中进化配方则设置输出与消耗，否则什么都不做。
     *
     * <p>由 {@code event/XlvbAnvilEvents} 守卫后转调（分派器只守卫 + 转调，不放业务逻辑）。</p>
     *
     * @param event  铁砧更新事件
     * @param player 操作铁砧的玩家（服务端）
     */
    public static void onAnvilUpdate(AnvilUpdateEvent event, ServerPlayer player) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (left.isEmpty() || right.isEmpty()) {
            return;
        }
        String fromVariant = XlAchievementMatcher.variantIdOf(left);
        if (fromVariant == null) {
            // 左槽不是本工程的变体物品：不进铁砧进化流程（旧实现同样只看变体物品）
            return;
        }
        AnvilRecipe recipe = resolveRecipe(player, fromVariant, left, right);
        if (recipe == null) {
            return;
        }
        ItemStack output = buildTarget(left.copy(), recipe.to(), recipe.bindToPlayer(), player);
        if (output.isEmpty()) {
            // 目标变体缺定义/宿主未注册：不给输出，也不扣任何东西
            return;
        }
        event.setOutput(output);
        // 旧 AnvilEvolutionHandler 的消耗：1 级经验 + 1 份材料
        event.setCost(1);
        event.setMaterialCost(1);
    }

    /**
     * 在当前数据里找一条命中的进化配方。
     *
     * <p>遍历顺序为数据顺序，主链与联动链一视同仁——旧工程 {@code resolveEvolutionTarget} 也是先
     * 主链后联动链，命中即返回。</p>
     *
     * @param player      操作者（用于绑定与成就判定）
     * @param fromVariant 左槽物品的变体 id（裸路径或全 id 均可）
     * @param source      左槽 stack（判定绑定用）
     * @param material    右槽 stack（判定材料用）
     * @return 命中的配方；未命中返回 {@code null}
     */
    @Nullable
    public static AnvilRecipe resolveRecipe(ServerPlayer player, String fromVariant, ItemStack source,
            ItemStack material) {
        String expected = XlAchievementMatcher.normalize(fromVariant);
        for (XlEvolutionDefinition edge : XlEvolutionRegistry.all()) {
            if (!isEvolutionMaterial(edge.material(), material)) {
                continue;
            }
            if (edge.requireBound() && !isBoundTo(source, player)) {
                continue;
            }
            if (!XlAchievementMachine.isDone(player, edge.achievement())) {
                continue;
            }
            if (expected.equals(XlAchievementMatcher.normalize(edge.from()))) {
                return new AnvilRecipe(edge.to(), edge.bindToPlayer());
            }
            for (XlEvolutionDefinition.LinkedEdges linked : edge.linked()) {
                if (expected.equals(XlAchievementMatcher.normalize(linked.item()))) {
                    return new AnvilRecipe(linked.to(), edge.bindToPlayer());
                }
            }
        }
        return null;
    }

    /** 一条命中的铁砧配方：目标变体 + 是否重新绑定。 */
    public record AnvilRecipe(String to, boolean bindToPlayer) {
    }

    /**
     * 右槽是不是这条边要求的材料。
     *
     * <p>材料 id 只写 path 时按 path 比对（跨命名空间）——旧工程的崩坏结晶属于 {@code tcc}，
     * 拆分后晶体物品不在本工程注册，硬写命名空间会变成「没装那个模组就永远无法进化」的隐性依赖。
     * 同时要求 NBT 为空，对应旧 {@code isPlainCollapseCrystal} 的 {@code tag == null || isEmpty()}。</p>
     */
    private static boolean isEvolutionMaterial(@Nullable String configuredId, ItemStack stack) {
        if (stack.isEmpty() || ItemNbtHelper.hasTag(stack)) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (key == null) {
            return false;
        }
        if (configuredId == null || configuredId.isBlank()) {
            return DEFAULT_MATERIAL_PATH.equals(key.getPath());
        }
        return configuredId.contains(":")
                ? configuredId.equals(key.toString())
                : configuredId.equals(key.getPath());
    }

    /** 左槽是否「已绑定给该玩家」（旧 :42-44 三连判定）。 */
    public static boolean isBoundTo(ItemStack stack, ServerPlayer player) {
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (tag == null || !tag.getBoolean(XlBoundCurioItem.TAG_BOUND)) {
            return false;
        }
        return player.getStringUUID().equals(tag.getString(XlBoundCurioItem.TAG_BOUND_PLAYER));
    }

    // ------------------------------------------------------------------ 目标 stack 构造

    /**
     * 按变体定义构造目标 stack：宿主物品来自变体 JSON 的 {@code icon}，NBT 从源 stack 复制。
     *
     * <p><b>绑定键一律照抄、不重写。</b>入口 {@code isBoundTo} 已校验 {@code BoundPlayer} 等于合成者，
     * 重写在同一玩家身上是空操作，却会把 {@code BoundPlayerName} 一并覆盖（换名字/离线档案时可能写空），
     * 属于自找的失败面。旧 {@code AnvilEvolutionHandler:55-59} 也是整份 {@code tag.copy()}。</p>
     *
     * @param bind 数据字段 {@code bindToPlayer} 的取值；为兼容既有配置文件保留形参，当前不使用
     */
    private static ItemStack buildTarget(ItemStack source, @Nullable String toVariant, boolean bind,
            ServerPlayer player) {
        if (toVariant == null || toVariant.isBlank()) {
            return ItemStack.EMPTY;
        }
        VariantDefinition definition = VariantDatapackSource.get(toVariant);
        if (definition == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][anvil] 变体 {} 未在 curio_variants 中定义", toVariant);
            return ItemStack.EMPTY;
        }
        Item hostItem = BuiltInRegistries.ITEM.get(definition.icon());
        if (hostItem == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][anvil] 变体 {} 的 icon {} 不是已注册物品", toVariant, definition.icon());
            return ItemStack.EMPTY;
        }
        ItemStack target = VariantStacks.of(hostItem, definition.id().toString());
        if (target.isEmpty()) {
            // VariantStacks.of 的契约：解析或 NBT 回读失败时返回 EMPTY
            return ItemStack.EMPTY;
        }
        CompoundTag tag = ItemNbtHelper.getTag(source);
        if (tag != null) {
            CompoundTag copied = tag.copy();
            copied.remove(KEY_KILL_COUNTS);
            // 先剥旧变体键，再写新变体键；顺序不能反，否则会被旧值覆盖
            copied.remove(VariantNbt.KEY_VARIANT);
            copied.remove(VariantNbt.KEY_SERIES);
            copied.putString(VariantNbt.KEY_VARIANT, definition.id().toString());
            String series = definition.series();
            if (series != null && !series.isBlank()) {
                copied.putString(VariantNbt.KEY_SERIES, series);
            }
            ItemNbtHelper.setTag(target, copied);
        }
        // 计数器：整份 NBT 复制会把源档的 CapCounter_* 一起带过来，目标档自己的闸门键必须
        // 从 0 建（旧 AnvilEvolutionHandler:57-58 的 resetCapCountersForItem 就是这一步）。
        // 注意顺序：必须在变体键写入之后再 reset —— 键名里带档位，档位是从变体 NBT 现读的。
        XlGrowthCounter.reset(target);
        // 不重写绑定键（理由见方法注释）；bind 形参仅为数据兼容保留
        return target;
    }

    /** 写绑定三键（旧 {@code LivingDeathEventHandler.bindToPlayer} 的等价实现）。 */
    public static void bindToPlayer(ItemStack stack, ServerPlayer player) {
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.putBoolean(XlBoundCurioItem.TAG_BOUND, true);
            tag.putString(XlBoundCurioItem.TAG_BOUND_PLAYER, player.getStringUUID());
            String name = player.getGameProfile().getName();
            tag.putString(XlBoundCurioItem.TAG_BOUND_PLAYER_NAME, name == null ? "" : name);
        });
    }

    // ------------------------------------------------------------------ 自动成就

    /**
     * 结算一批自动授予的成就（{@code trigger == "auto"} 且前置已满足才发）。
     *
     * <p>旧工程同款：{@code auto} 定义只允许被联动授予，不允许被触发源直接命中；
     * 授予时点与进化是否真的发生无关（旧 {@code AchievementEventListener} 在达成时无条件结算）。</p>
     */
    public static void awardAutoAchievements(ServerPlayer player, List<ResourceLocation> ids) {
        for (ResourceLocation id : ids) {
            XlAchievementDefinition definition = XlAchievementDefinitions.get(id);
            if (definition == null) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][evolve] 自动成就 {} 未定义，跳过", id);
                continue;
            }
            if (!XlAchievementDefinition.TRIGGER_AUTO.equals(definition.trigger())) {
                Xlvergilbaubles.LOGGER.warn("[XLVB][evolve] 自动成就 {} 的 trigger 不是 auto（{}），跳过", id,
                        definition.trigger());
                continue;
            }
            if (!definition.isEnabled()) {
                continue;
            }
            if (!XlAchievementMachine.arePrerequisitesMet(player, definition)) {
                continue;
            }
            // awardAll 在「已达成 / 找不到 advancement」时返回 false，只有本次真的首次授予才返回 true
            // —— 这正是旧工程 `if (RuleAdvancementMapping.isAdvancementDone(player, def.id())) return;`
            // 早返回所要表达的「只发一次」，因此奖励判定挂在返回值上。
            boolean awarded = XlAchievementMachine.awardAll(player, id, definition.targetCount());
            if (awarded && XlAchievementHandler.ZHEN_WO_ACHIEVEMENT.equals(id)) {
                grantZhenWoReward(player);
            }
        }
    }

    /**
     * 真我首次达成奖励：2 个纠缠之缘（旧 {@code AchievementEventListener} :63-68 同款）。
     *
     * <p><b>为什么要和旧实现逐字一致</b>：先 {@code getInventory().add}，塞不下才
     * {@code player.drop(stack, false)}——{@code false} 表示「不抛向视线方向、直接落在脚下」。
     * 不走 {@link #give}：那条路径会先尝试空饰品槽，纠缠之缘不是饰品、结果虽相同，
     * 但会引入一条旧实现不存在的分支。</p>
     */
    private static void grantZhenWoReward(ServerPlayer player) {
        ItemStack reward = new ItemStack(XlItems.JIU_CHAN_ZHI_YUAN.get(), 2);
        if (!player.getInventory().add(reward)) {
            player.drop(reward, false);
        }
    }

    // ------------------------------------------------------------------ 发放（grant 奖励）

    /**
     * 按变体 id 构造一个干净的 stack：宿主物品来自变体 JSON 的 {@code icon}，NBT 只有变体两键。
     *
     * <p>与 {@link #buildTarget} 的区别：这里<b>不复制</b>任何源 NBT，用于「凭空发一件饰品」。</p>
     *
     * @param variantId 变体 id（裸路径或全 id 都接受）
     * @return 构造失败返回 {@link ItemStack#EMPTY}
     */
    public static ItemStack variantStack(@Nullable String variantId) {
        if (variantId == null || variantId.isBlank()) {
            return ItemStack.EMPTY;
        }
        VariantDefinition definition = VariantDatapackSource.get(variantId);
        if (definition == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][evolve] 变体 {} 未在 curio_variants 中定义", variantId);
            return ItemStack.EMPTY;
        }
        Item hostItem = BuiltInRegistries.ITEM.get(definition.icon());
        if (hostItem == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][evolve] 变体 {} 的 icon {} 不是已注册物品", variantId, definition.icon());
            return ItemStack.EMPTY;
        }
        // 变体契约：VariantStacks.of 解析或 NBT 回读失败时返回 EMPTY
        return VariantStacks.of(hostItem, definition.id().toString());
    }

    /**
     * 结算 {@code grant} 奖励：成就达成时把对应变体物品发给玩家。
     *
     * <p>旧工程 {@code AchievementRewards.executeGrant} 的同口径实现：解析 {@code reward.item()} →
     * 需要时 {@code bindToPlayer} → 交给 {@link #give}。{@code evolve} 类奖励不由本方法处理——
     * 旧工程此处直接 {@code return false}，进化交给铁砧。</p>
     *
     * @return 是否真的发了东西
     */
    public static boolean grant(ServerPlayer player, @Nullable XlAchievementDefinition definition) {
        if (player == null || definition == null || !definition.isGrant()) {
            return false;
        }
        XlAchievementDefinition.Reward reward = definition.reward();
        ItemStack stack = variantStack(reward.item());
        if (stack.isEmpty()) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][evolve] 成就 {} 的 grant 奖励 {} 构造失败，未发放",
                    definition.id(), reward.item());
            return false;
        }
        if (reward.bindToPlayer()) {
            bindToPlayer(stack, player);
        }
        give(player, stack);
        return true;
    }

    /**
     * 发放饰品：<b>先塞空饰品槽，槽满才进背包，背包也满则掉在脚下</b>。
     *
     * <p>照抄旧 {@code util/CurioGrantHelper#give}：遍历 {@code getCurios()} 的每个槽位类型，
     * 找第一个「空格且该物品能装」的槽位直接装上（并走一次 {@code onEquip} 让属性/效果生效），
     * 只有所有槽位都不接受才回退到背包。与旧实现的差异只有两点，都记在本类注释外的地方：
     * ① 旧实现按 {@code curios:<slotId>} 标签判定能否装，本工程直接问物品的
     * {@code ICurioItem#canEquip}（与 Curios 装备 GUI 的判定同源，且能兼容「同物品不可重复佩戴」）；
     * ② 旧实现额外发 {@code AttachmentPropertyManager.postChangeEvent}，本工程改用
     * {@link CurioSearchHelper#invalidate} 让佩戴查询缓存失效。</p>
     */
    public static void give(ServerPlayer player, ItemStack stack) {
        if (player == null || stack.isEmpty()) {
            return;
        }
        if (giveToEquippedSlot(player, stack)) {
            return;
        }
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** 尝试把 stack 装进空的对应饰品槽；装上返回 true。 */
    private static boolean giveToEquippedSlot(ServerPlayer player, ItemStack stack) {
        ICuriosItemHandler curiosInventory = CuriosApi.getCuriosInventory(player).orElse(null);
        if (curiosInventory == null) {
            return false;
        }
        for (var entry : curiosInventory.getCurios().entrySet()) {
            ICurioStacksHandler stacksHandler = entry.getValue();
            IDynamicStackHandler handler = stacksHandler.getStacks();
            for (int index = 0; index < handler.getSlots(); index++) {
                if (!handler.getStackInSlot(index).isEmpty()) {
                    continue;
                }
                SlotContext context = new SlotContext(entry.getKey(), player, index, false,
                        stacksHandler.hasCosmetic());
                if (!canEquip(stack, context)) {
                    continue;
                }
                ItemStack placed = stack.copy();
                handler.setStackInSlot(index, placed);
                if (placed.getItem() instanceof ICurioItem curio) {
                    curio.onEquip(context, ItemStack.EMPTY, placed);
                }
                CurioSearchHelper.invalidate(player);
                return true;
            }
        }
        return false;
    }

    /** 该物品能否装进这个槽位（与 Curios GUI 同源的判定）。 */
    private static boolean canEquip(ItemStack stack, SlotContext context) {
        return stack.getItem() instanceof ICurioItem curio && curio.canEquip(context, stack);
    }

    /** 物品 id → 判定是不是本模组的变体物品（调试/日志用）。 */
    public static boolean isModItem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key != null && key.getNamespace().equals(Xlvergilbaubles.MODID);
    }
}
