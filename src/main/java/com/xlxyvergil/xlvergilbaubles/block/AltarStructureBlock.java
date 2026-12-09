package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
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
        if (!(level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) || !be.canPlaceItem()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        // 仪式状态（timer / charge / pendingResult）全在渲染宿主那一格上，而玩家点得到、
        // 看得见的只有宿主<b>上方一格</b>那块祭坛方块。所以点核心格时要转去宿主操作，
        // 并把「祭坛原点」（12 个基座的位置表从这里推算）定成核心格本身 ——
        // 用宿主当原点会让基座环整体下移一层，配方永远匹配不上。
        if (level.getBlockEntity(be.getHostPos()) instanceof AltarStructureBlockEntity host
                && host.isRenderModel() && pos.equals(host.getBlockPos().above())) {
            return useCore(level, host, player, hand);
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

    /**
     * 核心格的操作：放核心物 / 开仪式 / 取成品。
     *
     * <p>参数是<b>渲染宿主</b>的 BE（仪式状态都在它身上），祭坛原点取它上方一格 ——
     * 那一格才是玩家点得到、也是 12 个基座位置表 {@link AltarLayout} 的原点。</p>
     *
     * <p><b>主槽是 {@code target}，不是 {@code storedItem}</b>：基座用的是 {@code storedItem}，
     * 祭坛主槽用的是 {@code target} —— {@code absorbTarget()} / {@code placeResult()} /
     * {@code dropTarget()} 和客户端绘制读的全是 {@code target}。之前这里写错槽位，
     * 结果是仪式能开、能转完，但 {@code absorbTarget()} 拿到空槽直接返回，
     * 成品不落盘、目标物也不消耗。</p>
     */
    private static InteractionResult useCore(Level level, AltarStructureBlockEntity host, Player player,
                                             InteractionHand hand) {
        BlockPos altarPos = host.getBlockPos().above();
        ItemStack held = player.getItemInHand(hand);

        if (held.isEmpty()) {
            if (!host.hasTarget()) {
                return InteractionResult.PASS;
            }
            ItemStack out = host.getTarget().copy();
            host.setTarget(ItemStack.EMPTY);
            if (!player.addItem(out)) {
                player.drop(out, false);
            }
            return InteractionResult.SUCCESS;
        }

        if (host.hasTarget()) {
            player.displayClientMessage(Component.translatable(
                    "message.xlvergilbaubles.altar.slot_full").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }

        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, altarPos);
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
            host.setTarget(held.copyWithCount(1));
            if (!player.isCreative()) {
                held.shrink(1);
            }
            host.start(recipe.getId());
            level.playSound(null, altarPos, SoundEvents.BEACON_ACTIVATE,
                    SoundSource.BLOCKS, 2.0F, 1.2F);
            return InteractionResult.SUCCESS;
        }

        player.displayClientMessage(Component.translatable(
                "message.xlvergilbaubles.altar.no_recipe").withStyle(ChatFormatting.RED), false);
        return InteractionResult.CONSUME;
    }

    /**
     * 挖掉任意一格 → 整座结构就地还原成建造前的方块。
     *
     * <p>照女仆 {@code BlockAltar#playerWillDestroy}：每一格都可能是玩家挖的那一格，
     * 所以不查「宿主在哪」，直接用<b>这一格自己</b> BE 里存的 posList 把其它 268 格还原；
     * 自己这格已经是空气了，就把它的原方块作为掉落物还给玩家（否则玩家白丢一块平滑石英）。
     * 这一格换回原方块由 {@code super.playerWillDestroy} 之后的正常破坏流程完成 ——
     * 也就是说挖掉的那格直接变成原方块，和女仆完全一致。</p>
     */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) {
            be.restoreAllExceptSelf();
            if (!player.isCreative()) {
                BlockState stored = be.getStoredState();
                if (stored != null && !stored.isAir()) {
                    Block.popResource(level, pos, new ItemStack(stored.getBlock()));
                }
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }
}