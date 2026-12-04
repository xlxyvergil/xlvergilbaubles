package com.xlxyvergil.xlvergilbaubles.evolution;

import java.util.List;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.tcclib.variant.VariantNbt;
import com.xlxyvergil.tcclib.variant.VariantStacks;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.XlBoundCurioItem;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * 进化执行器：把玩家身上的「源变体」换成「目标变体」。
 *
 * <p><b>保留/丢弃语义照抄旧工程 {@code AnvilEvolutionHandler}</b>（进化的唯一权威语义）：</p>
 * <ul>
 *   <li>保留：源 stack 的<b>全部</b> NBT——包括 <b>绑定信息</b>（{@code IsBound}/{@code BoundPlayer}/
 *       {@code BoundPlayerName}）与各类进度键（{@code Progress_*}）；</li>
 *   <li>丢弃：{@code KillCounts}（旧工程 {@code EvolutionNbtKeys.KILL_COUNTS}）；</li>
 *   <li>重置：目标物品的 cap 计数器——本工程尚无 {@code evolution_rules}（属性成长规则属于后续切片），
 *       对应的 {@code ensureCapCounters} 目前是空实现，故这一步<b>无操作</b>，等规则落地后再接线；</li>
 *   <li>变体 NBT：源 stack 的 {@code tcc_variant}/{@code tcc_series} 必须先剥掉，再写入<b>目标</b>变体的
 *       两个键；否则复制过来的旧变体键会让物品变成「宿主是新的、变体还是旧的」的错配状态。</li>
 * </ul>
 *
 * <p><b>源 stack 查找顺序</b>：饰品槽位 → 主背包 → 副手/盔甲。旧工程只在「饰品槽位」里认
 * （铁砧那一步天然只处理手上那件），但本工程的进化是<b>达成成就即自动结算</b>，
 * 玩家很可能把源饰品收进背包等着；所以扩展为「按槽位优先、背包兜底」，
 * 找不到才 warn 放弃（不吞物品、不凭空造物品）。</p>
 */
public final class XlEvolutionExecutor {

    /** 旧的击杀计数键（进化后丢弃）。 */
    public static final String KEY_KILL_COUNTS = "KillCounts";

    private XlEvolutionExecutor() {
    }

    // ------------------------------------------------------------------ 入口

    /**
     * 玩家达成某成就后，结算该成就的所有进化边（主链 + 联动）。
     *
     * @param player        达成成就的玩家
     * @param advancementId 成就 id
     */
    public static void onAdvancementEarned(ServerPlayer player, ResourceLocation advancementId) {
        List<XlEvolutionDefinition> edges = XlEvolutionRegistry.forAchievement(advancementId);
        if (edges.isEmpty()) {
            return;
        }
        for (XlEvolutionDefinition edge : edges) {
            boolean mainDone = evolve(player, edge.from(), edge.to(), edge.bindToPlayer());
            boolean linkedDone = false;
            for (XlEvolutionDefinition.LinkedEdges linked : edge.linked()) {
                linkedDone |= evolve(player, linked.item(), linked.to(), edge.bindToPlayer());
            }
            if (mainDone || linkedDone) {
                awardAutoAchievements(player, edge.autoAchievements());
            }
        }
    }

