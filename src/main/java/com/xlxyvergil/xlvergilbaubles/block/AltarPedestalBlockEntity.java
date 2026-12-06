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
 * <p>存档、更新包、首次加入包三条路径共用同一个 {@link #read}/{@link #write}，
 * 结构上不会出现「存档有、同步丢」这类问题。</p>
 */
public class AltarPedestalBlockEntity extends BlockEntity {

    /** 只有一个槽位，且每格只放一件。 */
    public static final int SLOT_LIMIT = 1;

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

    /** 取出全部并清空。 */
    public ItemStack extractAll() {
        return items.extractItem(0, SLOT_LIMIT, false);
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
