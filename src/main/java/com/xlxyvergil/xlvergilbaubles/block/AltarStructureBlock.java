package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarDiagnostics;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.altar.AltarRecipe;
import com.xlxyvergil.xlvergilbaubles.altar.XlAltarRecipes;
import com.xlxyvergil.xlvergilbaubles.items.AltarBlueprintItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 祭坛成型后每一格的占位方块 —— <b>方块层完全不渲染</b>。
 * 整座 13×13×5 的画面由 {@code AltarCoreRenderer} 一次画完，这些格子只持有数据（原方块、物品、角色标志）。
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
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                 BlockEntityType<T> type) {
        return (lvl, pos, st, be) -> {
            if (be instanceof AltarStructureBlockEntity altar) {
                if (lvl.isClientSide) {
                    altar.clientTick();
                } else {
                    altar.serverTick();
                }
            }
        };
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    /**
     * 手持物品右键：核心格放核心物并开仪式，其它可放格放材料。
     * 空手一律让给 {@link #useWithoutItem}（1.21 只在 {@code PASS_TO_DEFAULT_BLOCK_INTERACTION} 时才轮到它）。
     */
    @Override
    public ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                           Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || held.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // 设计图要自己处理右键（解散整座），必须在下面接管交互之前让行：
        // 一旦走到 useCore 就会被当成「没有匹配配方的核心物」当场吃掉，物品的 useOn 永远轮不到。
        if (held.getItem() instanceof AltarBlueprintItem) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!(level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) || !be.canPlaceItem()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        // 仪式状态（timer / charge / pendingResult）在渲染宿主那一格，玩家点得到的只有宿主上方那格，
        // 所以点核心格要转去宿主操作；祭坛原点取核心格本身，用宿主当原点会让基座环整体下移一层。
        AltarStructureBlockEntity host = hostOf(level, pos);
        if (host != null) {
            return useCore(level, host, player, held);
        }
        AltarStructureBlockEntity pedestalHost = renderHostOf(level, be);
        if (pedestalHost != null && pedestalHost.isRunning()) {
            player.displayClientMessage(Component.translatable(
                    "message.xlvergilbaubles.altar.running").withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.CONSUME;
        }
        return usePedestal(player, be, held);
    }

    /** 空手右键：核心格取回目标物，材料格取回材料。 */
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                            Player player, BlockHitResult hit) {
        // 手持物品时 useItemOn 已经让行人，这里不能再动手 —— 否则「基座已满」的提示会连带把物品抠出来
        if (!player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) || !be.canPlaceItem()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        AltarStructureBlockEntity host = hostOf(level, pos);
        if (host != null) {
            if (host.isRunning()) {
                player.displayClientMessage(Component.translatable(
                        "message.xlvergilbaubles.altar.running").withStyle(ChatFormatting.RED), true);
                return InteractionResult.CONSUME;
            }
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
        if (be.getStored().isEmpty()) {
            return InteractionResult.PASS;
        }
        AltarStructureBlockEntity pedestalHost = renderHostOf(level, be);
        if (pedestalHost != null && pedestalHost.isRunning()) {
            player.displayClientMessage(Component.translatable(
                    "message.xlvergilbaubles.altar.running").withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }
        ItemStack out = be.extractAll();
        if (!player.addItem(out)) {
            player.drop(out, false);
        }
        return InteractionResult.SUCCESS;
    }

    /** {@code pos} 若是核心格（渲染宿主正上方）返回宿主方块实体，否则 null。 */
    @Nullable
    private static AltarStructureBlockEntity hostOf(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be)) {
            return null;
        }
        return level.getBlockEntity(be.getHostPos()) instanceof AltarStructureBlockEntity host
                && host.isRenderModel() && pos.equals(host.getBlockPos().above()) ? host : null;
    }

    /** 任意一格所属的渲染宿主：本身是宿主就用自己，否则按 hostPos 找宿主；都拿不到返回 null。 */
    @Nullable
    private static AltarStructureBlockEntity renderHostOf(Level level, AltarStructureBlockEntity be) {
        if (be.isRenderModel()) {
            return be;
        }
        return level.getBlockEntity(be.getHostPos()) instanceof AltarStructureBlockEntity host
                && host.isRenderModel() ? host : null;
    }

    private static ItemInteractionResult usePedestal(Player player, AltarStructureBlockEntity be, ItemStack held) {
        if (!be.getStored().isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        be.setStoredItem(held.copyWithCount(1));
        if (!player.isCreative()) {
            held.shrink(1);
        }
        return ItemInteractionResult.SUCCESS;
    }

    /**
     * 核心格的操作：放核心物 / 开仪式。参数是<b>渲染宿主</b>的 BE，祭坛原点取它上方一格
     * （{@link AltarLayout} 的 12 个基座位置表以此为准）。
     * <b>主槽是 {@code target}，不是 {@code storedItem}</b>：基座用 storedItem，主槽全链路读 target。
     */
    private static ItemInteractionResult useCore(Level level, AltarStructureBlockEntity host,
                                                 Player player, ItemStack held) {
        BlockPos altarPos = host.getBlockPos().above();
        if (host.isRunning()) {
            player.displayClientMessage(Component.translatable(
                    "message.xlvergilbaubles.altar.running").withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.CONSUME;
        }
        if (host.hasTarget()) {
            player.displayClientMessage(Component.translatable(
                    "message.xlvergilbaubles.altar.slot_full").withStyle(ChatFormatting.RED), true);
            return ItemInteractionResult.CONSUME;
        }

        List<AltarPedestals.Slot> filled = AltarPedestals.filled(level, altarPos);
        var recipes = level.getRecipeManager().getAllRecipesFor(XlAltarRecipes.ALTAR_TYPE.get());

        for (var holder : recipes) {
            AltarRecipe recipe = holder.value();
            if (!recipe.matchesTarget(held) || !recipe.matchesPedestals(filled)) {
                continue;
            }
            if (!recipe.advancementMet(player)) {
                player.displayClientMessage(Component.translatable(
                                "message.xlvergilbaubles.altar.locked",
                                Component.translatable("advancement.xlvergilbaubles."
                                        + holder.id().getPath()))
                        .withStyle(ChatFormatting.YELLOW), true);
                return ItemInteractionResult.CONSUME;
            }
            if (!(level instanceof ServerLevel server)) {
                return ItemInteractionResult.CONSUME;
            }
            // 合成在启动这一刻就结算完毕：成品算好、材料/目标物只在原位作为动画幽灵
            if (!host.start(server, holder.id(), recipe, held.copyWithCount(1), player)) {
                return ItemInteractionResult.CONSUME;
            }
            if (!player.isCreative()) {
                held.shrink(1);
            }
            level.playSound(null, altarPos, SoundEvents.BEACON_ACTIVATE,
                    SoundSource.BLOCKS, 2.0F, 1.2F);
            return ItemInteractionResult.SUCCESS;
        }

        // 对不上任何配方：走逐条诊断 —— 最接近的那条配方、缺哪些材料、哪几座基座数据不符
        // （带坐标与「需要 X，现有 Y」）、哪些是多放的。原来只有一句「不构成任何配方」
        player.displayClientMessage(AltarDiagnostics.explain(held, filled,
                recipes.stream().map(RecipeHolder::value).toList(), player), false);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            AltarStructureBlockEntity altar = AltarStructureBlockEntity.loadedAltarAt(server, pos);
            if (altar != null) {
                altar.settleOnBlockReplacement();
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * 挖掉任意一格 → 整座结构就地还原成建造前的方块。每一格都可能是被挖的那格，所以不查宿主，
     * 直接用<b>这一格自己</b> BE 里的 posList 还原其它 268 格；自身那格的原方块作为掉落物还给玩家。
     */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) {
            be.restoreAllExceptSelf();
            if (!player.isCreative()) {
                BlockState stored = be.getStoredState();
                if (stored != null && !stored.isAir()) {
                    Block.popResource(level, pos, new ItemStack(stored.getBlock()));
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
