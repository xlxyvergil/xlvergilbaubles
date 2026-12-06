package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.AltarStructure;
import com.xlxyvergil.xlvergilbaubles.altar.XlAltarRecipes;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 祭坛方块实体。
 *
 * <p>三块职责：<b>目标物槽</b>（玩家要处理的东西）、<b>充能计数</b>（旧逻辑，调试用）、
 * <b>合成仪式状态机</b>。客户端只读 {@link #getTimer()} 推算动画，不需要额外网络包。</p>
 *
 * <h3>仪式怎么开始</h3>
 * <p>不是玩家右键祭坛，而是<b>玩家手动激活底下那个信标</b>。祭坛每 10 tick 看一次
 * {@code beacon.getBeamSections()} 是否从空变非空，那一刻才开始查配方。
 * 玩家刚在信标 GUI 里点完效果、转身就能看到法阵开始画。</p>
 *
 * <h3>材料怎么消耗</h3>
 * <p>渐进消耗：每到一个节拍吃掉一个基座上的材料，同时把它的副本记进
 * {@link #consumedItems}。仪式被中断时全部吐回去，所以玩家不会因为
 * "信标灭了" 这种外部原因白丢东西。</p>
 *
 * <h3>时序（tick，20/s）</h3>
 * <pre>
 *   0 ~  10   外圆环淡入
 *  20 ~  30   中心花淡入
 *  40 ~ 112   12 个符文逐个出现（每个 6 tick），每 6 tick 吃掉一个材料
 * 112         末影龙吼
 * 132 ~ 172   整体反向淡出
 * 172         结束：信标打回未激活
 * </pre>
 */
public class AltarBlockEntity extends BlockEntity {

    /** 12 个钟位符文。 */
    public static final int RUNE_COUNT = 12;

    public static final int RING_START = 0;
    public static final int CORE_START = 20;
    public static final int RUNE_START = 40;
    public static final int RUNE_STEP = 6;
    /** 龙吼那一 tick。 */
    public static final int FINISH_TICK = RUNE_START + RUNE_STEP * RUNE_COUNT;
    public static final int FADE_START = FINISH_TICK + 20;
    public static final int TOTAL_TICKS = FADE_START + 40;

    private static final String TAG_CHARGE = "Charge";
    private static final String TAG_TIMER = "Timer";
    private static final String TAG_RECIPE = "Recipe";
    private static final String TAG_TARGET = "Target";
    private static final String TAG_CONSUMED = "Consumed";

    private int charge = 0;

    /** -1 表示没在跑仪式；>=0 是已经过的 tick。 */
    private int timer = -1;

    private String recipeId = "";

    /** 祭坛自己的目标物槽：要处理的那个东西。 */
    private final ItemStackHandler target = new ItemStackHandler(1) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private LazyOptional<IItemHandler> targetCap = LazyOptional.empty();

    /** 已经被吃掉的基座材料副本，中断时原样吐回去。 */
    private final List<ItemStack> consumedItems = new ArrayList<>();

    public AltarBlockEntity(BlockPos pos, BlockState state) {
        super(XlBlocks.ALTAR_BE.get(), pos, state);
    }

    // ---------------------------------------------------------------- 目标物槽

    public ItemStack getTarget() {
        return target.getStackInSlot(0);
    }

    public void setTarget(ItemStack stack) {
        target.setStackInSlot(0, stack);
        setChanged();
    }

    public boolean hasTarget() {
        return !getTarget().isEmpty();
    }

    private void refreshCap() {
        if (targetCap.isPresent()) {
            return;
        }
        targetCap = LazyOptional.of(() -> target);
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap,
                                                      @Nullable net.minecraft.core.Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            refreshCap();
            return targetCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        targetCap.invalidate();
        targetCap = LazyOptional.empty();
    }

    // ---------------------------------------------------------------- 充能（旧）

    public int getCharge() {
        return charge;
    }

    public void setCharge(int value) {
        this.charge = Math.max(0, Math.min(RUNE_COUNT, value));
        setChanged();
    }

    public void advance() {
        if (charge < RUNE_COUNT) {
            setCharge(charge + 1);
        }
    }

    public void reset() {
        setCharge(0);
    }

    public boolean isFull() {
        return charge >= RUNE_COUNT;
    }

    // ---------------------------------------------------------------- 仪式

    public boolean isRunning() {
        return timer >= 0;
    }

    public int getTimer() {
        return timer;
    }

    public String getRecipeId() {
        return recipeId;
    }

    public void start(ResourceLocation recipe) {
        this.timer = 0;
        this.recipeId = recipe == null ? "" : recipe.toString();
        this.consumedItems.clear();
        setChanged();
    }

    /**
     * 中断仪式。
     *
     * <p><b>已经吃掉的材料不退</b> —— 这是刻意的：仪式是一笔已经付出去的代价，
     * 中途被拆信标 / 抽走材料就该白花。仍然留在基座上的那部分不会丢，
     * 玩家随时能拿回来。</p>
     *
     * <p>目标物（祭坛槽里那个）会还到玩家手上或掉在祭坛边上，因为它是"要处理的东西"，
     * 不是代价。</p>
     */
    public void abort() {
        if (timer < 0 && consumedItems.isEmpty()) {
            return;
        }
        this.timer = -1;
        this.recipeId = "";
        this.consumedItems.clear();   // 吃掉的不退
        dropTarget();
        setChanged();
    }

    /** 目标物还回去：仪式没做完，玩家的东西不该消失。 */
    private void dropTarget() {
        ItemStack stack = getTarget();
        if (stack.isEmpty() || level == null) {
            return;
        }
        setTarget(ItemStack.EMPTY);
        Containers.dropItemStack(level,
                worldPosition.getX() + 0.5, worldPosition.getY() + 1.2, worldPosition.getZ() + 0.5,
                stack.copy());
    }

    /** 调试用：跳过信标与配方检查，直接把仪式跑起来。 */
    public void forceStartForDebug() {
        start(new ResourceLocation("xlvergilbaubles", "debug"));
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }

        // 仪式只由「玩家把目标物放进祭坛」触发（见 AltarBlock#tryInsert），
        // 这里不再自动轮询 —— 否则会绕过放过物品时的全部条件检测。
        if (timer < 0) {
            return;
        }

        // 中断检查：信标灭了 / 基座被挖了，立刻中止并退材料
        if (!AltarStructure.isBeaconActive(level, worldPosition)) {
            abort();
            return;
        }

        consumeAt(timer);
        if (timer == FINISH_TICK) {
            finishCrafting(server);
        }
        timer++;
        if (timer >= TOTAL_TICKS) {
            timer = -1;
            recipeId = "";
            AltarStructure.resetBeacon(level, worldPosition);
        }
        setChanged();
        server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /**
     * 在 {@code tick} 这一拍吃掉一个基座材料。
     *
     * <p>节拍与符文出现同步（{@link #RUNE_START} + k × {@link #RUNE_STEP}），
     * 所以看起来是"符文亮一个、材料少一个"。</p>
     */
    private void consumeAt(int tick) {
        if (tick < RUNE_START) {
            return;
        }
        int rel = tick - RUNE_START;
        if (rel % RUNE_STEP != 0) {
            return;
        }
        int index = rel / RUNE_STEP;
        if (index >= RUNE_COUNT) {
            return;
        }
        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, worldPosition);
        if (filled.isEmpty()) {
            return;
        }
        AltarPedestals.Slot slot = filled.get(0);
        consumedItems.add(slot.stack().copy());
        slot.pedestal().extractAll();
        setChanged();
    }

    /**
     * 信标被点亮的那一瞬间把仪式踢起来。
     *
     * <p>配方和成就门都在这里判：不满足就什么都不做，玩家看到的是
     * "信标亮了但法阵没起来"，配合右键提示能自己找到原因。</p>
     */
    private void tryStart(ServerLevel server) {
        if (timer >= 0) {
            return;
        }
        if (!AltarStructure.isBeaconActive(level, worldPosition)) {
            return;
        }
        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, worldPosition);
        if (filled.isEmpty()) {
            return;
        }

        net.minecraft.world.entity.player.Player nearby = level.getNearestPlayer(
                worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                32.0, false);

        for (AltarRecipe recipe : server.getRecipeManager()
                .getAllRecipesFor(XlAltarRecipes.ALTAR_TYPE.get())) {
            if (!recipe.matchesPedestals(filled)) {
                continue;
            }
            if (!recipe.matchesTarget(getTarget())) {
                continue;
            }
            if (nearby != null && !recipe.advancementMet(nearby)) {
                continue;
            }
            if (recipe.requireOwner() && !ownerMatches(getTarget(), nearby)) {
                continue;
            }
            start(recipe.getId());
            level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE,
                    SoundSource.BLOCKS, 2.0F, 1.2F);
            return;
        }
    }

    /**
     * 目标物是否绑在「这个人」身上。
     *
     * <p>配方开了 {@code require_owner} 才走这里。没绑定、绑的是别人、或者根本没人触发，
     * 一律算不匹配 —— 让仪式静默不启动，玩家自己会去翻右键提示。</p>
     */
    private static boolean ownerMatches(ItemStack targetStack, @Nullable net.minecraft.world.entity.player.Player player) {
        if (player == null || targetStack.isEmpty()) {
            return false;
        }
        String bound = com.xlxyvergil.xlvergilbaubles.items.XlBoundCurioItem.boundPlayerId(targetStack);
        return !bound.isEmpty() && bound.equals(player.getStringUUID());
    }

    /** 走到终点：产成品、清空目标物槽、放龙吼。材料在 {@link #consumeAt} 里已经吃完了。 */
    private void finishCrafting(ServerLevel server) {
        level.playSound(null, worldPosition, SoundEvents.ENDER_DRAGON_GROWL,
                SoundSource.BLOCKS, 6.0F, 0.85F);

        if (recipeId.isEmpty()) {
            return;
        }
        AltarRecipe recipe = server.getRecipeManager()
                .byKey(new ResourceLocation(recipeId))
                .filter(r -> r instanceof AltarRecipe)
                .map(r -> (AltarRecipe) r)
                .orElse(null);
        if (recipe == null) {
            return;
        }

        ItemStack targetStack = getTarget();
        ItemStack result = recipe.assembleWithTarget(targetStack, server.registryAccess());
        Containers.dropItemStack(level,
                worldPosition.getX() + 0.5, worldPosition.getY() + 1.6, worldPosition.getZ() + 0.5,
                result);

        // 目标物被"处理"掉了：产物已经继承它该继承的 NBT
        setTarget(ItemStack.EMPTY);

        // 这里**不发成就**。成就的判定标准是"玩家身上出现这件物品"，
        // 由 XlItemAchievements 在拾取 / 扫背包时统一处理。
        // 这样同一件东西不管是祭坛做的、交易来的还是地上捡的，判定完全一致。
    }

    // ---------------------------------------------------------------- NBT

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt(TAG_CHARGE, charge);
        tag.putInt(TAG_TIMER, timer);
        tag.putString(TAG_RECIPE, recipeId);

        tag.put(TAG_TARGET, target.serializeNBT());

        ListTag list = new ListTag();
        for (ItemStack stack : consumedItems) {
            list.add(stack.save(new CompoundTag()));
        }
        tag.put(TAG_CONSUMED, list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.charge = tag.getInt(TAG_CHARGE);
        this.timer = tag.contains(TAG_TIMER) ? tag.getInt(TAG_TIMER) : -1;
        this.recipeId = tag.getString(TAG_RECIPE);
        if (tag.contains(TAG_TARGET)) {
            target.deserializeNBT(tag.getCompound(TAG_TARGET));
        }

        consumedItems.clear();
        ListTag list = tag.getList(TAG_CONSUMED, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            consumedItems.add(ItemStack.of(list.getCompound(i)));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_TIMER, timer);
        tag.putInt(TAG_CHARGE, charge);
        tag.put(TAG_TARGET, target.serializeNBT());
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection,
                             net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() != null) {
            load(packet.getTag());
        }
    }

    // ---------------------------------------------------------------- 客户端登记

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if (level.isClientSide) {
            com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.track(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.untrack(this);
        }
        if (level != null && !level.isClientSide) {
            // 方块被拆：目标物还给玩家，已消耗的材料不退
            dropTarget();
            consumedItems.clear();
        }
    }

    /**
     * 保持方块本身的 AABB，<b>不要</b>扩大到法阵范围。
     *
     * <p>踩过的坑：把 bbox 撑到 17×15×17 之后，它必然跨过 section 边界（16 格一段），
     * 而 {@code LevelRenderer} 是「每个包含该 BE 的 RenderChunk 各画一次」——
     * 于是同一个法阵被画了 2~4 遍，错开半个 section，看起来就是「两朵花、符文全重影」。</p>
     */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition);
    }
}
