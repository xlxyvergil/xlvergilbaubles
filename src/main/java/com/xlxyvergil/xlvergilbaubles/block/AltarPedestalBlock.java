package com.xlxyvergil.xlvergilbaubles.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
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
 * <p>基座本身<b>不认识祭坛</b>：它只是一个「能放一件物品的方块」，由祭坛反向扫描发现。
 * 单向依赖让两边可以独立修改，祭坛也不必给基座登记关系。</p>
 *
 * <p><b>1.21.1 改写点</b>：{@code Block#use} 已拆成
 * {@link #useItemOn}（手持物品，返回 {@link ItemInteractionResult}）与
 * {@link #useWithoutItem}（空手，返回 {@link InteractionResult}）两条入口，
 * 两者共用 {@link #swap}。</p>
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

    /** 1.21.1 起 {@code BaseEntityBlock} 强制交出方块编解码器；基座没有可序列化状态。 */
    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new AltarPedestalBlock());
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

    /**
     * 服务端 tick：递减锁定计时。
     *
     * <p>锁定值本身不同步给客户端 —— 它只影响能否取放，客户端不需要知道；
     * 物品槽内容仍走 {@code getUpdatePacket} 那条路。</p>
     */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof AltarPedestalBlockEntity pedestal) {
                pedestal.tick();
            }
        };
    }

    @Override
    public ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                           Player player, InteractionHand hand, BlockHitResult hit) {
        // 设计图要自己处理右键（标记所属祭坛），不能被当成材料塞进基座
        if (held.getItem() instanceof com.xlxyvergil.xlvergilbaubles.items.AltarBlueprintItem) {
            return com.xlxyvergil.xlvergilbaubles.items.AltarBlueprintItem.toggle(level, player, pos);
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof AltarPedestalBlockEntity pedestal)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player.isShiftKeyDown()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (pedestal.isLocked()) {
            player.displayClientMessage(Component.translatable(
                    "message.xlvergilbaubles.altar.pedestal_locked"), true);
            return ItemInteractionResult.FAIL;
        }
        return swap(state, level, pos, player, pedestal, held)
                ? ItemInteractionResult.SUCCESS
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                            Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof AltarPedestalBlockEntity pedestal)) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (pedestal.isLocked()) {
            player.displayClientMessage(Component.translatable(
                    "message.xlvergilbaubles.altar.pedestal_locked"), true);
            return InteractionResult.FAIL;
        }
        return swap(state, level, pos, player, pedestal, ItemStack.EMPTY)
                ? InteractionResult.SUCCESS
                : InteractionResult.PASS;
    }

    /**
     * 放 / 取：空基座收下手里那一件，满基座把东西还回去。
     *
     * <p>空手右键满基座就是「取走」，手持东西右键满基座同样是「取走」——
     * 与 1.20.1 一致，不做原地交换（交换会让玩家误以为丢了东西）。</p>
     *
     * @return 交互是否改动了基座内容
     */
    private static boolean swap(BlockState state, Level level, BlockPos pos, Player player,
                                AltarPedestalBlockEntity pedestal, ItemStack held) {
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
        return changed;
    }

    /** 破坏时把台上的物品吐出来。 */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof AltarPedestalBlockEntity pedestal) {
                // 走内部通道：拆基座时就算处于锁定状态，台上的东西也必须还回来
                ItemStack stack = pedestal.extractForRitual();
                if (!stack.isEmpty()) {
                    Block.popResource(level, pos, stack);
                }
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
