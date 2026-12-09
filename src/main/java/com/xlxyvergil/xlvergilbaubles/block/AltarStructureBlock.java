package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.XlAltarRecipes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 祭坛成型后每一格的占位方块 —— <b>方块层完全不渲染</b>。
 *
 * <p>和女仆 {@code BlockAltar} 在成型后扮演的角色一样：整座 13×13×5 的画面全部由
 * {@code AltarCoreRenderer} 一次画完，这 269 格只负责持有数据（原方块、物品、角色标志）。</p>
 *
 * <p>玩家摆放用的是 {@link AltarBlock}（可见的装饰方块）；成型时 {@code formAt} 把整座替换成
 * 这个方块，原方块记进各自 BE 的 {@code storedState}，破坏时逐格还原。</p>
 */
public class AltarStructureBlock extends Block implements EntityBlock {

    public AltarStructureBlock() {
        super(Properties.of()
                .strength(2.0F, 6.0F)
                .noOcclusion());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AltarStructureBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state,
            net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return (lvl, pos, st, be) -> {
            if (be instanceof AltarStructureBlockEntity altar) {
                altar.serverTick();
            }
        };
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }


    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return false;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) || !be.canPlaceItem()) {
            return InteractionResult.PASS;
        }
        if (be.isRenderModel()) {
            return useCore(level, pos, player, hand, be);
        }
        return usePedestal(level, pos, player, hand, be);
    }

    private static InteractionResult usePedestal(Level level, BlockPos pos, Player player,
                                                 InteractionHand hand, AltarStructureBlockEntity be) {
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            if (be.getStored().isEmpty()) {
                return InteractionResult.PASS;
            }
            ItemStack out = be.extractAll();
            if (!player.addItem(out)) {
                player.drop(out, false);
            }
            return InteractionResult.SUCCESS;
        }
        if (!be.getStored().isEmpty()) {
            return InteractionResult.PASS;
        }
        be.setStoredItem(held.copyWithCount(1));
        if (!player.isCreative()) {
            held.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult useCore(Level level, BlockPos pos, Player player,
                                             InteractionHand hand, AltarStructureBlockEntity be) {
        ItemStack held = player.getItemInHand(hand);

        if (held.isEmpty()) {
            if (be.getStored().isEmpty()) {
                return InteractionResult.PASS;
            }
            ItemStack out = be.extractAll();
            if (!player.addItem(out)) {
                player.drop(out, false);
            }
            return InteractionResult.SUCCESS;
        }

        if (!be.getStored().isEmpty()) {
            player.displayClientMessage(Component.translatable(
                    "message.xlvergilbaubles.altar.slot_full").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }

        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, pos);
        var recipes = level.getRecipeManager().getAllRecipesFor(XlAltarRecipes.ALTAR_TYPE.get());

        for (AltarRecipe recipe : recipes) {
            if (!recipe.matchesTarget(held) || !recipe.matchesPedestals(filled)) {
                continue;
            }
            if (!recipe.advancementMet(player)) {
                player.displayClientMessage(Component.translatable(
                                "message.xlvergilbaubles.altar.locked",
                                Component.translatable("advancement.xlvergilbaubles."
                                        + recipe.getId().getPath()))
                        .withStyle(ChatFormatting.YELLOW), true);
                return InteractionResult.CONSUME;
            }
            be.setStoredItem(held.copyWithCount(1));
            if (!player.isCreative()) {
                held.shrink(1);
            }
            be.start(recipe.getId());
            level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE,
                    SoundSource.BLOCKS, 2.0F, 1.2F);
            return InteractionResult.SUCCESS;
        }

        player.displayClientMessage(Component.translatable(
                "message.xlvergilbaubles.altar.no_recipe").withStyle(ChatFormatting.RED), false);
        return InteractionResult.CONSUME;
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) {
            BlockPos host = be.getHostPos();
            if (level.getBlockEntity(host) instanceof AltarStructureBlockEntity altar && altar.isFormed()) {
                altar.disband();
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }
}