package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 祭坛基座方块实体：单槽，容纳一件物品。
 *
 * <p>不走 {@code Container} / GUI，直接用 Forge 的 {@code IItemHandler} 能力暴露：
 * 省掉整套菜单同步代码，漏斗与别的模组自动化天然可用。</p>
 *
 * <p>存档、更新包、首次加入包三条路径共用 {@link #read}/{@link #write}，
 * 不会出现「存档有、同步丢」。</p>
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

    private ItemStackHandler items = new ItemStackHandler(1) {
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

    private final LazyOptional<IItemHandler> handler = LazyOptional.of(() -> items);

    public AltarPedestalBlockEntity(BlockPos pos, BlockState state) {
        super(XlBlocks.PEDESTAL_BE.get(), pos, state);
    }

    public ItemStack getStored() {
        return items.getStackInSlot(0);
    }

    public boolean isEmpty() {
        return items.getStackInSlot(0).isEmpty();
    }

    /** 只在槽位为空时放入，返回剩余（放不进的部分）。 */
    public ItemStack insert(ItemStack stack) {
        return items.insertItem(0, stack, false);
    }

    /** 取出全部并清空。锁定时返回空，外部（玩家、漏斗）拿不走。 */
    public ItemStack extractAll() {
        return items.extractItem(0, SLOT_LIMIT, false);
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
            return items.extractItem(0, SLOT_LIMIT, false);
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

    private void read(CompoundTag tag) {
        items.deserializeNBT(tag.getCompound("inventory"));
    }

    private CompoundTag write(CompoundTag tag) {
        tag.put("inventory", items.serializeNBT());
        return tag;
    }

    private void sync() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        write(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        read(tag);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return write(super.getUpdateTag());
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt) {
        if (pkt.getTag() != null) {
            read(pkt.getTag());
        }
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        super.load(tag);
        read(tag);
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return handler.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        handler.invalidate();
    }
}
