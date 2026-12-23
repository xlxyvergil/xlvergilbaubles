package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarItemHolder;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.XlAltarRecipes;
import com.xlxyvergil.xlvergilbaubles.altar.multiblock.AltarMultiBlock;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient;
import com.xlxyvergil.xlvergilbaubles.client.fx.AltarFxEffects;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Block;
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
 * <p>三块职责：<b>目标物槽</b>（玩家要处理的东西）、<b>充能计数</b>（调试用）、
 * <b>合成仪式状态机</b>。客户端只读 {@link #getTimer()} 推算动画，不需要额外网络包。</p>
 *
 * <h3>仪式怎么开始</h3>
 * <p>由玩家把目标物放进祭坛触发（见 {@code AltarStructureBlock#useCore}），前提是这座祭坛已成型
 * （成型判定见 {@code AltarMultiBlock}）。服务端 tick 只推进已在运行的仪式。</p>
 *
 * <h3>材料怎么消耗</h3>
 * <p><b>启动即消耗</b>：{@link #start} 那一拍就把 12 座基座和核心槽真实取空，材料与目标物
 * 快照成 {@link #ritualGhosts} / {@link #absorbedTarget} 只作动画用（随存档与数据包同步）。
 * 之后的节拍（{@link #consumeAt}）只清幽灵，不再碰任何物品槽。仪式中断时已经被消耗的
 * 材料与目标物<b>不返还</b>；已算好的成品（{@link #pendingResult}，或落盘后的槽内成品）
 * 同样<b>不返还</b>、直接作废。</p>
 *
 * <h3>时序（tick，20/s）</h3>
 * <pre>
 *    0 ~  20   外圆环淡入
 *   20 ~  40   中心花淡入
 *   40 ~ 520   12 个符文每隔 40 tick 亮起一个（各自 80 tick 淡入），每 40 tick 吃掉一个材料
 *  520 ~ 600   吸收期：祭坛上的目标物碎成粒子，和基座材料一起被吸进金色核心
 *  600 ~ 617   最后一批吸收流光还在飞，台上那件东西仍处于「正在被吸」的状态
 *  617         吸收流光全部落定：目标物被吸净、从台上消失，法阵与核心开始淡出
 *  617 ~ 667   反向输出：金色核心向祭坛喷出成品的碎屑，渐渐汇聚成实物
 *  667         成品落到祭坛上（最后一批输出碎屑落定那一拍）
 *  677         淡出结束（{@link #TOTAL_TICKS}，收场音效）
 * </pre>
 */
public class AltarStructureBlockEntity extends BlockEntity
        implements com.xlxyvergil.xlvergilbaubles.altar.AltarItemHolder {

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

    /**
     * 最后一批吸收碎屑发出那一拍。
     *
     * <p>祭坛主槽的物品从 {@link #ABSORB_START} 起一边碎一边被吸，到这一拍为止。
     * 之后不再发新碎屑，等着已经在飞的这批落定。</p>
     */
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
     * {@link #STREAM_TRAVEL_TICKS} tick 才抵达核心。物品如果和最后一批
     * 流光同时消失，观感是「东西还在台上、流光却已经断了」—— 消失点必须落在流光落定点。</p>
     *
     * <p>法阵与核心也从这一拍开始淡出：吸收一结束就该收场。</p>
     */
    public static final int ABSORB_END = SHARD_END + STREAM_TRAVEL_TICKS;

    /**
     * 反向输出时长（2.5 秒 = 50 tick）。
     *
     * <p>吸收期是「材料化成流光飞进核心」，这一段反过来：核心把成品的流光洒回祭坛，
     * 让玩家看见产物是从哪来的，而不是凭空出现在台上。</p>
     */
    public static final int OUTFLOW_SPAN = 50;

    /**
     * 最后一批输出流光发出那一拍。
     *
     * <p>和吸收期同一个约束：这一拍发出去的流光还要 {@link #STREAM_TRAVEL_TICKS}
     * tick 才落到祭坛上，所以出货点只能排在它落定之后。</p>
     */
    public static final int OUTFLOW_END = ABSORB_END + OUTFLOW_SPAN - STREAM_TRAVEL_TICKS;

    /** 成品落到祭坛上那一拍 = 最后一批输出碎屑的落定点。 */
    public static final int OUTPUT_TICK = ABSORB_END + OUTFLOW_SPAN;

    /** 淡出开始那一拍，与吸收收尾同一拍：吸完了就该收场。 */
    public static final int FADE_START = ABSORB_END;

    /** 淡出时长（3 秒 = 60 tick）。 */
    public static final int FADE_TICKS = 60;

    public static final int TOTAL_TICKS = FADE_START + FADE_TICKS;

    /**
     * 金色核心的悬浮高度（格，相对方块底面）。
     *
     * <p>客户端渲染与粒子终点共用这一个值：改高时粒子会自动跟着飞向新位置，
     * 不会出现「核心挪了、碎片还飞旧地方」。</p>
     */
    public static final double CORE_HEIGHT = 4.5D;

    /**
     * 基座上方物品的渲染高度（相对基座方块底面）。
     *
     * <p>碎片的起点必须和它对齐，否则看起来是「从物品旁边凭空冒出来」。
     */
    public static final double PEDESTAL_ITEM_HEIGHT = 1.05D;

    /**
     * 祭坛主槽上方物品的渲染高度（相对<b>渲染宿主</b>方块底面，即祭坛方块底面 + 1 格）。
     *
     * <p>吸收期被吸的正是这件东西，流光终点必须和它重合，否则会看到「物品还在、
     * 流光却落在别处」。Photon 绑定层和渲染器都读这一个数。</p>
     *
     * <p>为什么是 2.55 而不是 1.55：多方块改成「祭坛方块上方一格 = 渲染宿主」之后，
     * 渲染宿主比祭坛方块低了一层，常量跟着 +1 才对得上。</p>
     */
    public static final double ALTAR_ITEM_HEIGHT = 2.55D;

    private static final String TAG_CHARGE = "Charge";
    private static final String TAG_TIMER = "Timer";
    private static final String TAG_RECIPE = "Recipe";
    private static final String TAG_TARGET = "Target";
    private static final String TAG_GHOSTS = "RitualGhosts";
    private static final String TAG_SHOW_BLUEPRINT = "ShowBlueprint";
    private static final String TAG_ABSORBED = "Absorbed";
    private static final String TAG_PENDING = "Pending";
    private static final String TAG_ABSORB_START = "AbsorbStart";
    private static final String TAG_FORMED = "Formed";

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

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            // 自动化接口：仪式进行中不允许往核心物槽塞东西（含 617~667 的空窗）
            if (isRunning()) {
                return stack;
            }
            return super.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            // 自动化接口：仪式进行中不允许把核心物槽里的东西抽走
            if (isRunning()) {
                return ItemStack.EMPTY;
            }
            return super.extractItem(slot, amount, simulate);
        }
    };

    private LazyOptional<IItemHandler> targetCap = LazyOptional.empty();
    private LazyOptional<IItemHandler> pedestalCap = LazyOptional.empty();

    /**
     * 启动时被真实取走的 12 座基座材料快照（第 k 座对应第 k 个基座位）。
     *
     * <p>它们只是动画幽灵：{@link #consumeAt} 按节拍逐个清空，客户端渲染器与 Photon 流光
     * 都读这份快照（见 {@code AltarPedestals#ghostFilled}），不再读基座槽里的真实物品。
     * 随存档与数据包同步，否则动画会整段消失。</p>
     */
    private final List<ItemStack> ritualGhosts =
            new ArrayList<>(java.util.Collections.nCopies(AltarLayout.SLOT_COUNT, ItemStack.EMPTY));

    /**
     * {@link #start} 时被真实取走的目标物快照。
     *
     * <p>核心槽在启动那一拍就清空了（东西已被真正消耗），这份副本只作动画用：
     * 客户端在 {@link #ABSORB_END} 之前画它（飞进核心、边飞边缩），中断时也不再返还。
     * 随存档与数据包同步 —— 客户端渲染目标物幽灵要读它。</p>
     */
    private ItemStack absorbedTarget = ItemStack.EMPTY;

    /**
     * {@link #start} 就结算好的成品，等 {@link #OUTPUT_TICK} 落盘。
     *
     * <p>启动即算好是「真正立即消耗」的核心：材料与目标物在 {@link #start} 那一拍就被取走，
     * 剩下的全程只是特效动画；反向输出那 50 tick 的碎屑贴图也要取样自产物本身 ——
     * 先有产物才画得出「成品正在汇聚」。</p>
     */
    private ItemStack pendingResult = ItemStack.EMPTY;

    /**
     * 祭坛上那件东西「真正开始被吸」的那一拍；-1 表示还没开始。
     *
     * <p>起点不是固定的 {@link #ABSORB_START}：基座材料被吃空的时刻取决于配方要几个材料
     * （3 个材料的配方在 tick 120 就吃光了，12 个才等到 480）。客户端拿这个值算缩小比例，
     * 碎屑和缩放才会同步 —— 否则会出现「渣一直在掉，个头 20 秒后才开始变小」。</p>
     */
    private int absorbStartTick = -1;

    /**
     * 是否在这座祭坛上开启了「设计图虚影」。
     *
     * <p>由玩家手持祭坛设计图右键写入，客户端只读。虚影以祭坛自身坐标为锚点绘制，
     * 与玩家视角无关；12 个基座全部到位后自动不画（标记保留，拆掉基座会重新出现）。</p>
     */
    private boolean showBlueprint;

    /**
     * 这座祭坛的多方块结构是否已成型（成型由 {@code AltarMultiBlock} 按模板判定）。
     *
     * <p>成型是<b>逻辑状态</b>：不改任何方块、不吞玩家摆的金字塔和基座。它只决定两件事 ——
     * 核心物能不能放进来开始仪式、以及结构被破坏时要不要自动解散。</p>
     *
     * <p>随方块实体存档并同步给客户端（客户端要用它决定粒子和虚影）。</p>
     */
    private boolean formed;


    public AltarStructureBlockEntity(BlockPos pos, BlockState state) {
        this(XlBlocks.ALTAR_STRUCTURE_BE.get(), pos, state);
    }

    /**
     * 允许指定 BlockEntityType。
     *
     * <p>未成型时 altar 是纯装饰方块（无方块实体）；成型后整座换成 altar_structure，
     * 每格挂一个本类实例，类型为 ALTAR_STRUCTURE_BE。
     * 靠这个构造区分。</p>
     */
    public AltarStructureBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type,
                                     BlockPos pos, BlockState state) {
        super(type, pos, state);
    }


    private static final String TAG_STORED = "StoredState";
    private static final String TAG_ITEM = "StoredItem";

    /** 这格被结构覆盖前的原方块，破坏时还原。 */
    private BlockState storedState = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();

    /** 这一格放着的物品（材料或核心物）。 */
    private ItemStack storedItem = ItemStack.EMPTY;

    /** 模型宿主那格的坐标（= 祭坛方块下方一格），挖任意格时靠它找回状态机。 */
    private BlockPos hostPos = BlockPos.ZERO;

    /**
     * 整座结构的 269 格世界坐标。
     *
     * <p>拆除时按这份列表逐格还原，不能按模板重新推算：
     * 模型宿主是「祭坛方块下方一格」，推算会整体偏移一层。</p>
     */
    private java.util.List<BlockPos> posList = java.util.List.of();

    public java.util.List<BlockPos> getPosList() {
        return posList;
    }

    public void setPosList(java.util.List<BlockPos> list) {
        this.posList = java.util.List.copyOf(list);
        setChanged();
    }

    public BlockState getStoredState() {
        return storedState;
    }

    /**
     * 成型时由多方块建造流程调用：记住这一格原来的方块、能否放核心物、是不是模型宿主。
     */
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


    /** 这一格是不是模型宿主（整座结构里只有一格为 true）。 */
    protected boolean renderModel;

    public boolean isRenderModel() {
        return renderModel;
    }

    /**
     * 「祭坛方块」的坐标 —— 12 个基座的位置表 {@link com.xlxyvergil.xlvergilbaubles.altar.AltarLayout}
     * 全部以它为原点，而本方块实体挂在它<b>下方一格</b>（渲染宿主）。
     *
     * <p>凡是查基座/基座槽位的地方都必须用这个，用 {@code worldPosition} 会把整圈基座查低一层，
     * 结果是「基座上的物品画不出来、材料一直不被消耗、基座到核心的碎屑也不发」。</p>
     */
    public BlockPos altarPos() {
        return worldPosition.above();
    }

    public void setRenderModel(boolean render) {
        this.renderModel = render;
        setChanged();
    }

    /** 这一格能不能放物品（12 个基座 + 核心格）。 */
    protected boolean canPlaceItem;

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

    /** 启动时被真实取走的目标物快照（动画幽灵）；没在跑仪式时为空。 */
    public ItemStack getAbsorbedTarget() {
        return absorbedTarget;
    }

    /** 第 {@code index} 个基座位的材料幽灵；越界或空槽返回 {@link ItemStack#EMPTY}。 */
    public ItemStack getRitualGhost(int index) {
        if (index < 0 || index >= ritualGhosts.size()) {
            return ItemStack.EMPTY;
        }
        return ritualGhosts.get(index);
    }

    /**
     * {@link #ABSORB_END}~{@link #OUTPUT_TICK} 之间给客户端看的「预告产物」。
     *
     * <p>客户端拿它画正在汇聚成形的成品（缩放由 0 长到 1）；{@link #OUTPUT_TICK} 落盘后这个值清空，
     * 目标物槽接管渲染。随 block entity 数据包同步，否则客户端在 {@link #OUTPUT_TICK} 之前根本不知道要画什么。</p>
     */
    public ItemStack getPendingResult() {
        return pendingResult;
    }

    /** 祭坛目标物开始被吸的那一拍；-1 表示还没开始（或仪式没在跑）。客户端拿它算缩小比例。 */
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
     * <p>{@code setChanged()} 只标脏，等下一次存档才写盘，**不会**发网络包 —— 槽位被玩家
     * 拿走或放入时必须显式推一次，否则客户端一直显示旧物品。</p>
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

    /**
     * 开启 / 关闭这座祭坛的设计图虚影开关。
     *
     * <p>只在服务端调用：标记随 BE 存档，同时推一次数据包给附近客户端。
     * 客户端 {@code load(CompoundTag)} 里直接赋值字段，不走这个 setter（否则会回写触发死循环）。</p>
     */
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

    // ---------------------------------------------------------------- 多方块成型

    /** 结构已成型。客户端也读它来决定粒子与虚影。 */
    public void setFormed(boolean value) {
        this.formed = value;
        setChanged();
    }

    public boolean isFormed() {
        return formed;
    }


    /**
     * 把除自己以外的每一格还原成各自 {@code storedState} 里记的原方块，并结清整座结构的物品。
     *
     * <p>用自身 BE 里的 posList 而不是回头找模型宿主：269 格每一格都是
     * {@code altar_structure} 方块实体，都带完整 posList，所以挖任意一格都能就地解散整座结构。</p>
     *
     * <p><b>物品结算（空闲未开始仪式）</b>：宿主目标物槽里的物品连同 12 座基座上的材料各掉落一次；
     * 自己这一格的 storedItem / 目标物槽也在这里一并结清。每份物品取出后立刻清空对应槽位，
     * 因此之后还原方块触发的 {@code setRemoved()}、或重复调用本方法，都不会再掉落同一份。</p>
     *
     * <p><b>仪式进行中（宿主 timer >= 0，含任意阶段）</b>：材料、目标物与已算好的成品均不返还，
     * 这里只清空槽位、不产生任何掉落物 —— 与中断规则一致。</p>
     *
     * <p>自己那格<b>故意不还原</b>：它正被玩家挖掉，由 {@link
     * com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlock#playerWillDestroy}
     * 把原方块作为掉落物还给玩家。</p>
     */
    public void restoreAllExceptSelf() {
        if (level == null || level.isClientSide) {
            return;
        }
        // 仪式是否进行中必须在还原任何一格之前判定：宿主 BE 会在还原过程中被移除。
        final boolean ritualRunning = isAnyRitualRunning();
        restoreOtherBlocksAndReturnItems(ritualRunning);
        // 自己这一格的物品也要按同一规则结清：self 的 storedItem，或（宿主时）target 槽。
        releaseOwnItemsForTeardown(ritualRunning);
        this.formed = false;
        this.renderModel = false;
        AltarMultiBlock.removeLight(level, hostPos.above());
        level.playSound(null, worldPosition, SoundEvents.BEACON_DEACTIVATE,
                SoundSource.BLOCKS, 2.0F, 1.1F);
    }

    /**
     * 解散成型：把 269 格全部还原成原方块，包括自己这一格。
     *
     * <p>玩家手动解散（蓝图右键）走这里。物品结算与 {@link #restoreAllExceptSelf()} 同一套：
     * 空闲未开始仪式时，宿主目标物槽与 12 座基座材料各掉落一次；仪式进行中（timer >= 0）
     * 按中断处理，材料、目标物与成品均不返还，也不产生任何掉落物。</p>
     */
    public void disband() {
        if (level == null || level.isClientSide) {
            return;
        }
        // 仪式是否进行中必须在还原任何一格之前判定：宿主 BE 会在还原过程中被移除。
        final boolean ritualRunning = isAnyRitualRunning();
        // 自己那格的原方块先取出来 —— 一旦 setBlock 换掉自己，这个 BE 就被移除了。
        BlockState selfState = this.storedState;
        restoreOtherBlocksAndReturnItems(ritualRunning);
        releaseOwnItemsForTeardown(ritualRunning);
        this.formed = false;
        this.renderModel = false;
        AltarMultiBlock.removeLight(level, hostPos.above());
        level.playSound(null, worldPosition, SoundEvents.BEACON_DEACTIVATE,
                SoundSource.BLOCKS, 2.0F, 1.1F);
        abort();
        // 最后才换自己：此后本 BE 已从世界移除，不能再碰任何字段。
        if (selfState != null && !selfState.isAir()) {
            level.setBlock(worldPosition, selfState, Block.UPDATE_ALL);
        }
    }

    /**
     * 这座结构上是否有仪式正在进行（宿主 timer >= 0）。
     *
     * <p>基座格自己的 timer 恒为 -1，所以先看自己，再查 hostPos 指向的宿主，
     * 最后扫一遍 posList 兜底（宿主被提前还原 / hostPos 对不上时也能判对）。</p>
     */
    private boolean isAnyRitualRunning() {
        if (isRunning()) {
            return true;
        }
        if (level == null) {
            return false;
        }
        if (level.getBlockEntity(hostPos) instanceof AltarStructureBlockEntity host && host.isRunning()) {
            return true;
        }
        for (BlockPos pos : posList) {
            if (level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be && be.isRunning()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 还原除自己以外的所有结构格，并在替换每一格之前结清它暂存的物品。
     *
     * <p>必须先取出物品再 {@code setBlock}：替换会让旧 BE 被移除，之后再找不到它，
     * 其 storedItem / target 槽就会跟着方块实体一起被吞掉。</p>
     *
     * @param ritualRunning 拆结构开始时整座结构的仪式是否进行中（进行中则不归还任何物品）
     */
    private void restoreOtherBlocksAndReturnItems(boolean ritualRunning) {
        for (BlockPos pos : posList) {
            if (pos.equals(worldPosition)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof AltarStructureBlockEntity other) {
                other.returnStoredItemToWorld(ritualRunning);
                other.returnTargetToWorld(ritualRunning);
                BlockState restore = other.getStoredState();
                if (restore != null && !restore.isAir()) {
                    level.setBlock(pos, restore, Block.UPDATE_ALL);
                }
            }
        }
    }

    /** 结清本格自己的 storedItem 与 target 槽：空闲归还，仪式进行中只清空。 */
    private void releaseOwnItemsForTeardown(boolean ritualRunning) {
        returnStoredItemToWorld(ritualRunning);
        returnTargetToWorld(ritualRunning);
    }

    /**
     * 拆结构时结清本格的 storedItem（基座材料）：空闲则掉落在本格上方，仪式进行中直接作废。
     * 无论是否归还都先清空字段，保证同一份物品只结算一次。
     */
    private void returnStoredItemToWorld(boolean ritualRunning) {
        ItemStack stack = this.storedItem;
        this.storedItem = ItemStack.EMPTY;
        if (!ritualRunning && !stack.isEmpty()) {
            dropReturnedItem(stack, worldPosition.above());
        }
    }

    /**
     * 拆结构时结清本格的 target 槽（宿主的祭坛目标物 / 已落盘成品）：空闲则掉落在本格上方，
     * 仪式进行中只清空、不返还。取出后立即清槽，之后 {@code setRemoved()} 里的兜底掉落
     * 看到的是空槽，不会重复掉落。
     */
    private void returnTargetToWorld(boolean ritualRunning) {
        ItemStack stack = getTarget();
        if (stack.isEmpty()) {
            return;
        }
        target.setStackInSlot(0, ItemStack.EMPTY);
        if (!ritualRunning) {
            dropReturnedItem(stack, worldPosition.above());
        }
    }

    /**
     * 拆结构归还物品时的实际掉落入口（12 座基座材料 / 宿主目标物 / 已落盘成品统一走这里）。
     * 实际游戏就是 {@link Block#popResource}；单独成法便于隔离测试记录掉落，不改变行为。
     */
    protected void dropReturnedItem(ItemStack stack, BlockPos pos) {
        Block.popResource(level, pos, stack);
    }

    private void refreshCap() {
        if (targetCap.isPresent()) {
            return;
        }
        targetCap = LazyOptional.of(() -> target);
    }

    /**
     * 基座格的物品能力：读写这一格的 {@code storedItem}。
     *
     * <p>成型后只有 12 个基座格与核心格能放东西；基座槽一次只放一件，仪式进行中学 {@code usePedestal}
     * 一样拒绝取放（基座格自己的 timer 恒为 -1，运行状态要去问宿主）。</p>
     */
    private final IItemHandler pedestalHandler = new IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return getStored();
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || isHostRunning() || !getStored().isEmpty()) {
                return stack;
            }
            if (!simulate) {
                setStoredItem(stack.copyWithCount(1));
            }
            return stack.getCount() > 1 ? stack.copyWithCount(stack.getCount() - 1) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0 || isHostRunning()) {
                return ItemStack.EMPTY;
            }
            ItemStack stored = getStored();
            if (stored.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack out = stored.copyWithCount(1);
            if (!simulate) {
                setStoredItem(ItemStack.EMPTY);
            }
            return out;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return !stack.isEmpty() && !isHostRunning() && getStored().isEmpty();
        }
    };

    /** 这一格所属的渲染宿主 BE；hostPos 指向的不是宿主时返回 null。 */
    @Nullable
    private AltarStructureBlockEntity hostEntity() {
        if (level == null || hostPos == null) {
            return null;
        }
        return level.getBlockEntity(hostPos) instanceof AltarStructureBlockEntity host && host.isRenderModel()
                ? host : null;
    }

    /** 这座结构的仪式是否正在运行（基座格自己的 timer 恒为 -1，得问宿主）。 */
    private boolean isHostRunning() {
        AltarStructureBlockEntity host = hostEntity();
        return host != null && host.isRunning();
    }

    /** 这一格是不是核心格（渲染宿主正上方那一格）；核心物槽记在宿主 BE 上。 */
    public boolean isCoreSlot() {
        AltarStructureBlockEntity host = hostEntity();
        return host != null && worldPosition.equals(hostPos.above());
    }

    /** 宿主 BE 的核心物槽能力（核心格委托时用）。 */
    private <T> LazyOptional<T> targetCapability() {
        refreshCap();
        return targetCap.cast();
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap,
                                                      @Nullable net.minecraft.core.Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            // 成型后只有 12 个基座格与核心格可以放东西，其余 256 格（塔/柱/底盘/宿主格）不暴露物品能力
            if (!canPlaceItem) {
                return super.getCapability(cap, side);
            }
            if (isCoreSlot()) {
                AltarStructureBlockEntity host = hostEntity();
                return host != null ? host.targetCapability() : super.getCapability(cap, side);
            }
            if (!pedestalCap.isPresent()) {
                pedestalCap = LazyOptional.of(() -> pedestalHandler);
            }
            return pedestalCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        targetCap.invalidate();
        targetCap = LazyOptional.empty();
        pedestalCap.invalidate();
        pedestalCap = LazyOptional.empty();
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

    /**
     * 开始仪式。**物品在启动这一刻就真实消耗完毕**：成品当场算好放进 {@link #pendingResult}，
     * 核心槽清空、12 座基座逐格取空，取走的原始目标物与基座材料分别快照进
     * {@link #absorbedTarget} 与 {@link #ritualGhosts} 只作动画用（{@link #consumeAt} 按节拍清幽灵）。
     * 期间交互被 {@code AltarStructureBlock} 的 {@code isRunning()} 守卫锁死，所以整场仪式等同于
     * 「已经合成好，剩下的只是特效动画」。
     *
     * @return 成品算不出来（配方被数据包撤掉等）时返回 false：仪式不开始、什么都不消耗
     */
    public boolean start(ServerLevel server, ResourceLocation id, AltarRecipe recipe, ItemStack targetStack) {
        return start(server, id, recipe, targetStack, null);
    }

    /**
     * @param crafter 触发本次祭坛配方的玩家（祭坛产物不再绑定玩家）
     */
    public boolean start(ServerLevel server, ResourceLocation id, AltarRecipe recipe, ItemStack targetStack,
                         Player crafter) {
        ItemStack result = recipe.assembleWithTarget(targetStack, server.registryAccess());
        if (result.isEmpty()) {
            return false;
        }
        this.timer = 0;
        this.recipeId = id == null ? "" : id.toString();
        this.absorbStartTick = -1;
        this.absorbedTarget = targetStack.copy();   // 已消耗的目标物：供动画/中断展示
        this.pendingResult = result;                // 启动即算好的成品
        // 立即消耗：核心槽清空
        setTarget(ItemStack.EMPTY);
        // 立即消耗：12 座基座清空，材料进幽灵快照（第 k 座对应第 k 座基座）
        for (int k = 0; k < AltarLayout.SLOT_COUNT; k++) {
            BlockPos p = AltarLayout.at(altarPos(), k);
            if (level != null && level.getBlockEntity(p) instanceof AltarItemHolder holder) {
                ItemStack stored = holder.getStored();
                if (!stored.isEmpty()) {
                    ritualGhosts.set(k, stored.copy());
                    holder.extractAll();
                    continue;
                }
            }
            ritualGhosts.set(k, ItemStack.EMPTY);
        }
        setChanged();
        syncToClients();
        return true;
    }

    /**
     * 中断仪式（结构缺格 / 玩家解散等）。
     *
     * <p><b>中断不返还任何物品</b>：材料与目标物在 {@link #start} 就已经真实消耗；成品
     * （{@link #pendingResult}，以及已落盘在目标槽里的成品）也直接作废、不返还玩家。
     * 这里只清空计时、成品、幽灵与目标槽并同步客户端，不会掉落任何东西。空闲未开始仪式时的
     * 物品归还由结构还原流程（{@link #restoreAllExceptSelf()} / {@link #disband()}）负责，与这里无关。</p>
     */
    public void abort() {
        if (timer < 0 && pendingResult.isEmpty()) {
            return;
        }
        this.timer = -1;
        this.recipeId = "";
        this.absorbStartTick = -1;
        // 材料与目标物在 start 时已真正消耗：中断不再返还任何东西，成品也直接作废（没了就没了）
        this.pendingResult = ItemStack.EMPTY;
        this.absorbedTarget = ItemStack.EMPTY;
        setTarget(ItemStack.EMPTY);
        for (int i = 0; i < ritualGhosts.size(); i++) {
            ritualGhosts.set(i, ItemStack.EMPTY);
        }
        setChanged();
        syncToClients();
    }

    /** 空闲时把槽里的东西（核心物 / 成品）还给玩家。 */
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

    public void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        // 非宿主格不推进仪式状态机（timer 只记在宿主格上）；没在跑仪式也直接返回
        if (!isRenderModel() || timer < 0) {
            return;
        }

        // 仪式只由「玩家把目标物放进祭坛」触发（见 AltarStructureBlock#useCore），
        // 这里不再自动轮询 —— 否则会绕过放过物品时的全部条件检测。

        // 中断检查：成型被解散（结构缺格 / 玩家手动解散）时立刻中止
        if (!formed) {
            abort();
            return;
        }

        consumeAt(timer);
        auraTick(timer);
        if (timer == OUTPUT_TICK) {
            // 反向输出走完：成品落盘
            placeResult();
        }
        timer++;
        if (timer >= TOTAL_TICKS) {
            // 收场音：一发清脆的信标升调 + 一层低音量的附魔台余韵。
            // 原来是末影龙龙吼，气势太大、跟「一件东西合成好了」完全不对味。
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

    /** 上一客户端 tick 的 timer：检测「跨过」某拍，爆发粒子只放一次。 */
    private int prevClientTimer = -1;

    /**
     * 客户端每 tick 的环境粒子（只在模型宿主格跑）。
     *
     * <p>三类：① 附魔符文字流 —— 原版 ENCHANT 粒子自带「从偏移处归巢到目标点」的
     * 运动，把目标点设成核心、偏移设成基座位置，就是现成的「符文被吸向核心」；
     * ② 法阵边缘缓缓飘落的火花；③ 吸收收尾 / 成品落定两拍的粒子爆发。</p>
     *
     * <p>全部客户端本地生成，不走网络包 —— 纯观感，丢几个无所谓。</p>
     */
    public void clientTick() {
        if (level == null || !renderModel) {
            // 非宿主格不画任何东西（268 格 × 20 tick/s 的白工不做）。
            // 宿主被拆除 / 卸载时 setRemoved() 里已经 stopAll，不会留下孤儿粒子。
            prevClientTimer = timer;
            return;
        }
        // 模型渲染范围 128 格：超出则模型不渲染，常驻特效也一并停（避免远处孤儿粒子）
        if (!AltarFxEffects.inRenderRange(worldPosition)) {
            AltarFxEffects.stopAll(worldPosition);
            prevClientTimer = timer;
            return;
        }
        // 法阵常驻：成型后一直显示常驻光效（贴图/符文全亮旋转/环流/光柱等）
        AltarFxEffects.ensureAmbient(level, worldPosition);
        if (timer < 0) {
            // 没在合成：仅停仪式特效，保留常驻法阵
            if (prevClientTimer >= 0) {
                AltarFxEffects.stopRitual(worldPosition);
            }
            prevClientTimer = timer;
            return;
        }
        // 合成中：额外叠加向外扩散的脉冲波纹 + 仪式特效
        AltarFxEffects.setPulse(level, worldPosition, true);
        double coreX = worldPosition.getX() + 0.5D;
        double coreY = worldPosition.getY() + CORE_HEIGHT;
        double coreZ = worldPosition.getZ() + 0.5D;

        // ① 符文字流：基座 → 核心，由 Photon 螺旋拖尾能量流渲染（每 tick 驱动）。
        //    效果参数在 ldlib/assets/xlvergilbaubles/fx/altar_stream.fx，编辑器可调。
        AltarFxEffects.tickStreams(level, worldPosition, timer);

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
            AltarFxEffects.burstAbsorb(level, worldPosition);
            for (int i = 0; i < 12; i++) {
                double th = i / 12.0D * Math.PI * 2.0D;
                level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                        coreX, coreY, coreZ,
                        Math.cos(th) * 0.08D, 0.02D, Math.sin(th) * 0.08D);
            }
        }

        // ③b 成品落定：祭坛上方一圈火花 + 几枚归巢符文，配合冲击波环
        if (prevClientTimer < OUTPUT_TICK && timer >= OUTPUT_TICK) {
            AltarFxEffects.burstOutput(level, worldPosition);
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

    /**
     * 仪式期间每 tick 的状态记录：记吸收起点。
     *
     * <p><b>材料已在 {@link #start} 真实消耗</b>：这里只读幽灵快照判断「基座材料是否已清空」。
     * 仪式期间基座的取放已由 {@code AltarStructureBlock} 的 {@code isRunning()} 守卫拒绝。</p>
     *
     * <p><b>视觉全部交给 Photon</b>：基座→核心的多彩流光拖尾（altar_stream.fx）、
     * 核心→祭坛的成品凝聚流光（altar_outflow.fx）都在客户端 {@link #clientTick()} 里
     * 由 {@link AltarPhotonEffects} 驱动。服务端这里只管记吸收起点 ——
     * 不再发任何碎屑粒子包（旧的 AltarShardParticleOption 路径已废弃）。</p>
     *
     * <p>时序常量（{@link #SHARD_END} / {@link #ABSORB_END} / {@link #OUTFLOW_END}）
     * 保持不变：它们现在约束的是 Photon 流光的发射窗口与成品落盘节拍。</p>
     */
    private void auraTick(int tick) {
        boolean ghostsEmpty = true;
        for (ItemStack ghost : ritualGhosts) {
            if (!ghost.isEmpty()) {
                ghostsEmpty = false;
                break;
            }
        }

        // 吸收期起点：基座材料吃空（或进入吸收期）时记下第一拍，
        // 客户端据此算目标物的缩小/飞入进度。纯状态记录，不发粒子。
        if (tick >= RUNE_START && tick <= SHARD_END) {
            if (tick >= ABSORB_START || ghostsEmpty) {
                if (absorbStartTick < 0 && !absorbedTarget.isEmpty()) {
                    absorbStartTick = tick;
                }
            }
        }
    }

    /**
     * 在 {@code tick} 这一拍清掉一座基座上的「幽灵」材料。
     *
     * <p>合成与材料结算在 {@link #start} 已经完成；这里只管视觉：节拍与基座光柱同步
     * （{@link #RUNE_START} + k × {@link #RUNE_STEP}），光柱 {@code rune_beam_k} 立在第 k 座基座上
     * （{@code AltarFxAssets#buildRuneBeams}），所以第 k 拍清掉第 k 座基座上的那件材料 ——
     * 光柱亮哪一座，就少哪一座。空基座跳过，不中断。</p>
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
        if (!ritualGhosts.get(index).isEmpty()) {
            ritualGhosts.set(index, ItemStack.EMPTY);
            setChanged();
        }
    }

    /**
     * 反向输出走完：成品落到祭坛上等玩家取。
     *
     * <p>产物<b>不掉落</b>，而是留在目标物槽里 —— 玩家空手右键祭坛取走。这样合成本身是
     * 「把东西放上去、等、再拿下来」的完整动作，不会出现产物弹到半空然后再去捡的割裂感。</p>
     *
     * <p>音效不在这里：成品落下时法阵还要淡出十 tick 才算仪式结束，
     * 龙吼由 {@code serverTick} 在 {@link #TOTAL_TICKS} 那一拍统一放。</p>
     */
    private void placeResult() {
        if (pendingResult.isEmpty()) {
            return;
        }
        setTarget(pendingResult);
        this.pendingResult = ItemStack.EMPTY;
        this.absorbedTarget = ItemStack.EMPTY;
        for (int i = 0; i < ritualGhosts.size(); i++) {
            ritualGhosts.set(i, ItemStack.EMPTY);
        }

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

        tag.put(TAG_GHOSTS, writeGhosts());
        tag.putBoolean(TAG_SHOW_BLUEPRINT, showBlueprint);
        tag.put(TAG_ABSORBED, absorbedTarget.save(new CompoundTag()));
        tag.put(TAG_PENDING, pendingResult.save(new CompoundTag()));
        tag.putInt(TAG_ABSORB_START, absorbStartTick);
        tag.putBoolean(TAG_FORMED, formed);
        tag.put(TAG_STORED, NbtUtils.writeBlockState(storedState));
        tag.putLong("HostPos", hostPos.asLong());
    long[] posArray = new long[posList.size()];
    for (int i = 0; i < posList.size(); i++) {
        posArray[i] = posList.get(i).asLong();
    }
    tag.putLongArray("PosList", posArray);
        tag.putBoolean("CanPlaceItem", canPlaceItem);
        tag.putBoolean("RenderModel", renderModel);
        if (!storedItem.isEmpty()) {
            tag.put(TAG_ITEM, storedItem.save(new CompoundTag()));
        }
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
        // 直接赋值：这里可能是客户端收到 DataPacket 后的反序列化，
        // 走 setShowBlueprint 会在客户端回写并再次发包
        this.showBlueprint = tag.getBoolean(TAG_SHOW_BLUEPRINT);

        // 幽灵快照：恰好 12 项，空槽是空 compound
        ritualGhosts.clear();
        ListTag ghosts = tag.getList(TAG_GHOSTS, Tag.TAG_COMPOUND);
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            ritualGhosts.add(i < ghosts.size() ? ItemStack.of(ghosts.getCompound(i)) : ItemStack.EMPTY);
        }

        // 617~667 之间存档 / 换维度：这两份是玩家的东西和已经算好的成品，丢一份都是凭空吞物品
        this.absorbedTarget = tag.contains(TAG_ABSORBED)
                ? ItemStack.of(tag.getCompound(TAG_ABSORBED)) : ItemStack.EMPTY;
        this.pendingResult = tag.contains(TAG_PENDING)
                ? ItemStack.of(tag.getCompound(TAG_PENDING)) : ItemStack.EMPTY;
        this.absorbStartTick = tag.contains(TAG_ABSORB_START) ? tag.getInt(TAG_ABSORB_START) : -1;
        // 成型状态：客户端从数据包读、服务端从存档读，两条路径都走这里，不能调 form()/disband()，
        // 否则会在客户端回写并触发发包
        this.formed = tag.getBoolean(TAG_FORMED);
        this.storedState = NbtUtils.readBlockState(
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(),
                tag.getCompound(TAG_STORED));
        this.hostPos = BlockPos.of(tag.getLong("HostPos"));
    long[] posArray = tag.getLongArray("PosList");
    java.util.List<BlockPos> loaded = new java.util.ArrayList<>(posArray.length);
    for (long value : posArray) {
        loaded.add(BlockPos.of(value));
    }
    this.posList = java.util.List.copyOf(loaded);
        this.canPlaceItem = tag.getBoolean("CanPlaceItem");
        this.renderModel = tag.getBoolean("RenderModel");
        // 法阵走的是 RenderLevelStageEvent 那条路（见 AltarSigilClient 里为什么不用 BER），
        // 靠一份静态 ACTIVE 集合驱动。客户端这条链路是「先 setLevel 再 load」，
        // renderModel 要到读完 NBT 才知道，所以**只能**在这里登记。
        if (level != null && level.isClientSide) {
            if (this.renderModel) {
                AltarSigilClient.track(this);
            } else {
                AltarSigilClient.untrack(this);
            }
        }
        this.storedItem = tag.contains(TAG_ITEM) ? ItemStack.of(tag.getCompound(TAG_ITEM)) : ItemStack.EMPTY;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_TIMER, timer);
        tag.putInt(TAG_CHARGE, charge);
        tag.put(TAG_TARGET, target.serializeNBT());
        tag.put(TAG_GHOSTS, writeGhosts());
        // 客户端渲染「目标物飞进核心」的幽灵要用
        tag.put(TAG_ABSORBED, absorbedTarget.save(new CompoundTag()));
        tag.putBoolean(TAG_SHOW_BLUEPRINT, showBlueprint);
        // 客户端要画「正在汇聚成形」的产物，PENDING 必须同步；
        // 被真实取走的目标物副本（ABSORBED）也同步，客户端在 ABSORB_END 之前画它。
        tag.put(TAG_PENDING, pendingResult.save(new CompoundTag()));
        // 缩小动画的起点也要给客户端，否则碎屑已经在飞、个头还是满的
        tag.putInt(TAG_ABSORB_START, absorbStartTick);
        // 客户端要靠它决定成型粒子、以及设计图虚影要不要出现
        tag.putBoolean(TAG_FORMED, formed);
        // PosList / StoredState / HostPos 仅服务端使用，只写进 saveAdditional，不进同步包
        tag.putBoolean("CanPlaceItem", canPlaceItem);
        tag.putBoolean("RenderModel", renderModel);
        if (!storedItem.isEmpty()) {
            tag.put(TAG_ITEM, storedItem.save(new CompoundTag()));
        }
        return tag;
    }

    /** 12 项幽灵快照的 NBT 列表：空槽写空 compound，非空写物品。存档与同步包共用。 */
    private ListTag writeGhosts() {
        ListTag list = new ListTag();
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            ItemStack stack = ritualGhosts.get(i);
            list.add(stack.isEmpty() ? new CompoundTag() : stack.save(new CompoundTag()));
        }
        return list;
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
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            AltarSigilClient.untrack(this);
            // 方块被拆 / 区块卸载：Photon 常驻层跟着清掉，不留孤儿粒子
            AltarFxEffects.stopAll(worldPosition);
        }
        if (level != null && !level.isClientSide) {
            if (timer < 0) {
                // 空闲时被移除的兜底：正常的结构还原（restoreAllExceptSelf / disband）已经清空并归还过
                // 目标槽与 storedItem，这里看到空槽不会重复掉落；只有绕过还原流程的单格移除才会由这里归还。
                dropTarget();
                if (!isHostRunning()) {
                    returnStoredItemToWorld(false);
                }
            } else {
                // 仪式进行中被移除：目标物与成品均不返还，只清空槽位 —— 不留下任何可被误读的残影物品。
                target.setStackInSlot(0, ItemStack.EMPTY);
            }
            // 仪式进行中被拆：材料与目标物已在 start 真正消耗，成品也不返还 —— 没了就没了
            this.storedItem = ItemStack.EMPTY;
            this.pendingResult = ItemStack.EMPTY;
            this.absorbedTarget = ItemStack.EMPTY;
            for (int i = 0; i < ritualGhosts.size(); i++) {
                ritualGhosts.set(i, ItemStack.EMPTY);
            }
        }
    }

    /**
     * 渲染包围盒：整座结构的 269 格都报同一个大盒子。
     *
     * <p>整座 13×5×13 的大模型由渲染宿主格的 BER 一次画完，{@code LevelRenderer#setupRender} 会用
     * {@link net.minecraftforge.common.extensions.IForgeBlockEntity#getRenderBoundingBox()} 过视锥；
     * 默认只覆盖方块自己那一格，视线一偏整块模型就会被剔掉。这里对每一格都返回同一个
     * 18×11×18 的大盒子，所有结构格统一使用大盒子并关闭该模型的视锥剔除。</p>
     *
     * <p>纵向要盖住悬在 {@link #CORE_HEIGHT} 格高处的金色核心。</p>
     */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(
                worldPosition.offset(-9, -5, -9),
                worldPosition.offset(9, (int) Math.ceil(CORE_HEIGHT) + 1, 9));
    }
}
