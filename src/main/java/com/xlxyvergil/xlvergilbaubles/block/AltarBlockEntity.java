package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.AltarStructure;
import com.xlxyvergil.xlvergilbaubles.altar.XlAltarRecipes;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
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
import com.xlxyvergil.xlvergilbaubles.particle.AltarShardParticleOption;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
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
 *   40 ~ 520   12 个符文逐个出现（每个 20 tick），每 40 tick 吃掉一个材料
 *  520 ~ 600   吸收期：祭坛上的目标物碎成粒子，和基座材料一起被吸进金色核心
 *  600 ~ 612   最后一批碎屑还在飞，台上那件东西仍处于「正在被吸」的状态
 *  612         最后一批碎屑落定，成品落到祭坛上，法阵与核心开始淡出
 *  672         淡出结束：末影龙吼 + 信标打回未激活
 * </pre>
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

    /**
     * 最后一批碎屑发出那一拍。
     *
     * <p>祭坛主槽的物品从 {@link #ABSORB_START} 起一边碎一边被吸，到这一拍为止。
     * 之后不再发新碎屑，等着已经在飞的这批落定。</p>
     */
    public static final int SHARD_END = ABSORB_START + ABSORB_TICKS;

    /**
     * 成品落到祭坛上、开始淡出那一拍。
     *
     * <p><b>必须等碎屑飞完：</b>{@link #SHARD_END} 发出的那批碎屑还要
     * {@link AltarShardParticleOption#TRAVEL_TICKS} tick 才抵达核心。出货如果和最后一批
     * 碎屑同时发生，观感是「产物已经躺在台上了，可台面上东西的碎屑还在半空飞」——
     * 那就等于收尾抢在吸收动作前面。所以出货点 = 最后一批碎屑落定点。</p>
     */
    public static final int FINISH_TICK = SHARD_END + AltarShardParticleOption.TRAVEL_TICKS;

    /** 淡出开始那一拍，与出货同一拍：东西落定就该收场。 */
    public static final int FADE_START = FINISH_TICK;

    /** 淡出时长（3 秒 = 60 tick）。 */
    public static final int FADE_TICKS = 60;

    public static final int TOTAL_TICKS = FADE_START + FADE_TICKS;

    /**
     * 金色核心的悬浮高度（格，相对方块底面）。
     *
     * <p>客户端渲染与粒子终点共用这一个值：改高时粒子会自动跟着飞向新位置，
     * 不会出现「核心挪了、碎片还飞旧地方」。</p>
     */
    public static final double CORE_HEIGHT = 3.5D;

    /**
     * 基座上方物品的渲染高度（相对基座方块底面）。
     *
     * <p>碎片的起点必须和它对齐，否则看起来是「从物品旁边凭空冒出来」。
     * 客户端 {@code AltarSigilClient} 渲染基座物品时也用这个值。</p>
     */
    public static final double PEDESTAL_ITEM_HEIGHT = 1.05D;

    /**
     * 祭坛主槽上方物品的渲染高度（相对祭坛方块底面）。
     *
     * <p>吸收期碎的正是这件东西，碎片起点必须和它重合，否则会看到「物品还在、
     * 碎片从下面另起一处冒出来」。</p>
     */
    public static final double ALTAR_ITEM_HEIGHT = 1.55D;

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
     * 是否在这座祭坛上开启了「设计图虚影」。
     *
     * <p>由玩家手持祭坛设计图右键写入，客户端只读。虚影以祭坛自身坐标为锚点绘制，
     * 与玩家视角无关；12 个基座全部到位后自动不画（标记保留，拆掉基座会重新出现）。</p>
     */
    private boolean showBlueprint;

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
        syncToClients();
    }

    /**
     * 把方块实体数据推给客户端。
     *
     * <p>{@code setChanged()} 只标脏，等下一次存档才写盘，**不会**发网络包 —— 槽位被玩家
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
        if (timer == FINISH_TICK) {
            finishCrafting(server);
        }
        timer++;
        if (timer >= TOTAL_TICKS) {
            // 龙吼放在仪式真正收场这一拍：此时法阵、金色核心、环境音都已经淡完，
            // 一声吼就是「结束了」的信号。早先它在 FINISH_TICK 响，吼完之后法阵还要转
            // 三秒才停，玩家会以为合成还没完。
            level.playSound(null, worldPosition, SoundEvents.ENDER_DRAGON_GROWL,
                    SoundSource.BLOCKS, 6.0F, 0.85F);
            timer = -1;
            recipeId = "";
            AltarStructure.resetBeacon(level, worldPosition);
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
     * <p><b>碎片从哪发</b>：符文亮起到吸收期结束（{@link #FINISH_TICK}），每个还有东西
     * 的基座每 tick 发一枚「物品自己的贴图碎屑」飞向金色核心 —— 看起来就是材料被一点点
     * 抽走。吸收期开始后，祭坛上的目标物也加入。</p>
     *
     * <p><b>为什么 {@link #SHARD_END} 之后立刻停发</b>：碎屑寿命是
     * {@link AltarShardParticleOption#TRAVEL_TICKS} tick，出货与淡出都被排在那之后。
     * 如果继续发，就会出现「产物已经躺在台上、碎屑却还在源源不断从基座喷出来」的错拍。</p>
     */
    private void auraTick(int tick) {
        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, worldPosition);

        for (AltarPedestals.Slot slot : filled) {
            slot.pedestal().lock();
        }

        if (tick < RUNE_START || tick > SHARD_END) {
            return;
        }

        if (!(level instanceof ServerLevel server)) {
            return;
        }

        for (AltarPedestals.Slot slot : filled) {
            emitShard(server, slot.pos().getX() + 0.5D, slot.pos().getY() + PEDESTAL_ITEM_HEIGHT, slot.pos().getZ() + 0.5D,
                    slot.stack());
        }

        if (tick >= ABSORB_START) {
            ItemStack onAltar = getTarget();
            if (!onAltar.isEmpty()) {
                emitShard(server, worldPosition.getX() + 0.5D, worldPosition.getY() + ALTAR_ITEM_HEIGHT,
                        worldPosition.getZ() + 0.5D, onAltar);
            }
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
        // 仪式期间基座是锁的，必须走 extractForRitual 才拿得出来
        slot.pedestal().extractForRitual();
        setChanged();
    }

    /**
     * 按当下条件把仪式踢起来：配方与成就门都判在这里，不满足就什么都不做，
     * 玩家看到的是「信标亮了但法阵没起来」，配合右键提示能自己找到原因。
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
            // 绑定判定不在这里做：这里只能拿到「32 格内最近的人」，玩家旁边站着别人时会
            // 判错对象。require_owner 由 AltarBlock#tryInsert 在右键交互时用真正的玩家判。
            start(recipe.getId());
            level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE,
                    SoundSource.BLOCKS, 2.0F, 1.2F);
            return;
        }
    }

    /**
     * 走到终点：产成品放到祭坛上等玩家取。材料在 {@link #consumeAt} 里已经吃完了。
     *
     * <p>产物<b>不掉落</b>，而是留在目标物槽里 —— 玩家空手右键祭坛取走。这样合成本身是
     * 「把东西放上去、等、再拿下来」的完整动作，不会出现产物弹到半空然后再去捡的割裂感。</p>
     *
     * <p>音效不在这里：成品落下的瞬间只是吸收期走完，法阵还要淡出三秒才算仪式结束，
     * 龙吼由 {@code serverTick} 在 {@link #TOTAL_TICKS} 那一拍统一放。</p>
     */
    private void finishCrafting(ServerLevel server) {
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

        // 产物顶替目标物留在槽里：目标物已被"处理"掉，该继承的 NBT 都在 result 上
        setTarget(result);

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
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_TIMER, timer);
        tag.putInt(TAG_CHARGE, charge);
        tag.put(TAG_TARGET, target.serializeNBT());
        tag.putBoolean(TAG_SHOW_BLUEPRINT, showBlueprint);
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
            com.xlxyvergil.xlvergilbaubles.client.AltarBlueprintClient.track(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            com.xlxyvergil.xlvergilbaubles.client.block.AltarSigilClient.untrack(this);
            com.xlxyvergil.xlvergilbaubles.client.AltarBlueprintClient.untrack(this);
        }
        if (level != null && !level.isClientSide) {
            // 方块被拆：目标物还给玩家，已消耗的材料不退
            dropTarget();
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
     * 视锥剔除掉。法阵本身由 {@code AltarSigilClient} 自己按世界坐标画，不走这条路径，
     * 所以纵向扩大不会带来重影。</p>
     */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(0.0D, CORE_HEIGHT + 1.0D, 0.0D);
    }
}
