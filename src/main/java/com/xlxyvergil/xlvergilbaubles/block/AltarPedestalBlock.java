package com.xlxyvergil.xlvergilbaubles.block;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 祭坛基座：单物品展示台，12 个环绕祭坛摆成一个环。
 *
 * <p>基座本身<b>不认识祭坛</b>——它只是一个「能放一件物品的方块」，
 * 由祭坛反向扫描发现自己周围的基座。这种单向依赖让两边可以独立修改：
 * 基座不需要知道自己在参与什么仪式，祭坛也不需要给基座登记关系。</p>
 */
public class AltarPedestalBlock extends BaseEntityBlock {

    /** 台面高度（像素），0.5 格。 */
    private static final double TOP_PX = 8.0;

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(2.0, 0.0, 2.0, 14.0, 3.0, 14.0),
            Block.box(4.0, 3.0, 4.0, 12.0, TOP_PX, 12.0));

    public AltarPedestalBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(2.5F, 6.0F)
                .noOcclusion()
                .lightLevel(state -> 6));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AltarPedestalBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof AltarPedestalBlockEntity pedestal)) {
            return InteractionResult.PASS;
        }

        // 潜行时不做任何事，留给后续「拆基座 / 特殊交互」用
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(hand);
        boolean changed = false;

        if (pedestal.isEmpty()) {
            if (!held.isEmpty()) {
                ItemStack rest = pedestal.insert(held.copyWithCount(1));
                if (rest.isEmpty()) {
                    held.shrink(1);
                    changed = true;
                }
            }
        } else {
            ItemStack out = pedestal.extractAll();
            if (!out.isEmpty()) {
                if (!player.getInventory().add(out)) {
                    player.drop(out, false);
                }
                changed = true;
            }
        }

        if (changed) {
            level.playSound(null, pos, pedestal.isEmpty() ? SoundEvents.ITEM_PICKUP : SoundEvents.ITEM_FRAME_ADD_ITEM,
                    SoundSource.BLOCKS, 0.6F, 1.0F);
            level.sendBlockUpdated(pos, state, state, 3);
        }
        return changed ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    /** 破坏时把台上的物品吐出来。 */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof AltarPedestalBlockEntity pedestal) {
                ItemStack stack = pedestal.extractAll();
                if (!stack.isEmpty()) {
                    Block.popResource(level, pos, stack);
                }
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
