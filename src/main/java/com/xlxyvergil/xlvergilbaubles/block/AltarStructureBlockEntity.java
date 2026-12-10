package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarPattern;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.XlAltarRecipes;
import com.xlxyvergil.xlvergilbaubles.altar.multiblock.AltarMultiBlock;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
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
import com.xlxyvergil.xlvergilbaubles.particle.AltarShardParticleOption;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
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
 * <p>由玩家把目标物放进祭坛触发（见 {@code AltarBlock#tryInsert}），前提是这座祭坛已成型
 * （见 {@link AltarPattern}）。服务端 tick 只推进已在运行的仪式，外加每 20 tick 巡检一次结构。</p>
 *
 * <h3>材料怎么消耗</h3>
 * <p>渐进消耗：每到一个节拍吃掉一个基座上的材料，副本记进 {@link #consumedItems} 并随存档
 * 保存。仪式中断时已吃掉的<b>不退</b>，仍留在基座上的部分是玩家自己拿得回的。</p>
 *
 * <h3>时序（tick，20/s）</h3>
 * <pre>
 *    0 ~  20   外圆环淡入
 *   20 ~  40   中心花淡入
 *   40 ~ 520   12 个符文每隔 40 tick 亮起一个（各自 80 tick 淡入），每 40 tick 吃掉一个材料
 *  520 ~ 600   吸收期：祭坛上的目标物碎成粒子，和基座材料一起被吸进金色核心
 *  600 ~ 612   最后一批吸收碎屑还在飞，台上那件东西仍处于「正在被吸」的状态
 *  612         吸收碎屑全部落定：目标物被吸净、从台上消失，法阵与核心开始淡出
 *  612 ~ 662   反向输出：金色核心向祭坛喷出成品的碎屑，渐渐汇聚成实物
 *  662         成品落到祭坛上（最后一批输出碎屑落定那一拍）
 *  672         淡出结束：末影龙吼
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
     * 吸收收尾那一拍：最后一批吸收碎屑落定，台上那件东西被吸净、从槽里消失。
     *
     * <p><b>必须等碎屑飞完：</b>{@link #SHARD_END} 发出的那批碎屑还要
     * {@link AltarShardParticleOption#TRAVEL_TICKS} tick 才抵达核心。物品如果和最后一批
     * 碎屑同时消失，观感是「东西还在台上、碎屑却已经断了」—— 消失点必须落在碎屑落定点。</p>
     *
     * <p>法阵与核心也从这一拍开始淡出：吸收一结束就该收场。</p>
     */
    public static final int ABSORB_END = SHARD_END + AltarShardParticleOption.TRAVEL_TICKS;

    /**
     * 反向输出时长（612 ~ 662，2.5 秒 = 50 tick）。
     *
     * <p>吸收期是「材料碎成碎屑飞进核心」，这一段反过来：核心把成品的碎屑喷回祭坛，
     * 让玩家看见产物是从哪来的，而不是凭空出现在台上。</p>
     */
    public static final int OUTFLOW_SPAN = 50;

    /**
     * 最后一批输出碎屑发出那一拍。
     *
     * <p>和吸收期同一个约束：这一拍发出去的碎屑还要 {@link AltarShardParticleOption#TRAVEL_TICKS}
     * tick 才落到祭坛上，所以出货点只能排在它落定之后。</p>
     */
    public static final int OUTFLOW_END = ABSORB_END + OUTFLOW_SPAN - AltarShardParticleOption.TRAVEL_TICKS;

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
     * <p>吸收期碎的正是这件东西，碎片起点必须和它重合，否则会看到「物品还在、
     * 碎片从下面另起一处冒出来」。{@code emitShard} 和渲染器都读这一个数。</p>
     *
     * <p>为什么是 2.55 而不是 1.55：多方块改成「祭坛方块上方一格 = 渲染宿主」之后，
     * 渲染宿主比祭坛方块低了一层，常量跟着 +1 才对得上。</p>
     */
    public static final double ALTAR_ITEM_HEIGHT = 2.55D;

    /** 每次发射的碎屑枚数。3 枚足够读出「碎裂」，再多只是白烧带宽。 */
    private static final int SHARDS_PER_EMIT = 3;

    /** 碎屑起点的随机散布半径（格），让同一件物品的碎屑不会叠成一条直线。 */
    private static final double SHARD_SPREAD = 0.5D;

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

    /**
     * 在 {@link #ABSORB_END} 被吸净的目标物。
     *
     * <p>槽在同一拍就清空了 —— 玩家看到的是「东西被吸没了」。但产物的 NBT 继承要靠它，
     * 所以副本留到 {@link #OUTPUT_TICK} 算完成品才丢，并且随存档保存：否则在这 50 tick
     * 里退出游戏，玩家的东西会连 NBT 一起被吞掉。</p>
     */
    private ItemStack absorbedTarget = ItemStack.EMPTY;

    /**
     * 在 {@link #ABSORB_END} 就算好的成品，等 {@link #OUTPUT_TICK} 落盘。
     *
     * <p>提前到 612 算，是因为反向输出那 50 tick 的碎屑贴图要取样自产物本身 ——
     * 先有产物才画得出「成品正在汇聚」。顺带避免 662 那一拍再查一次配方。</p>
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
     * 这座祭坛的多方块结构是否已成型（见 {@link AltarPattern}）。
     *
     * <p>成型是<b>逻辑状态</b>：不改任何方块、不吞玩家摆的金字塔和基座。它只决定两件事 ——
     * 核心物能不能放进来开始仪式、以及结构被破坏时要不要自动解散。</p>
     *
     * <p>随方块实体存档并同步给客户端（客户端要用它决定粒子和虚影）。</p>
     */
    private boolean formed;

    /**
     * 成型时被占位方块覆盖的 269 格原始方块，顺序与 {@link AltarPattern#forEachMember} 一致。
     * 解散时按同样顺序写回 —— 玩家搭的黑曜石柱子不能变回石英。
     */
    private final java.util.List<net.minecraft.world.level.block.state.BlockState> storageStates =
            new java.util.ArrayList<>();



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
     * <p>拆除时按这份列表逐格还原，不能用 {@code AltarPattern.forEachMember} 重新推算：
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

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        // 法阵只在宿主格画（整座一份）
        if (level.isClientSide && isRenderModel()) {
            com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.track(this);
        }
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

    /**
     * 612~662 之间给客户端看的「预告产物」。
     *
     * <p>客户端拿它画正在汇聚成形的成品（缩放由 0 长到 1）；662 落盘后这个值清空，
     * 目标物槽接管渲染。随 block entity 数据包同步，否则客户端在 662 之前根本不知道要画什么。</p>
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
     * 把除自己以外的每一格还原成各自 {@code storedState} 里记的原方块。
     *
     * <p>用自身 BE 里的 posList 而不是回头找模型宿主：269 格每一格都是
     * {@code altar_structure} 方块实体，都带完整 posList，所以挖任意一格都能就地解散整座结构。</p>
     *
     * <p>自己那格<b>故意不还原</b>：它正被玩家挖掉，由 {@link
     * com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlock#playerWillDestroy}
     * 把原方块作为掉落物还给玩家。</p>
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
        this.storageStates.clear();
        AltarMultiBlock.removeLight(level, hostPos.above());
        level.playSound(null, worldPosition, SoundEvents.BEACON_DEACTIVATE,
                SoundSource.BLOCKS, 2.0F, 1.1F);
    }

    /**
     * 解散成型：把 269 格全部还原成原方块，包括自己这一格。
     *
     * <p>玩家手动解散（蓝图右键）走这里；正在跑的仪式按中断处理（已吃掉的料不退）。</p>
     */
    public void disband() {
        if (level == null || level.isClientSide) {
            return;
        }
        // 自己那格的原方块先取出来 —— 一旦 setBlock 换掉自己，这个 BE 就被移除了。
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
        this.storageStates.clear();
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
     * 成型巡检间隔（tick）。
     *
     * <p>结构有 {@value com.xlxyvergil.xlvergilbaubles.altar.AltarPattern#MEMBER_COUNT} 格，
     * 每 tick 全量扫一遍是白烧 CPU；玩家拆方块到祭坛察觉之间隔半秒完全够。真正需要
     * <b>立刻</b>知道有没有坏的场合（放核心物）走的是 {@code AltarBlock#tryInsert} 里的显式校验。</p>
     */

    /**
     * 成型巡检：结构掉了一格就自动解散。
     *
     * <p>用轮询而不是监听方块破坏事件，是因为破坏的途径太多 —— 玩家挖、TNT、活塞推、
     * 水冲、其它模组替换方块。轮询对它们一视同仁，也不会漏掉任何一条路径。</p>
     *
     * <p>{@link AltarPattern.Status#UNLOADED} 时<b>不判</b>：远处区块没加载会读到空气，
     * 照直判会让玩家走远一点祭坛就散了。</p>
     */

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
     * 仍留在基座上的那部分不会丢，玩家随时能拿回。</p>
     *
     * <p>目标物会掉在祭坛边上 —— 它是「要处理的东西」，不是代价。</p>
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
     * <p>{@link #ABSORB_END} 之后槽里已经是空的，{@link #dropTarget()} 抓不到东西，
     * 所以中断 / 拆方块时必须单独处理这一份，否则在 612~662 之间断一次就会把玩家的
     * 东西吃干抹净。未落盘的成品直接丢弃 —— 那是没做完的仪式，不该白送。</p>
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

    public void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }


        // 仪式只由「玩家把目标物放进祭坛」触发（见 AltarBlock#tryInsert），
        // 这里不再自动轮询 —— 否则会绕过放过物品时的全部条件检测。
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
            // 吸收收尾：目标物被吸净、从台上消失；成品同时先算好，反向碎屑要拿它当贴图
            absorbTarget(server);
        }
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
        if (level == null || !renderModel || timer < 0) {
            prevClientTimer = timer;
            return;
        }
        double coreX = worldPosition.getX() + 0.5D;
        double coreY = worldPosition.getY() + CORE_HEIGHT;
        double coreZ = worldPosition.getZ() + 0.5D;

        // ① 符文字流：基座 → 核心，每 5 tick 每个基座一枚
        if (timer >= RUNE_START && timer <= SHARD_END && timer % 5 == 0) {
            for (AltarPedestals.Slot slot : AltarPedestals.filled(level, altarPos())) {
                double jx = (level.random.nextDouble() - 0.5D) * 0.6D;
                double jz = (level.random.nextDouble() - 0.5D) * 0.6D;
                level.addParticle(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                        coreX, coreY, coreZ,
                        slot.pos().getX() + 0.5D - coreX + jx,
                        slot.pos().getY() + PEDESTAL_ITEM_HEIGHT - coreY,
                        slot.pos().getZ() + 0.5D - coreZ + jz);
            }
        }

        // ② 法阵边缘火花：随机钟位、缓缓下飘，整段仪式都有
        if (timer % 4 == 0) {
            double th = level.random.nextDouble() * Math.PI * 2.0D;
            double r = 5.13D;
            level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    coreX + Math.cos(th) * r, worldPosition.getY() + 12.05D, coreZ + Math.sin(th) * r,
                    (level.random.nextDouble() - 0.5D) * 0.02D,
                    -0.01D - level.random.nextDouble() * 0.02D,
                    (level.random.nextDouble() - 0.5D) * 0.02D);
        }

        // ③a 吸收收尾：核心一圈白色火花向外迸开
        if (prevClientTimer < ABSORB_END && timer >= ABSORB_END) {
            for (int i = 0; i < 12; i++) {
                double th = i / 12.0D * Math.PI * 2.0D;
                level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                        coreX, coreY, coreZ,
                        Math.cos(th) * 0.08D, 0.02D, Math.sin(th) * 0.08D);
            }
        }

        // ③b 成品落定：祭坛上方一圈火花 + 几枚归巢符文，配合冲击波环
        if (prevClientTimer < OUTPUT_TICK && timer >= OUTPUT_TICK) {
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
     * 仪式期间每 tick 的观感与保护：锁基座、发碎片、维持环境音。
     *
     * <p><b>为什么要锁</b>：材料是按节拍逐个吃掉的，玩家如果在被吃掉之前把基座上的东西
     * 伸手拿走，配方就永远凑不齐，祭坛会卡在半途。基座锁只拦外部取放，
     * 祭坛自己的 {@link AltarPedestalBlockEntity#extractForRitual()} 照样能拿。</p>
     *
     * <p><b>碎片从哪发</b>：符文亮起到 {@link #SHARD_END}，每个还有东西的基座每 tick 发一枚
     * 「物品自己的贴图碎屑」飞向金色核心 —— 看起来就是材料被一点点抽走。吸收期开始后，
     * 祭坛上的目标物也加入。{@link #ABSORB_END} 起方向反过来：核心把成品的碎屑喷回祭坛。</p>
     *
     * <p><b>为什么 {@link #SHARD_END} 之后立刻停发</b>：碎屑寿命是
     * {@link AltarShardParticleOption#TRAVEL_TICKS} tick，出货与淡出都被排在那之后。
     * 如果继续发，就会出现「产物已经躺在台上、碎屑却还在源源不断从基座喷出来」的错拍。</p>
     */
    private void auraTick(int tick) {
        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, altarPos());

        for (AltarPedestals.Slot slot : filled) {
            slot.holder().lock();
        }

        if (!(level instanceof ServerLevel server)) {
            return;
        }

        // 吸收：基座材料持续被抽向核心，吸收期起祭坛上的目标物也加入
        if (tick >= RUNE_START && tick <= SHARD_END) {
            for (AltarPedestals.Slot slot : filled) {
                emitShard(server, slot.pos().getX() + 0.5D, slot.pos().getY() + PEDESTAL_ITEM_HEIGHT, slot.pos().getZ() + 0.5D,
                        slot.stack());
            }

            // 祭坛上那件目标物<b>不发碎屑</b>：它和金色核心在同一层（ALTAR_ITEM_HEIGHT ==
            // CORE_HEIGHT），碎屑一出膛就已经在核心位置，只会糊成一团光点。
            // 这里只记下「开始被吸」的第一拍，客户端据此算缩小比例 —— 视觉上就是
            // 「基座材料全被吸完之后，台上那件自己慢慢缩到消失」。
            if (tick >= ABSORB_START || filled.isEmpty()) {
                if (absorbStartTick < 0 && !getTarget().isEmpty()) {
                    absorbStartTick = tick;
                }
            }
        }

        // 反向输出：核心把成品的碎屑喷回祭坛，最后一批正好落在 OUTPUT_TICK
        if (tick >= ABSORB_END && tick <= OUTFLOW_END && !pendingResult.isEmpty()) {
            emitOutflow(server, pendingResult);
        }
    }

    /**
     * 从 {@code (x, y, z)} 发一枚该物品的碎屑，直线飞向金色核心。
     *
     * <p>用自定义的 {@link AltarShardParticleOption}：客户端拿到终点坐标后自己按
     * {@code from.lerp(to, progress)} 插值，走满 12 tick 直接 {@code remove()}。
     * 原版 {@code ParticleTypes.ITEM} 做不到 —— 它的水平速度只按 {@code 0.98} 衰减，
     * 寿命结束时还剩七成以上，碎片必然穿过核心继续飞，这正是「飞过头」反复调速度
     * 也调不掉的根本原因。</p>
     */
    private void emitShard(ServerLevel server, double x, double y, double z, ItemStack stack) {
        double targetX = worldPosition.getX() + 0.5D;
        double targetY = worldPosition.getY() + CORE_HEIGHT;
        double targetZ = worldPosition.getZ() + 0.5D;
        Vec3 target = new Vec3(targetX, targetY, targetZ);
        // 一次发好几枚、起点还散开一点：一枚一枚地发看起来像「整块物品平移过去」，
        // 散开发的才读得出「物品被打碎、碎屑各自飞向核心」。
        for (int i = 0; i < SHARDS_PER_EMIT; i++) {
            double ox = x + (server.random.nextDouble() - 0.5D) * SHARD_SPREAD;
            double oy = y + (server.random.nextDouble() - 0.5D) * SHARD_SPREAD;
            double oz = z + (server.random.nextDouble() - 0.5D) * SHARD_SPREAD;
            server.sendParticles(new AltarShardParticleOption(stack, target),
                    ox, oy, oz, 0, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    /**
     * 反向输出：从金色核心发一枚成品碎屑，直线落向祭坛主槽上方。
     *
     * <p>复用 {@link AltarShardParticleOption} —— 它本来就只描述「起点由发包坐标给出、
     * 终点在 {@code target}」，方向反过来即可，客户端插值逻辑一行都不用改。</p>
     */
    private void emitOutflow(ServerLevel server, ItemStack stack) {
        double fromX = worldPosition.getX() + 0.5D;
        double fromY = worldPosition.getY() + CORE_HEIGHT;
        double fromZ = worldPosition.getZ() + 0.5D;
        Vec3 target = new Vec3(fromX, worldPosition.getY() + ALTAR_ITEM_HEIGHT, fromZ);

        for (int i = 0; i < SHARDS_PER_EMIT; i++) {
            double ox = fromX + (server.random.nextDouble() - 0.5D) * SHARD_SPREAD;
            double oy = fromY + (server.random.nextDouble() - 0.5D) * SHARD_SPREAD;
            double oz = fromZ + (server.random.nextDouble() - 0.5D) * SHARD_SPREAD;
            server.sendParticles(new AltarShardParticleOption(stack, target),
                    ox, oy, oz, 0, 0.0D, 0.0D, 0.0D, 0.0D);
        }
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
     * <p>槽在这一拍清空 —— 玩家看到的是碎屑落定、台上空了。副本留在 {@link #absorbedTarget}
     * 里，因为产物的 NBT 继承要靠它；成品也在这里先算出来（{@link #pendingResult}），
     * 反向输出那 50 tick 的碎屑要拿它当贴图。</p>
     *
     * <p>算不出成品（配方被数据包撤掉等）就原样留在槽里不吸，交给中断逻辑正常还回去 ——
     * 不能让玩家的东西凭空消失。</p>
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
        AltarRecipe recipe = server.getRecipeManager()
                .byKey(new ResourceLocation(recipeId))
                .filter(r -> r instanceof AltarRecipe)
                .map(r -> (AltarRecipe) r)
                .orElse(null);
        if (recipe == null) {
            return ItemStack.EMPTY;
        }
        return recipe.assembleWithTarget(source, server.registryAccess());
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

        consumedItems.clear();
        ListTag list = tag.getList(TAG_CONSUMED, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            consumedItems.add(ItemStack.of(list.getCompound(i)));
        }

        // 612~662 之间存档 / 换维度：这两份是玩家的东西和已经算好的成品，丢一份都是凭空吞物品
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
        // setLevel 的时候 renderModel 还是 false，所以**只能**在读完 NBT 之后登记，
        // 写在 setLevel 里等于永远登记不上。
        if (level != null && level.isClientSide) {
            if (this.renderModel) {
                com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.track(this);
            } else {
                com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.untrack(this);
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
        tag.putBoolean(TAG_SHOW_BLUEPRINT, showBlueprint);
        // 客户端要画「正在汇聚成形」的产物，PENDING 必须同步；
        // 已被吸走的目标物副本只有服务端算 NBT 继承时用得上。
        tag.put(TAG_PENDING, pendingResult.save(new CompoundTag()));
        // 缩小动画的起点也要给客户端，否则碎屑已经在飞、个头还是满的
        tag.putInt(TAG_ABSORB_START, absorbStartTick);
        // 客户端要靠它决定成型粒子、以及设计图虚影要不要出现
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
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.untrack(this);
        }
        if (level != null && !level.isClientSide) {
            // 方块被拆：目标物还给玩家，已消耗的材料不退；已经吸进核心的那份同样要还
            dropTarget();
            dropAbsorbedTarget();
            consumedItems.clear();
        }
    }

    /**
     * 渲染包围盒，按 {@link #renderModel} 分两种。
     *
     * <p><b>模型宿主格</b>要给大盒子：{@code LevelRenderer#setupRender} 会用
     * {@link net.minecraftforge.common.extensions.IForgeBlockEntity#getRenderBoundingBox()}
     * 过一遍视锥，默认只覆盖方块自己那一格。整座结构跨 13×5×13，视线一偏那一格就被剔掉，
     * 整块模型消失而选中框还在。</p>
     *
     * <p><b>其余 268 格</b>保持 1×1×1：它们不画东西，正常剔除即可，省掉每帧空渲染调用。</p>
     *
     * <p>纵向要盖住悬在 {@link #CORE_HEIGHT} 格高处的金色核心。</p>
     */
    @Override
    public AABB getRenderBoundingBox() {
        if (this.renderModel) {
            return new AABB(
                    worldPosition.offset(-9, -5, -9),
                    worldPosition.offset(9, (int) Math.ceil(CORE_HEIGHT) + 1, 9));
        }
        return new AABB(worldPosition).inflate(0.0D, CORE_HEIGHT + 1.0D, 0.0D);
    }
}
