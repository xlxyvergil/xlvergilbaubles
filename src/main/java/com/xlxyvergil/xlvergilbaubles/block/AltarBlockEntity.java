package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.AltarStructure;
import com.xlxyvergil.xlvergilbaubles.particle.AltarShardParticleOption;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemStackHandler;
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
 * <p>由玩家把目标物放进祭坛触发（见 {@code AltarBlock#tryInsert}），前提是底下信标已激活。
 * 服务端 tick 只推进已在运行的仪式，不轮询信标。</p>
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
 *
 * <p><b>1.21.1 改写点</b>：</p>
 * <ul>
 *   <li>能力暴露从旧的惰性能力包装（{@code getCapability}）改为集中的
 *       {@code RegisterCapabilitiesEvent}（本类不再暴露任何能力，基座的那个见
 *       {@link AltarPedestalBlockEntity.CapabilityRegistration}）；</li>
 *   <li>{@code saveAdditional/load/getUpdateTag} 全部多带 {@link HolderLookup.Provider}，
 *       {@code ItemStackHandler} 的序列化也必须传它；</li>
 *   <li>{@code onDataPacket} 交给基类默认实现（1.21.1 已内置「按 NBT 重载」）；</li>
 *   <li>配方一律 {@link RecipeHolder}：{@code getId()} 不再存在，改从 holder 取；</li>
 *   <li>{@code AltarSigilClient.track} 换成本类的 {@link ClientSink} 空实现（阶段 5 接入）。</li>
 * </ul>
 */
public class AltarBlockEntity extends BlockEntity {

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

    /** 最后一批吸收碎屑发出那一拍。 */
    public static final int SHARD_END = ABSORB_START + ABSORB_TICKS;

    /**
     * 吸收收尾那一拍：最后一批吸收碎屑落定，台上那件东西被吸净、从槽里消失。
     *
     * <p>必须等碎屑飞完（{@link AltarShardParticleOption#TRAVEL_TICKS}）：
     * 物品如果和最后一批碎屑同时消失，观感是「东西还在台上、碎屑却已经断了」。</p>
     *
     * <p>法阵与核心也从这一拍开始淡出。</p>
     */
    public static final int ABSORB_END = SHARD_END + AltarShardParticleOption.TRAVEL_TICKS;

    /** 反向输出时长（612 ~ 662，2.5 秒 = 50 tick）：核心把成品的碎屑喷回祭坛。 */
    public static final int OUTFLOW_SPAN = 50;

    /** 最后一批输出碎屑发出那一拍（还要飞 {@code TRAVEL_TICKS} 才落到祭坛上）。 */
    public static final int OUTFLOW_END = ABSORB_END + OUTFLOW_SPAN - AltarShardParticleOption.TRAVEL_TICKS;

    /** 成品落到祭坛上那一拍 = 最后一批输出碎屑的落定点。 */
    public static final int OUTPUT_TICK = ABSORB_END + OUTFLOW_SPAN;

    /** 淡出开始那一拍，与吸收收尾同一拍。 */
    public static final int FADE_START = ABSORB_END;

    /** 淡出时长（3 秒 = 60 tick）。 */
    public static final int FADE_TICKS = 60;

    public static final int TOTAL_TICKS = FADE_START + FADE_TICKS;

    /** 金色核心的悬浮高度（格，相对方块底面）。客户端渲染与粒子终点共用。 */
    public static final double CORE_HEIGHT = 3.5D;

    /** 基座上方物品的渲染高度（相对基座方块底面）。 */
    public static final double PEDESTAL_ITEM_HEIGHT = 1.05D;

    /** 祭坛主槽上方物品的渲染高度（相对祭坛方块底面）。 */
    public static final double ALTAR_ITEM_HEIGHT = 1.55D;

    /** 每次发射的碎屑枚数。3 枚足够读出「碎裂」。 */
    private static final int SHARDS_PER_EMIT = 3;

    /** 碎屑起点的随机散布半径（格）。 */
    private static final double SHARD_SPREAD = 0.5D;

    private static final String TAG_CHARGE = "Charge";
    private static final String TAG_TIMER = "Timer";
    private static final String TAG_RECIPE = "Recipe";
    private static final String TAG_TARGET = "Target";
    private static final String TAG_CONSUMED = "Consumed";

    /** 设计图虚影开关的 NBT 键。 */
    private static final String TAG_SHOW_BLUEPRINT = "ShowBlueprint";

    /** 已被吸净的目标物 / 已算好的成品：612~662 之间存档必须保住，否则凭空吞物品。 */
    private static final String TAG_ABSORBED = "Absorbed";
    private static final String TAG_PENDING = "Pending";
    private static final String TAG_ABSORB_START = "AbsorbStart";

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

    /** 已经被吃掉的基座材料副本，中断时原样吐回去。 */
    private final List<ItemStack> consumedItems = new ArrayList<>();

    /**
     * 在 {@link #ABSORB_END} 被吸净的目标物。
     *
     * <p>槽在同一拍就清空（玩家看到「东西被吸没了」），但产物 NBT 继承要靠这份副本，
     * 它留到 {@link #OUTPUT_TICK} 才算完，并且随存档保存。</p>
     */
    private ItemStack absorbedTarget = ItemStack.EMPTY;

    /**
     * 在 {@link #ABSORB_END} 就算好的成品，等 {@link #OUTPUT_TICK} 落盘。
     *
     * <p>提前算是因为反向输出那 50 tick 的碎屑贴图要取样自产物本身。</p>
     */
    private ItemStack pendingResult = ItemStack.EMPTY;

    /**
     * 祭坛上那件东西「真正开始被吸」的那一拍；-1 表示还没开始。
     *
     * <p>起点不是固定的 {@link #ABSORB_START}：基座材料被吃空的时刻取决于配方要几个材料
     * （3 个材料的配方在 tick 120 就吃光了，12 个才等到 480）。客户端拿这个值算缩小比例，
     * 碎屑和缩放才会同步。</p>
     */
    private int absorbStartTick = -1;

    /** 设计图虚影开关：由服务端写入并同步，客户端只读。 */
    private boolean showBlueprint = false;

    public AltarBlockEntity(BlockPos pos, BlockState state) {
        super(XlBlocks.ALTAR_BE.get(), pos, state);
    }

    // ---------------------------------------------------------------- 目标物槽

    public ItemStack getTarget() {
        return target.getStackInSlot(0);
    }

    /**
     * 612~662 之间给客户端看的「预告产物」。
     *
     * <p>客户端拿它画正在汇聚成形的成品（缩放由 0 长到 1）；662 落盘后这个值清空，
     * 目标物槽接管渲染。随 block entity 数据包同步。</p>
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
     * <p>{@code setChanged()} 只标脏，等下一次存档才写盘，<b>不会</b>发网络包 —— 槽位被玩家
     * 拿走或放入时必须显式推一次，否则客户端一直显示旧物品。</p>
     */
    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public boolean hasTarget() {
        return !getTarget().isEmpty();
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

    public void start(@Nullable ResourceLocation recipe) {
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
     * <p>已经吃掉的材料<b>不退</b>：仪式是一笔已付出去的代价，中途拆信标 / 抽走材料就该白花；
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
     * 所以中断 / 拆方块时必须单独处理这一份。未落盘的成品直接丢弃 —— 没做完的仪式不该白送。</p>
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

        // 中断检查：信标灭了 / 基座被挖了，立刻中止并退材料
        if (!AltarStructure.isBeaconActive(level, worldPosition)) {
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
            // 龙吼放在仪式真正收场这一拍：此时法阵、金色核心、环境音都已经淡完。
            level.playSound(null, worldPosition, SoundEvents.ENDER_DRAGON_GROWL,
                    SoundSource.BLOCKS, 6.0F, 0.85F);
            timer = -1;
            recipeId = "";
        }
        setChanged();
        server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /**
     * 仪式期间每 tick 的观感与保护：锁基座、发碎片、维持环境音。
     *
     * <p><b>为什么要锁</b>：材料是按节拍逐个吃掉的，玩家如果在被吃掉之前把基座上的东西
     * 伸手拿走，配方就永远凑不齐，祭坛会卡在半途。基座锁只拦外部取放，
     * 祭坛自己的 {@link AltarPedestalBlockEntity#extractForRitual()} 照样能拿。</p>
     *
     * <p><b>碎片从哪发</b>：符文亮起到 {@link #SHARD_END}，每个还有东西的基座每 tick 发一枚
     * 「物品自己的贴图碎屑」飞向金色核心。吸收期开始后，祭坛上的目标物也加入。
     * {@link #ABSORB_END} 起方向反过来：核心把成品的碎屑喷回祭坛。</p>
     */
    private void auraTick(int tick) {
        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, worldPosition);

        for (AltarPedestals.Slot slot : filled) {
            slot.pedestal().lock();
        }

        if (!(level instanceof ServerLevel server)) {
            return;
        }

        // 吸收：基座材料持续被抽向核心，吸收期起祭坛上的目标物也加入
        if (tick >= RUNE_START && tick <= SHARD_END) {
            for (AltarPedestals.Slot slot : filled) {
                emitShard(server,
                        slot.pos().getX() + 0.5D, slot.pos().getY() + PEDESTAL_ITEM_HEIGHT, slot.pos().getZ() + 0.5D,
                        slot.stack());
            }

            // 基座已经吃空，就先开始吸台上那件 —— 否则材料少的配方要干等一大段没有碎屑。
            // 材料充足时仍按 ABSORB_START 统一切入，节奏与符文全亮对齐。
            if (tick >= ABSORB_START || filled.isEmpty()) {
                ItemStack onAltar = getTarget();
                if (!onAltar.isEmpty()) {
                    // 记下第一拍：客户端据此算缩小比例，缩放与碎屑同步
                    if (absorbStartTick < 0) {
                        absorbStartTick = tick;
                    }
                    emitShard(server, worldPosition.getX() + 0.5D, worldPosition.getY() + ALTAR_ITEM_HEIGHT,
                            worldPosition.getZ() + 0.5D, onAltar);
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
     * {@code from.lerp(to, progress)} 插值，走满 {@link AltarShardParticleOption#TRAVEL_TICKS}
     * 直接 {@code remove()}。原版 {@code ParticleTypes.ITEM} 的水平速度只按 {@code 0.98} 衰减，
     * 寿命结束时还剩七成以上，碎片必然穿过核心继续飞。</p>
     */
    private void emitShard(ServerLevel server, double x, double y, double z, ItemStack stack) {
        double targetX = worldPosition.getX() + 0.5D;
        double targetY = worldPosition.getY() + CORE_HEIGHT;
        double targetZ = worldPosition.getZ() + 0.5D;
        Vec3 target = new Vec3(targetX, targetY, targetZ);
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
        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, worldPosition);
        if (filled.isEmpty()) {
            return;
        }
        AltarPedestals.Slot slot = filled.get(0);
        consumedItems.add(slot.stack().copy());
        // 仪式期间基座是锁的，必须走 extractForRitual 才拿得出来
        slot.pedestal().extractForRitual();
        setChanged();
    }

    /**
     * 吸收收尾：把台上那件东西「吸进核心」。
     *
     * <p>槽在这一拍清空（玩家看到碎屑落定、台上空了）；副本留在 {@link #absorbedTarget}
     * 里供产物继承 NBT，成品在这里先算出来（{@link #pendingResult}），反向输出的碎屑
     * 拿它当贴图。</p>
     *
     * <p>算不出成品（配方被数据包撤掉等）就原样留在槽里不吸，交给中断逻辑正常还回去。</p>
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
     * <p>产物<b>不掉落</b>，而是留在目标物槽里 —— 玩家空手右键祭坛取走。这样合成本身是
     * 「把东西放上去、等、再拿下来」的完整动作，不会出现产物弹到半空然后再去捡的割裂感。</p>
     *
     * <p>成就<b>不在这里发</b>：判定标准是「玩家身上出现这件物品」，由成就扫描统一处理。</p>
     */
    private void placeResult() {
        if (pendingResult.isEmpty()) {
            return;
        }
        setTarget(pendingResult);
        this.pendingResult = ItemStack.EMPTY;
        this.absorbedTarget = ItemStack.EMPTY;
    }

    // ---------------------------------------------------------------- 设计图虚影

    public boolean isShowBlueprint() {
        return showBlueprint;
    }

    /**
     * 写入虚影开关。
     *
     * <p>值没变就早退：右键设计图时玩家可能连着点两下，不值得为此存档 + 发包两次。</p>
     */
    public void setShowBlueprint(boolean value) {
        if (this.showBlueprint == value) {
            return;
        }
        this.showBlueprint = value;
        setChanged();
        syncToClients();
    }

    /**
     * 翻转虚影开关。
     *
     * @return 翻转后的值（{@code true} = 现在开着）
     */
    public boolean toggleShowBlueprint() {
        setShowBlueprint(!showBlueprint);
        return showBlueprint;
    }

    // ---------------------------------------------------------------- NBT

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(TAG_CHARGE, charge);
        tag.putInt(TAG_TIMER, timer);
        tag.putString(TAG_RECIPE, recipeId);
        tag.putBoolean(TAG_SHOW_BLUEPRINT, showBlueprint);

        tag.put(TAG_TARGET, target.serializeNBT(registries));

        ListTag list = new ListTag();
        for (ItemStack stack : consumedItems) {
            // 空栈不能进存档列表：1.21 的 ItemStack#save 对 EMPTY 抛 IllegalStateException
            if (!stack.isEmpty()) {
                list.add(stack.save(registries));
            }
        }
        tag.put(TAG_CONSUMED, list);

        // 612~662 之间存档 / 换维度：这两份是玩家的东西和已算好的成品，丢一份都是凭空吞物品。
        // 但空栈同样不能 save（1.21 的 ItemStack#save 对 EMPTY 抛 IllegalStateException，
        // 空祭坛第一次落盘就会崩服）；load 侧本来就是「没有这个键 → EMPTY」，直接不写即可。
        if (!absorbedTarget.isEmpty()) {
            tag.put(TAG_ABSORBED, absorbedTarget.save(registries));
        }
        if (!pendingResult.isEmpty()) {
            tag.put(TAG_PENDING, pendingResult.save(registries));
        }
        tag.putInt(TAG_ABSORB_START, absorbStartTick);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.charge = tag.getInt(TAG_CHARGE);
        this.timer = tag.contains(TAG_TIMER) ? tag.getInt(TAG_TIMER) : -1;
        this.recipeId = tag.getString(TAG_RECIPE);
        // 直接赋字段，不能走 setShowBlueprint：客户端反序列化时回写会再发一次包，形成回环
        this.showBlueprint = tag.getBoolean(TAG_SHOW_BLUEPRINT);
        if (tag.contains(TAG_TARGET)) {
            target.deserializeNBT(registries, tag.getCompound(TAG_TARGET));
        }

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
    }

    /**
     * 同步给客户端的那份数据。
     *
     * <p>用 1.21.1 的标准形态 {@code saveWithoutMetadata}（它同时处理了目标物槽这类
     * 需要 {@link HolderLookup.Provider} 的子序列化），再把客户端用不到的已消耗材料
     * 列表摘掉：那串 {@code ItemStack} 对客户端毫无用处，白占带宽。</p>
     */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        tag.remove(TAG_CONSUMED);
        // 客户端要画「正在汇聚成形」的产物，所以 PENDING 必须同步；
        // 已被吸走的目标物副本纯服务端用，摘掉省带宽。
        tag.remove(TAG_ABSORBED);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---------------------------------------------------------------- 客户端登记

    /**
     * 客户端登记入口。
     *
     * <p>法阵由 {@code client.block.AltarSigilClient} 在 {@code RenderLevelStageEvent} 里按世界
     * 坐标画（不走 BlockEntityRenderer，避开视锥剔除与跨 section 重复收录），所以这里只把
     * 实例交给它维护的弱引用集合。</p>
     *
     * <p><b>类加载安全性</b>：这两个方法只在 {@code level.isClientSide} 的分支里执行，
     * 专用服务器永远不会解析 {@code AltarSigilClient} 这个名字 —— 与 1.20.1 的写法一致。</p>
     */
    static final class ClientSink {
        private ClientSink() {
        }

        static void track(AltarBlockEntity altar) {
            com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.track(altar);
            com.xlxyvergil.xlvergilbaubles.client.block.AltarBlueprintClient.track(altar);
        }

        static void untrack(AltarBlockEntity altar) {
            com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.untrack(altar);
            com.xlxyvergil.xlvergilbaubles.client.block.AltarBlueprintClient.untrack(altar);
        }
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if (level.isClientSide) {
            ClientSink.track(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            ClientSink.untrack(this);
        }
        if (level != null && !level.isClientSide) {
            // 方块被拆：目标物还给玩家，已消耗的材料不退；已经吸进核心的那份同样要还
            dropTarget();
            dropAbsorbedTarget();
            consumedItems.clear();
        }
    }

    /**
     * 渲染包围盒。
     *
     * <p>X / Z 保持方块本身的 1×1 —— 撑到 17×15×17 必然跨 section 边界（16 格一段），
     * {@code LevelRenderer} 对每个包含该 BE 的 RenderChunk 各画一次，同一法阵被画 2~4 遍、
     * 错开半个 section，看起来像两朵花、符文重影。</p>
     *
     * <p>Y 向上扩到金色核心之外：核心悬在 {@link #CORE_HEIGHT} 格高处，不扩包围盒会被
     * 视锥剔除掉。法阵本身由客户端渲染器按世界坐标画，不走这条路径。</p>
     *
     * <p><b>1.21.1 改写点</b>：{@code BlockEntity#getRenderBoundingBox} 已被删除，包围盒
     * 移交渲染器侧（阶段 5 在 {@code BlockEntityRenderer} 里读这个方法）。此处保留为普通
     * 方法，供渲染器复用同一份几何。</p>
     */
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(0.0D, CORE_HEIGHT + 1.0D, 0.0D);
    }
}