    /**
     * 结算一批自动授予的成就（{@code trigger == "auto"} 且前置已满足才发）。
     *
     * <p>旧工程同款：{@code auto} 定义只允许被联动授予，不允许被触发源直接命中。</p>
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
            XlAchievementMachine.awardAll(player, id, definition.targetCount());
        }
    }

    // ------------------------------------------------------------------ 单条进化

    /**
     * 把玩家身上的一个源变体替换成目标变体。
     *
     * @param player     玩家
     * @param fromVariant 源变体 id（裸路径或全 id 都接受）
     * @param toVariant   目标变体 id
     * @param bind       结果是否绑定给该玩家
     * @return 是否真的换了（源物品不存在或目标变体解析失败时为 false）
     */
    public static boolean evolve(ServerPlayer player, @Nullable String fromVariant, @Nullable String toVariant,
            boolean bind) {
        if (player == null || fromVariant == null || toVariant == null) {
            return false;
        }
        ItemStack source = findSource(player, fromVariant);
        if (source.isEmpty()) {
            Xlvergilbaubles.LOGGER.info("[XLVB][evolve] 玩家 {} 身上没有源饰品 {}，进化 {} -> {} 未结算",
                    player.getGameProfile().getName(), fromVariant, fromVariant, toVariant);
            return false;
        }
        ItemStack replacement = buildTarget(source, toVariant, bind, player);
        if (replacement.isEmpty()) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][evolve] 目标变体 {} 无法构造物品（检查 curio_variants 与其 icon），进化 {} 取消",
                    toVariant, fromVariant);
            return false;
        }
        if (!replaceSource(player, fromVariant, replacement)) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][evolve] 找到源饰品 {} 但替换失败（槽位状态已变化？）", fromVariant);
            return false;
        }
        Xlvergilbaubles.LOGGER.info("[XLVB][evolve] 玩家 {} 进化 {} -> {}", player.getGameProfile().getName(),
                fromVariant, toVariant);
        return true;
    }

    /**
     * 按变体定义构造目标 stack：宿主物品来自变体 JSON 的 {@code icon}，NBT 从源 stack 复制。
     */
    private static ItemStack buildTarget(ItemStack source, String toVariant, boolean bind, ServerPlayer player) {
        VariantDefinition definition = VariantDatapackSource.get(toVariant);
        if (definition == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][evolve] 变体 {} 未在 curio_variants 中定义", toVariant);
            return ItemStack.EMPTY;
        }
        Item hostItem = ForgeRegistries.ITEMS.getValue(definition.icon());
        if (hostItem == null) {
            Xlvergilbaubles.LOGGER.warn("[XLVB][evolve] 变体 {} 的 icon {} 不是已注册物品", toVariant, definition.icon());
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
        if (bind) {
            bindToPlayer(target, player);
        }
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

    // ------------------------------------------------------------------ 源 stack 查找 / 替换

    /** 查找玩家身上的源变体：饰品槽位优先，其后主背包、副手。找不到返回 {@link ItemStack#EMPTY}。 */
    public static ItemStack findSource(ServerPlayer player, String fromVariant) {
        String expected = XlAchievementMatcher.normalize(fromVariant);
        ItemStack fromCurio = findInCurios(player, expected);
        if (!fromCurio.isEmpty()) {
            return fromCurio;
        }
        for (ItemStack stack : player.getInventory().items) {
            if (matchesVariant(stack, expected)) {
                return stack;
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (matchesVariant(stack, expected)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * 原地替换源变体。
     *
     * <p>饰品槽位的替换通过 {@link IDynamicStackHandler#setStackInSlot(int, ItemStack)} 完成；
     * 背包通过 {@code List#set} 完成。两处都只换「同一件物品」的那一格，不动其它槽位。</p>
     */
    private static boolean replaceSource(ServerPlayer player, String fromVariant, ItemStack replacement) {
        String expected = XlAchievementMatcher.normalize(fromVariant);
        var curiosInventory = CuriosApi.getCuriosInventory(player).resolve();
        if (curiosInventory.isPresent()) {
            for (var entry : curiosInventory.get().getCurios().entrySet()) {
                IDynamicStackHandler handler = entry.getValue().getStacks();
                for (int i = 0; i < handler.getSlots(); i++) {
                    if (matchesVariant(handler.getStackInSlot(i), expected)) {
                        handler.setStackInSlot(i, replacement);
                        return true;
                    }
                }
            }
        }
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.items.size(); i++) {
            if (matchesVariant(inventory.items.get(i), expected)) {
                inventory.items.set(i, replacement);
                return true;
            }
        }
        for (int i = 0; i < inventory.offhand.size(); i++) {
            if (matchesVariant(inventory.offhand.get(i), expected)) {
                inventory.offhand.set(i, replacement);
                return true;
            }
        }
        return false;
    }

    private static ItemStack findInCurios(ServerPlayer player, String expected) {
        var curiosInventory = CuriosApi.getCuriosInventory(player).resolve();
        if (curiosInventory.isEmpty()) {
            return ItemStack.EMPTY;
        }
        for (var entry : curiosInventory.get().getCurios().entrySet()) {
            IDynamicStackHandler handler = entry.getValue().getStacks();
            for (int i = 0; i < handler.getSlots(); i++) {
                if (matchesVariant(handler.getStackInSlot(i), expected)) {
                    return handler.getStackInSlot(i);
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** stack 是否是「某个变体的实例」（比对 NBT 变体名，裸路径与全 id 都接受）。 */
    private static boolean matchesVariant(@Nullable ItemStack stack, String expectedNaked) {
        String actual = XlAchievementMatcher.variantIdOf(stack);
        return actual != null && XlAchievementMatcher.normalize(actual).equals(expectedNaked);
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
        Item hostItem = ForgeRegistries.ITEMS.getValue(definition.icon());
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
     * 需要时 {@code bindToPlayer} → 交给 {@link #give}。{@code evolve} 类奖励不由本方法处理
     * （旧工程此处直接 {@code return false}，进化交给铁砧；本工程改由
     * {@link #onAdvancementEarned} 自动结算）。</p>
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
     * 发放饰品：先塞背包，塞不下就掉在脚下。
     *
     * <p><b>与旧实现的差异</b>：旧 {@code CurioGrantHelper.give} 会优先塞进对应饰品槽，
     * 本工程改为只进背包——塞饰品槽需要按槽位 id 找到 {@code ICurioStacksHandler} 再判断该槽是否接受，
     * 而「放进背包后由玩家自己装备」既不丢物品也不改变数据语义，风险更低。</p>
     */
    public static void give(ServerPlayer player, ItemStack stack) {
        if (player == null || stack.isEmpty()) {
            return;
        }
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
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
