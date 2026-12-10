package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarItemHolder;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.multiblock.AltarMultiBlock;
import com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient;
import com.xlxyvergil.xlvergilbaubles.client.fx.AltarPhotonEffects;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * 祭坛的占位方块实体：每格一份，只有渲染宿主那格跑仪式状态机。
 *
 * <p>职责：目标物槽、充能计数、仪式状态机、逐格物品与原方块。客户端只读 {@link #getTimer()} 推算动画。
 * 材料渐进消耗，副本记进 {@link #consumedItems} 随存档保存；中断时已吃掉的<b>不退</b>。</p>
 *
 * <h3>时序（tick，20/s；与 1.20.1 一致，视觉全部由 Photon 流光承载）</h3>
 * <pre>
 *    0 ~  40   准备期（法阵常驻全亮，不再按节拍淡入）
 *   40 ~ 520   12 个符文每隔 40 tick 亮起一个，每 40 tick 吃掉一个材料（基座→核心能量流）
 *  520 ~ 600   吸收期：基座材料化成 Photon 流光被吸进金色核心
 *  600 ~ 617   最后一批吸收流光还在飞（STREAM_TRAVEL_TICKS=17）
 *  617         流光落定：目标物被吸净、从台上消失，法阵与核心开始淡出（ABSORB_END）
 *  617 ~ 667   反向输出：核心把成品的流光洒回祭坛，渐渐凝成实物
 *  667         成品落到祭坛上（OUTPUT_TICK）
 *  677         淡出结束（TOTAL_TICKS）
 * </pre>
 */
public class AltarStructureBlockEntity extends BlockEntity implements AltarItemHolder {

    /** 12 个钟位符文。 */
    public static final int RUNE_COUNT = 12;

    public static final int RING_START = 0;
    public static final int CORE_START = 20;
    public static final int RUNE_START = 40;
    public static final int RUNE_STEP = 40;

    /** 12 个符文全部亮起、进入吸收期的那一拍。 */
    public static final int ABSORB_START = RUNE_START + RUNE_STEP * RUNE_COUNT;

    /** 吸收期时长（4 秒 = 80 tick）。 */
    public static final int ABSORB_TICKS = 80;

    /** 最后一批吸收流光发出那一拍。 */
    public static final int SHARD_END = ABSORB_START + ABSORB_TICKS;

    /**
     * 流光飞行时长（tick）：Photon 能量流从基座到核心的标定寿命。
     * 与 altar_stream.fx 的 startLifetime（14~20，中值 17）对齐 ——
     * 时序常量用它保证「流光还在飞、物品不能先消失」。
     */
    public static final int STREAM_TRAVEL_TICKS = 17;

    /**
     * 吸收收尾那一拍：最后一批流光落定，台上那件东西被吸净、从槽里消失。
     *
     * <p><b>必须等流光飞完：</b>{@link #SHARD_END} 发出的那批流光还要
     * {@link #STREAM_TRAVEL_TICKS} tick 才抵达核心。物品如果和最后一批流光同时消失，
     * 观感是「东西还在台上、流光却已经断了」—— 消失点必须落在流光落定点。</p>
     *
     * <p>法阵与核心也从这一拍开始淡出：吸收一结束就该收场。</p>
     */
    public static final int ABSORB_END = SHARD_END + STREAM_TRAVEL_TICKS;

    /** 反向输出时长（2.5 秒 = 50 tick）。 */
    public static final int OUTFLOW_SPAN = 50;

    /** 最后一批输出流光发出那一拍（还要飞 {@code STREAM_TRAVEL_TICKS} 才落到祭坛上）。 */
    public static final int OUTFLOW_END = ABSORB_END + OUTFLOW_SPAN - STREAM_TRAVEL_TICKS;

    /** 成品落到祭坛上那一拍 = 最后一批输出碎屑的落定点。 */
    public static final int OUTPUT_TICK = ABSORB_END + OUTFLOW_SPAN;

    /** 淡出开始那一拍，与吸收收尾同一拍。 */
    public static final int FADE_START = ABSORB_END;

    /** 淡出时长（3 秒 = 60 tick）。 */
    public static final int FADE_TICKS = 60;

    public static final int TOTAL_TICKS = FADE_START + FADE_TICKS;

    /** 金色核心的悬浮高度（格，相对<b>渲染宿主</b>底面）。客户端渲染与粒子终点共用。 */
    public static final double CORE_HEIGHT = 4.5D;

    /** 基座上方物品的渲染高度（相对基座方块底面）。碎片的起点必须和它对齐。 */
    public static final double PEDESTAL_ITEM_HEIGHT = 1.05D;

    /**
     * 祭坛主槽上方物品的渲染高度（相对<b>渲染宿主</b>底面，即祭坛方块底面 + 1 格）。
     *
     * <p>吸收期碎的正是这件东西，碎片起点必须和它重合。渲染宿主比祭坛方块低一层，所以比旧值大 1。</p>
     */
    public static final double ALTAR_ITEM_HEIGHT = 2.55D;

    private static final String TAG_CHARGE = "Charge";
    private static final String TAG_TIMER = "Timer";
    private static final String TAG_RECIPE = "Recipe";
    private static final String TAG_TARGET = "Target";
    private static final String TAG_CONSUMED = "Consumed";
    private static final String TAG_SHOW_BLUEPRINT = "ShowBlueprint";
    private static final String TAG_ABSORBED = "Absorbed";
    private static final String TAG_PENDING = "Pending";
    private static final String TAG_ABSORB_START = "AbsorbStart";
    private static final String TAG_FORMED = "Formed";
    private static final String TAG_STORED = "StoredState";
    private static final String TAG_ITEM = "StoredItem";
    private static final String TAG_HOST_POS = "HostPos";
    private static final String TAG_POS_LIST = "PosList";
    private static final String TAG_CAN_PLACE = "CanPlaceItem";
    private static final String TAG_RENDER_MODEL = "RenderModel";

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

    /** 已经被吃掉的基座材料副本。 */
    private final List<ItemStack> consumedItems = new ArrayList<>();

    /**
     * 在 {@link #ABSORB_END} 被吸净的目标物。
     *
     * <p>槽在同一拍就清空了，但产物的 NBT 继承要靠这份副本，所以留到 {@link #OUTPUT_TICK} 才丢，
     * 并且随存档保存：否则在这 50 tick 里退出游戏，玩家的东西会连 NBT 一起被吞掉。</p>
     */
    private ItemStack absorbedTarget = ItemStack.EMPTY;

    /** 在 {@link #ABSORB_END} 就算好的成品，等 {@link #OUTPUT_TICK} 落盘。反向碎屑要拿它当贴图。 */
    private ItemStack pendingResult = ItemStack.EMPTY;

    /**
     * 祭坛上那件东西「真正开始被吸」的那一拍；-1 表示还没开始。
     *
     * <p>起点不是固定的 {@link #ABSORB_START}：基座材料被吃空的时刻取决于配方要几个材料，
     * 客户端拿这个值算缩小比例，碎屑和缩放才会同步。</p>
     */
    private int absorbStartTick = -1;

    /** 这座祭坛的设计图虚影开关，客户端只读。 */
    private boolean showBlueprint;

    /** 这座祭坛的多方块结构是否已成型（只有渲染宿主那格为 true）。 */
    private boolean formed;

    /** 这格被结构覆盖前的原方块，破坏时还原。 */
    private BlockState storedState = Blocks.AIR.defaultBlockState();

    /** 这一格放着的物品（材料或核心物）。 */
    private ItemStack storedItem = ItemStack.EMPTY;

    /** 模型宿主那格的坐标（= 祭坛方块下方一格），挖任意格时靠它找回状态机。 */
    private BlockPos hostPos = BlockPos.ZERO;

    /**
     * 整座结构的世界坐标。
     *
     * <p>拆除时按这份列表逐格还原，不能用公式重新推算：模型宿主是「祭坛方块下方一格」，
     * 推算会整体偏移一层。</p>
     */
    private List<BlockPos> posList = List.of();

    /** 这一格是不是模型宿主（整座结构里只有一格为 true）。 */
    private boolean renderModel;

    /** 这一格能不能放物品（12 个基座 + 核心格）。 */
    private boolean canPlaceItem;

    public AltarStructureBlockEntity(BlockPos pos, BlockState state) {
        super(XlBlocks.ALTAR_STRUCTURE_BE.get(), pos, state);
    }

    // ---------------------------------------------------------------- 格子数据

    public List<BlockPos> getPosList() {
        return posList;
    }

    public void setPosList(List<BlockPos> list) {
        this.posList = List.copyOf(list);
        setChanged();
    }

    public BlockState getStoredState() {
        return storedState;
    }

    /** 成型时由多方块建造流程调用：记住这一格原来的方块、能否放物品、是不是模型宿主。 */
    public void setup(BlockState stored, boolean placeable, boolean render) {
        this.storedState = stored;
        setCanPlaceItem(placeable);
        setRenderModel(render);
        setChanged();
    }

    public void setStoredItem(ItemStack stack) {
        this.storedItem = stack;
        setChanged();
        // 必须显式推包：客户端靠这份数据画基座上方悬浮的物品
        syncToClients();
    }

    @Override
    public ItemStack getStored() {
        return storedItem;
    }

    @Override
    public ItemStack extractAll() {
        ItemStack out = storedItem;
        storedItem = ItemStack.EMPTY;
        setChanged();
        syncToClients();
        return out;
    }

    public BlockPos getHostPos() {
        return hostPos;
    }

    public void setHostPos(BlockPos host) {
        this.hostPos = host.immutable();
        setChanged();
    }

    public boolean isRenderModel() {
        return renderModel;
    }

    public void setRenderModel(boolean render) {
        this.renderModel = render;
        setChanged();
    }

    /**
     * 「祭坛方块」的坐标 —— 12 个基座的位置表全部以它为原点，而本方块实体挂在它<b>下方一格</b>。
     *
     * <p>凡是查基座/基座槽位的地方都必须用这个，用 {@code worldPosition} 会把整圈基座查低一层。</p>
     */
    public BlockPos altarPos() {
        return worldPosition.above();
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        // 法阵只在宿主格画（整座一份）。此处 renderModel 多半还没从存档读出来，真正登记在 loadAdditional 里
        if (level.isClientSide && isRenderModel()) {
            ClientSink.track(this);
        }
    }

    public boolean canPlaceItem() {
        return canPlaceItem;
    }

    protected void setCanPlaceItem(boolean can) {
        this.canPlaceItem = can;
        setChanged();
    }

    // ---------------------------------------------------------------- 目标物槽

    public ItemStack getTarget() {
        return target.getStackInSlot(0);
    }

    /** 662 之前给客户端看的「预告产物」，662 落盘后清空。 */
    public ItemStack getPendingResult() {
        return pendingResult;
    }

    /** 祭坛目标物开始被吸的那一拍；-1 表示还没开始。客户端拿它算缩小比例。 */
    public int getAbsorbStartTick() {
        return absorbStartTick;
    }

    public void setTarget(ItemStack stack) {
        target.setStackInSlot(0, stack);
        setChanged();
        syncToClients();
    }

    /**
     * 把方块实体数据推给客户端。
     *
     * <p>{@code setChanged()} 只标脏、等下一次存档才写盘，**不会**发网络包 —— 槽位变动时必须
     * 显式推一次，否则客户端一直显示旧物品。</p>
     */
    public void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public boolean hasTarget() {
        return !getTarget().isEmpty();
    }

    // ---------------------------------------------------------------- 设计图虚影

    public boolean isShowBlueprint() {
        return showBlueprint;
    }

    /** 只在服务端调用：标记随 BE 存档，同时推一次数据包。客户端 load 里直接赋值字段。 */
    public void setShowBlueprint(boolean show) {
        if (this.showBlueprint == show) {
            return;
        }
        this.showBlueprint = show;
        setChanged();
        syncToClients();
    }

    /** 反转开关，返回反转后的状态。 */
    public boolean toggleShowBlueprint() {
        setShowBlueprint(!showBlueprint);
        return showBlueprint;
    }

    // ---------------------------------------------------------------- 成型 / 解散

    public void setFormed(boolean value) {
        this.formed = value;
        setChanged();
    }

    public boolean isFormed() {
        return formed;
    }

    /**
     * 把除自己以外的每一格还原成各自 {@code storedState} 里记的原方块。
     *
     * <p>用自身 BE 里的 posList 而不是回头找模型宿主：每一格都带完整 posList，所以挖任意一格
     * 都能就地解散整座结构。自己那格<b>故意不还原</b> —— 它正被玩家挖掉，由
     * {@link AltarStructureBlock#playerWillDestroy} 把原方块作为掉落物还回去。</p>
     */
    public void restoreAllExceptSelf() {
        if (level == null || level.isClientSide) {
            return;
        }
        for (BlockPos pos : posList) {
            if (pos.equals(worldPosition)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof AltarStructureBlockEntity other) {
                BlockState restore = other.getStoredState();
                if (restore != null && !restore.isAir()) {
                    level.setBlock(pos, restore, Block.UPDATE_ALL);
                }
            }
        }
        // 物品栏里的东西往外吐，别跟着占位方块一起消失
        if (!storedItem.isEmpty()) {
            Block.popResource(level, worldPosition.above(), storedItem);
            storedItem = ItemStack.EMPTY;
        }
        this.formed = false;
        this.renderModel = false;
        AltarMultiBlock.removeLight(level, hostPos.above());
        level.playSound(null, worldPosition, SoundEvents.BEACON_DEACTIVATE,
                SoundSource.BLOCKS, 2.0F, 1.1F);
    }

    /** 解散成型：全部还原成原方块，包括自己这一格。正在跑的仪式按中断处理（已吃掉的料不退）。 */
    public void disband() {
        if (level == null || level.isClientSide) {
            return;
        }
        // 自己那格的原方块先取出来 —— 一旦 setBlock 换掉自己，这个 BE 就被移除了
        BlockState selfState = this.storedState;
        for (BlockPos pos : posList) {
            if (pos.equals(worldPosition)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof AltarStructureBlockEntity other) {
                BlockState restore = other.getStoredState();
                if (restore != null && !restore.isAir()) {
                    level.setBlock(pos, restore, Block.UPDATE_ALL);
                }
            }
        }
        if (!storedItem.isEmpty()) {
            Block.popResource(level, worldPosition.above(), storedItem);
            storedItem = ItemStack.EMPTY;
        }
        this.formed = false;
        this.renderModel = false;
        AltarMultiBlock.removeLight(level, hostPos.above());
        level.playSound(null, worldPosition, SoundEvents.BEACON_DEACTIVATE,
                SoundSource.BLOCKS, 2.0F, 1.1F);
        abort();
        // 最后才换自己：此后本 BE 已从世界移除，不能再碰任何字段
        if (selfState != null && !selfState.isAir()) {
            level.setBlock(worldPosition, selfState, Block.UPDATE_ALL);
        }
    }

    // ---------------------------------------------------------------- 充能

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
        this.absorbedTarget = ItemStack.EMPTY;
        this.pendingResult = ItemStack.EMPTY;
        this.absorbStartTick = -1;
        setChanged();
    }

    /**
     * 中断仪式。
     *
     * <p>已经吃掉的材料<b>不退</b>：仪式是一笔已付出去的代价，中途拆结构 / 抽走材料就该白花；
     * 仍留在基座上的那部分不会丢。目标物会掉在祭坛边上 —— 它是「要处理的东西」，不是代价。</p>
     */
    public void abort() {
        if (timer < 0 && consumedItems.isEmpty()) {
            return;
        }
        this.timer = -1;
        this.recipeId = "";
        this.consumedItems.clear();   // 吃掉的不退
        dropTarget();
        dropAbsorbedTarget();         // 已经吸进核心的那份也得吐出来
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

    /**
     * 已被吸进核心的目标物还回去。
     *
     * <p>{@link #ABSORB_END} 之后槽里已经是空的，{@link #dropTarget()} 抓不到东西，所以中断 /
     * 拆方块时必须单独处理这一份。未落盘的成品直接丢弃 —— 那是没做完的仪式。</p>
     */
    private void dropAbsorbedTarget() {
        this.pendingResult = ItemStack.EMPTY;
        this.absorbStartTick = -1;
        if (absorbedTarget.isEmpty()) {
            return;
        }
        ItemStack stack = absorbedTarget;
        this.absorbedTarget = ItemStack.EMPTY;
        if (level == null) {
            return;
        }
        Containers.dropItemStack(level,
                worldPosition.getX() + 0.5, worldPosition.getY() + 1.2, worldPosition.getZ() + 0.5,
                stack.copy());
    }

    /** 上一客户端 tick 的 timer：检测「跨过」某拍，爆发粒子只放一次。 */
    private int prevClientTimer = -1;

    /**
     * 客户端每 tick 的特效驱动（只在模型宿主格跑，与 1.20.1 一致）。
     *
     * <p>成型后常驻法阵光效（Photon ambient）；合成时叠加脉冲波纹 + 仪式特效
     * （能量流 / 吸收光束 / 反向输出流 / 升腾光柱 / 核心光晕 / 基座光柱），全部由
     * {@link AltarPhotonEffects} 驱动。另有法阵边缘火花与吸收收尾 / 成品落定两拍的
     * 原版粒子爆发点缀。超出 128 格渲染范围或祭坛解散时全停。</p>
     *
     * <p>全部客户端本地生成，不走网络包 —— 纯观感，丢几个无所谓。</p>
     */
    public void clientTick() {
        if (level == null || !isRenderModel()) {
            // 祭坛解散 / 方块拆除 / 区块卸载：全停（含常驻法阵）
            AltarPhotonEffects.stopAll(worldPosition);
            prevClientTimer = timer;
            return;
        }
        // 模型渲染范围 128 格：超出则模型不渲染，常驻特效也一并停（避免远处孤儿粒子）
        if (!AltarPhotonEffects.inRenderRange(worldPosition)) {
            AltarPhotonEffects.stopAll(worldPosition);
            prevClientTimer = timer;
            return;
        }
        // 法阵常驻：成型后一直显示常驻光效（贴图/符文全亮旋转/环流/光尘等）
        AltarPhotonEffects.ensureAmbient(level, worldPosition);
        if (timer < 0) {
            // 没在合成：仅停仪式特效，保留常驻法阵
            if (prevClientTimer >= 0) {
                AltarPhotonEffects.stopRitual(worldPosition);
            }
            prevClientTimer = timer;
            return;
        }
        // 合成中：额外叠加向外扩散的脉冲波纹 + 仪式特效
        AltarPhotonEffects.setPulse(level, worldPosition, true);
        double coreX = worldPosition.getX() + 0.5D;
        double coreY = worldPosition.getY() + CORE_HEIGHT;
        double coreZ = worldPosition.getZ() + 0.5D;

        // ① 符文字流：基座 → 核心，由 Photon 螺旋拖尾能量流渲染（每 tick 驱动）。
        //    效果参数在 ldlib2/assets/xlvergilbaubles/fx/altar_stream.fx，编辑器可调。
        AltarPhotonEffects.tickStreams(level, worldPosition, timer);

        // ② 法阵边缘火花：随机钟位、缓缓下飘，整段仪式都有。
        // 半径/高度读 AltarSigilClient 的公开常量 —— 法阵放大到 32 格后这里自动跟着走。
        if (timer % 4 == 0) {
            double th = level.random.nextDouble() * Math.PI * 2.0D;
            double r = AltarSigilClient.RUNE_RING_R;
            level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    coreX + Math.cos(th) * r,
                    worldPosition.getY() + AltarSigilClient.SIGIL_Y,
                    coreZ + Math.sin(th) * r,
                    (level.random.nextDouble() - 0.5D) * 0.02D,
                    -0.01D - level.random.nextDouble() * 0.02D,
                    (level.random.nextDouble() - 0.5D) * 0.02D);
        }

        // ③a 吸收收尾：核心一圈白色火花向外迸开 + Photon 全向拖尾爆发
        if (prevClientTimer < ABSORB_END && timer >= ABSORB_END) {
            AltarPhotonEffects.burstAbsorb(level, worldPosition);
            for (int i = 0; i < 12; i++) {
                double th = i / 12.0D * Math.PI * 2.0D;
                level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                        coreX, coreY, coreZ,
                        Math.cos(th) * 0.08D, 0.02D, Math.sin(th) * 0.08D);
            }
        }

        // ③b 成品落定：祭坛上方一圈火花 + 几枚归巢符文，配合冲击波环
        if (prevClientTimer < OUTPUT_TICK && timer >= OUTPUT_TICK) {
            AltarPhotonEffects.burstOutput(level, worldPosition);
            double iy = worldPosition.getY() + ALTAR_ITEM_HEIGHT;
            for (int i = 0; i < 24; i++) {
                double th = i / 24.0D * Math.PI * 2.0D;
                level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                        coreX, iy, coreZ,
                        Math.cos(th) * 0.12D, 0.03D + level.random.nextDouble() * 0.04D, Math.sin(th) * 0.12D);
            }
            for (int i = 0; i < 6; i++) {
                double th = level.random.nextDouble() * Math.PI * 2.0D;
                level.addParticle(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                        coreX, iy, coreZ,
                        Math.cos(th) * 1.5D, 0.8D + level.random.nextDouble(), Math.sin(th) * 1.5D);
            }
        }

        prevClientTimer = timer;
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        // 仪式只由「玩家把目标物放进祭坛」触发，这里不再自动轮询 —— 否则会绕过放物品时的条件检测
        if (timer < 0) {
            return;
        }
        // 中断检查：成型被解散（结构缺格 / 玩家手动解散）时立刻中止
        if (!formed) {
            abort();
            return;
        }

        consumeAt(timer);
        auraTick(timer);
        if (timer == ABSORB_END) {
            // 吸收收尾：目标物被吸净；成品同时先算好，反向碎屑要拿它当贴图
            absorbTarget(server);
        }
        if (timer == OUTPUT_TICK) {
            placeResult();
        }
        timer++;
        if (timer >= TOTAL_TICKS) {
            // 收场音：一发清脆的信标升调 + 一层低音量的附魔台余韵
            level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT,
                    SoundSource.BLOCKS, 1.6F, 1.0F);
            level.playSound(null, worldPosition, SoundEvents.ENCHANTMENT_TABLE_USE,
                    SoundSource.BLOCKS, 0.9F, 1.25F);
            timer = -1;
            recipeId = "";
        }
        setChanged();
        server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /**
     * 仪式期间每 tick 的观感与保护：锁基座、记吸收起点。
     *
     * <p><b>为什么要锁</b>：材料按节拍逐个吃掉，玩家如果在被吃掉之前把基座上的东西拿走，
     * 配方就永远凑不齐。基座锁只拦外部取放，{@link AltarItemHolder#extractForRitual()} 照样能拿。</p>
     *
     * <p><b>视觉全部交给 Photon</b>：基座→核心的多彩流光拖尾（altar_stream.fx）、
     * 核心→祭坛的成品凝聚流光（altar_outflow.fx）都在客户端 {@link #clientTick()} 里
     * 由 {@link AltarPhotonEffects} 驱动。服务端这里只管锁基座、记吸收起点 ——
     * 不再发任何碎屑粒子包（旧的 AltarShardParticleOption 路径已废弃，与 1.20.1 一致）。</p>
     *
     * <p>时序常量（{@link #SHARD_END} / {@link #ABSORB_END} / {@link #OUTFLOW_END}）
     * 保持不变：它们现在约束的是 Photon 流光的发射窗口与成品落盘节拍。</p>
     */
    private void auraTick(int tick) {
        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, altarPos());

        for (AltarPedestals.Slot slot : filled) {
            slot.holder().lock();
        }

        // 吸收期起点：基座材料吃空（或进入吸收期）时记下第一拍，
        // 客户端据此算目标物的缩小/飞入进度。纯状态记录，不发粒子。
        if (tick >= RUNE_START && tick <= SHARD_END) {
            if (tick >= ABSORB_START || filled.isEmpty()) {
                if (absorbStartTick < 0 && !getTarget().isEmpty()) {
                    absorbStartTick = tick;
                }
            }
        }
    }

    /**
     * 在 {@code tick} 这一拍吃掉一个基座材料。
     *
     * <p>节拍与符文出现同步（{@link #RUNE_START} + k × {@link #RUNE_STEP}），
     * 所以看起来是「符文亮一个、材料少一个」。</p>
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
        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, altarPos());
        if (filled.isEmpty()) {
            return;
        }
        AltarPedestals.Slot slot = filled.get(0);
        consumedItems.add(slot.stack().copy());
        // 仪式期间基座是锁的，必须走 extractForRitual 才拿得出来
        slot.holder().extractForRitual();
        setChanged();
    }

    /**
     * 吸收收尾：把台上那件东西「吸进核心」。
     *
     * <p>槽在这一拍清空；副本留在 {@link #absorbedTarget} 里供产物继承 NBT，成品在这里先算出来。
     * 算不出成品（配方被数据包撤掉等）就原样留在槽里不吸，交给中断逻辑正常还回去。</p>
     */
    private void absorbTarget(ServerLevel server) {
        ItemStack onAltar = getTarget();
        if (onAltar.isEmpty()) {
            return;
        }
        ItemStack source = onAltar.copy();
        ItemStack result = computeResult(server, source);
        if (result.isEmpty()) {
            return;
        }
        this.absorbedTarget = source;
        this.pendingResult = result;
        setTarget(ItemStack.EMPTY);
    }

    /** 按当前配方把 {@code source} 加工成产物；配方缺失或类型不符时返回空。 */
    private ItemStack computeResult(ServerLevel server, ItemStack source) {
        if (recipeId.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ResourceLocation key = ResourceLocation.tryParse(recipeId);
        if (key == null) {
            return ItemStack.EMPTY;
        }
        // 1.21.1：配方查询一律返回 RecipeHolder，配方本体不再持有 id
        RecipeHolder<?> holder = server.getRecipeManager().byKey(key).orElse(null);
        if (holder == null || !(holder.value() instanceof AltarRecipe recipe)) {
            return ItemStack.EMPTY;
        }
        return recipe.assembleWithTarget(source, server.registryAccess());
    }

    /**
     * 反向输出走完：成品落到祭坛上等玩家取。
     *
     * <p>产物<b>不掉落</b>，而是留在目标物槽里 —— 玩家空手右键祭坛取走。成就不在这里发，
     * 由成就扫描统一判定「玩家身上出现这件物品」。</p>
     */
    private void placeResult() {
        if (pendingResult.isEmpty()) {
            return;
        }
        setTarget(pendingResult);
        this.pendingResult = ItemStack.EMPTY;
        this.absorbedTarget = ItemStack.EMPTY;
    }

    // ---------------------------------------------------------------- NBT

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(TAG_CHARGE, charge);
        tag.putInt(TAG_TIMER, timer);
        tag.putString(TAG_RECIPE, recipeId);
        tag.put(TAG_TARGET, target.serializeNBT(registries));

        ListTag list = new ListTag();
        for (ItemStack stack : consumedItems) {
            // 1.21 的 ItemStack#save 对 EMPTY 抛 IllegalStateException
            if (!stack.isEmpty()) {
                list.add(stack.save(registries));
            }
        }
        tag.put(TAG_CONSUMED, list);
        tag.putBoolean(TAG_SHOW_BLUEPRINT, showBlueprint);
        // 612~662 之间存档 / 换维度：这两份是玩家的东西和已算好的成品，丢一份都是凭空吞物品
        if (!absorbedTarget.isEmpty()) {
            tag.put(TAG_ABSORBED, absorbedTarget.save(registries));
        }
        if (!pendingResult.isEmpty()) {
            tag.put(TAG_PENDING, pendingResult.save(registries));
        }
        tag.putInt(TAG_ABSORB_START, absorbStartTick);
        tag.putBoolean(TAG_FORMED, formed);
        tag.put(TAG_STORED, NbtUtils.writeBlockState(storedState));
        tag.putLong(TAG_HOST_POS, hostPos.asLong());
        tag.putLongArray(TAG_POS_LIST, packPositions(posList));
        tag.putBoolean(TAG_CAN_PLACE, canPlaceItem);
        tag.putBoolean(TAG_RENDER_MODEL, renderModel);
        if (!storedItem.isEmpty()) {
            tag.put(TAG_ITEM, storedItem.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.charge = tag.getInt(TAG_CHARGE);
        this.timer = tag.contains(TAG_TIMER) ? tag.getInt(TAG_TIMER) : -1;
        this.recipeId = tag.getString(TAG_RECIPE);
        if (tag.contains(TAG_TARGET)) {
            target.deserializeNBT(registries, tag.getCompound(TAG_TARGET));
        }
        // 直接赋字段：客户端反序列化时走 setter 会回写并再次发包
        this.showBlueprint = tag.getBoolean(TAG_SHOW_BLUEPRINT);

        consumedItems.clear();
        ListTag list = tag.getList(TAG_CONSUMED, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            consumedItems.add(ItemStack.parseOptional(registries, list.getCompound(i)));
        }

        this.absorbedTarget = tag.contains(TAG_ABSORBED)
                ? ItemStack.parseOptional(registries, tag.getCompound(TAG_ABSORBED)) : ItemStack.EMPTY;
        this.pendingResult = tag.contains(TAG_PENDING)
                ? ItemStack.parseOptional(registries, tag.getCompound(TAG_PENDING)) : ItemStack.EMPTY;
        this.absorbStartTick = tag.contains(TAG_ABSORB_START) ? tag.getInt(TAG_ABSORB_START) : -1;
        // 成型状态：客户端从数据包读、服务端从存档读，两条路径都走这里，不能调 form()/disband()
        this.formed = tag.getBoolean(TAG_FORMED);
        this.storedState = tag.contains(TAG_STORED)
                ? NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound(TAG_STORED))
                : Blocks.AIR.defaultBlockState();
        this.hostPos = tag.contains(TAG_HOST_POS) ? BlockPos.of(tag.getLong(TAG_HOST_POS)) : BlockPos.ZERO;
        long[] posArray = tag.getLongArray(TAG_POS_LIST);
        List<BlockPos> loaded = new ArrayList<>(posArray.length);
        for (long value : posArray) {
            loaded.add(BlockPos.of(value));
        }
        this.posList = List.copyOf(loaded);
        this.canPlaceItem = tag.getBoolean(TAG_CAN_PLACE);
        this.renderModel = tag.getBoolean(TAG_RENDER_MODEL);
        this.storedItem = tag.contains(TAG_ITEM)
                ? ItemStack.parseOptional(registries, tag.getCompound(TAG_ITEM)) : ItemStack.EMPTY;

        // 法阵走 RenderLevelStageEvent、靠静态集合驱动。客户端这条链路是「先 setLevel 再 load」，
        // setLevel 时 renderModel 还是 false，所以只能读完 NBT 之后登记。
        if (level != null && level.isClientSide) {
            if (this.renderModel) {
                ClientSink.track(this);
            } else {
                ClientSink.untrack(this);
            }
        }
    }

    /** 同步给客户端的那份数据；已消耗材料与已吸入的目标物副本纯服务端用，摘掉省带宽。 */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        tag.remove(TAG_CONSUMED);
        tag.remove(TAG_ABSORBED);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private static long[] packPositions(List<BlockPos> positions) {
        long[] packed = new long[positions.size()];
        for (int i = 0; i < positions.size(); i++) {
            packed[i] = positions.get(i).asLong();
        }
        return packed;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            ClientSink.untrack(this);
            // 方块被拆 / 区块卸载：Photon 常驻层跟着清掉，不留孤儿粒子
            AltarPhotonEffects.stopAll(worldPosition);
        }
        if (level != null && !level.isClientSide) {
            // 方块被拆：目标物还给玩家，已消耗的材料不退；已经吸进核心的那份同样要还
            dropTarget();
            dropAbsorbedTarget();
            consumedItems.clear();
        }
    }

    // ---------------------------------------------------------------- 客户端登记

    /**
     * 法阵登记入口。
     *
     * <p>只在 {@code level.isClientSide} 的分支里调用，专用服务器永远不会解析
     * {@code AltarSigilClient} 这个名字。</p>
     */
    static final class ClientSink {

        private ClientSink() {
        }

        static void track(AltarStructureBlockEntity be) {
            com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.track(be);
        }

        static void untrack(AltarStructureBlockEntity be) {
            com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.untrack(be);
        }
    }

    // ---------------------------------------------------------------- 能力

    /**
     * 能力集中登记。
     *
     * <p>NeoForge 1.21 没有可覆写的惰性能力入口，能力必须在 {@link RegisterCapabilitiesEvent}
     * 里声明一次；方块实体本身只持有一个普通的 {@link ItemStackHandler} 字段。</p>
     */
    @EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = EventBusSubscriber.Bus.MOD)
    static final class CapabilityRegistration {

        private CapabilityRegistration() {
        }

        @SubscribeEvent
        public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, XlBlocks.ALTAR_STRUCTURE_BE.get(),
                    (altar, side) -> altar.target);
        }
    }
}
