package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

/**
 * 祭坛基座方块实体：单槽，容纳一件物品。
 *
 * <p>不走 {@code Container} / GUI，直接把 {@link ItemStackHandler} 登记成
 * {@code Capabilities.ItemHandler.BLOCK} 能力：省掉整套菜单同步代码，漏斗与别的模组自动化天然可用。</p>
 *
 * <p>存档、更新包、首次加入包三条路径共用 {@link #read}/{@link #write}，
 * 不会出现「存档有、同步丢」。</p>
 *
 * <p><b>1.21.1 改写点</b>：旧版惰性能力包装（惰性字段 + 覆写 {@code getCapability}
 * 与 {@code invalidateCaps}）整体删除 —— NeoForge 1.21 的能力由
 * {@link RegisterCapabilitiesEvent} 集中登记（见文件末尾的 {@link CapabilityRegistration}），
 * 方块实体本身只持有一个普通的 {@link ItemStackHandler} 字段。</p>
 */
public class AltarPedestalBlockEntity extends BlockEntity {

    /** 只有一个槽位，且每格只放一件。 */
    public static final int SLOT_LIMIT = 1;

    /** 每次锁定时长（tick）。祭坛每 tick 刷新一次，所以仪式期间一直是锁的。 */
    private static final int LOCK_REFRESH = 5;

    /** 剩余锁定 tick；&gt;0 时外部取放一律被拒。 */
    private int locked = 0;

    /**
     * 祭坛自己消耗材料时置位，绕过 {@link #locked}。
     *
     * <p>仪式期间基座必须锁住，否则玩家能在材料被「吃掉」之前伸手拿走，
     * 让配方中途失效；但祭坛内部的消耗又必须放行 —— 用一个只在单次调用期间
     * 有效的标志区分，比暴露一个「无视锁定的公开方法」安全。</p>
     */
    private boolean internalExtract = false;

    /** 能力提供者就是这个字段，能力登记在 {@link CapabilityRegistration} 里一次性完成。 */
    public final ItemStackHandler handler = new ItemStackHandler(1) {
        @Override
        public int getSlotLimit(int slot) {
            return SLOT_LIMIT;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            sync();
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (isLocked() && !internalExtract) {
                return ItemStack.EMPTY;
            }
            return super.extractItem(slot, amount, simulate);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (isLocked() && !internalExtract) {
                return stack;
            }
            return super.insertItem(slot, stack, simulate);
        }
    };

    public AltarPedestalBlockEntity(BlockPos pos, BlockState state) {
        super(XlBlocks.PEDESTAL_BE.get(), pos, state);
    }

    public ItemStack getStored() {
        return handler.getStackInSlot(0);
    }

    public boolean isEmpty() {
        return handler.getStackInSlot(0).isEmpty();
    }

    /** 只在槽位为空时放入，返回剩余（放不进的部分）。 */
    public ItemStack insert(ItemStack stack) {
        return handler.insertItem(0, stack, false);
    }

    /** 取出全部并清空。锁定时返回空，外部（玩家、漏斗）拿不走。 */
    public ItemStack extractAll() {
        return handler.extractItem(0, SLOT_LIMIT, false);
    }

    /**
     * 祭坛仪式内部消耗：绕过锁定。
     *
     * <p>只给 {@code AltarBlockEntity#consumeAt} 用。基座在仪式期间一直是锁的，
     * 走 {@link #extractAll} 会拿不出来。</p>
     */
    public ItemStack extractForRitual() {
        this.internalExtract = true;
        try {
            return handler.extractItem(0, SLOT_LIMIT, false);
        } finally {
            this.internalExtract = false;
        }
    }

    // ---------------------------------------------------------------- 锁定

    public boolean isLocked() {
        return locked > 0;
    }

    /** 把锁定计时重置成 {@link #LOCK_REFRESH} tick。祭坛仪式期间每 tick 调一次。 */
    public void lock() {
        this.locked = LOCK_REFRESH;
    }

    /** 服务端 tick：递减锁定计时。 */
    public void tick() {
        if (locked > 0) {
            --locked;
        }
    }

    // ---------------------------------------------------------------- 存档 / 同步

    private void read(HolderLookup.Provider registries, CompoundTag tag) {
        handler.deserializeNBT(registries, tag.getCompound("inventory"));
    }

    private CompoundTag write(HolderLookup.Provider registries, CompoundTag tag) {
        tag.put("inventory", handler.serializeNBT(registries));
        return tag;
    }

    private void sync() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        write(registries, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        read(registries, tag);
    }

    /**
     * 同步包内容：整份存档数据（{@code saveWithoutMetadata}），
     * 与 1.20.1 的 {@code getUpdateTag()} 语义一致。
     */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * 能力集中登记。
     *
     * <p>NeoForge 1.21 没有可覆写的惰性能力入口，能力必须在
     * {@link RegisterCapabilitiesEvent} 里声明一次。放在这里而不是主类，是为了让
     * 「基座暴露物品能力」这件事和基座实体同文件，改的时候不会漏。</p>
     */
    @EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = EventBusSubscriber.Bus.MOD)
    static final class CapabilityRegistration {

        private CapabilityRegistration() {
        }

        @SubscribeEvent
        public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, XlBlocks.PEDESTAL_BE.get(),
                    (pedestal, side) -> pedestal.handler);
        }
    }
}
