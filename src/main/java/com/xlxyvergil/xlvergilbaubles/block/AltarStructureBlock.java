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
 * 整座 13×13×5 的画面由 {@code AltarCoreRenderer} 一次画完，这 269 格只持有数据（原方块、物品、角色标志）。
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
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return false;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        // 设计图要自己处理右键（解散整座），必须在下面接管交互之前让行：
        // Forge 1.20.1 先调方块 use，只有返回 PASS（不消费）才会轮到物品的 useOn；
        // 若走到下面，点核心会被 useCore 当成「没有匹配配方的核心物」当场 CONSUME，
        // 点空基座则会把设计图当材料收走，物品的 useOn 永远轮不到。
        if (player.getItemInHand(hand).getItem() instanceof AltarBlueprintItem) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) || !be.canPlaceItem()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        // 仪式状态（timer / charge / pendingResult）在渲染宿主那一格，玩家点得到的只有宿主上方那格，
        // 所以点核心格要转去宿主操作；祭坛原点取核心格本身，用宿主当原点会让基座环整体下移一层。
        AltarStructureBlockEntity host = hostOf(level, be);
        if (host != null && pos.equals(host.getBlockPos().above())) {
            return useCore(level, host, player, hand);
        }
        return usePedestal(level, pos, player, hand, be, host);
    }

    /**
     * 取这一格的渲染宿主；只有宿主 BE 存在且标记为渲染宿主时才算（否则返回 null）。
     */
    @Nullable
    private static AltarStructureBlockEntity hostOf(Level level, AltarStructureBlockEntity be) {
        BlockPos hostPos = be.getHostPos();
        if (hostPos == null) {
            return null;
        }
        if (level.getBlockEntity(hostPos) instanceof AltarStructureBlockEntity h && h.isRenderModel()) {
            return h;
        }
        return null;
    }

    /** 仪式进行中：给玩家一条 actionbar 提示并拒绝本次交互。 */
    private static InteractionResult rejectWhileRunning(Player player) {
        player.displayClientMessage(Component.translatable(
                "message.xlvergilbaubles.altar.running").withStyle(ChatFormatting.RED), true);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult usePedestal(Level level, BlockPos pos, Player player,
                                                 InteractionHand hand, AltarStructureBlockEntity be,
                                                 @Nullable AltarStructureBlockEntity host) {
        // 仪式进行中基座只许祭坛自己按节拍取料：玩家取放一律拒绝，否则材料被抽走还能白拿成品
        if (host != null && host.isRunning()) {
            return rejectWhileRunning(player);
        }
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
     * 核心格的操作：放核心物 / 开仪式 / 取成品。参数是<b>渲染宿主</b>的 BE，祭坛原点取它上方一格
     * （{@link AltarLayout} 的 12 个基座位置表以此为准）。
     * <b>主槽是 {@code target}，不是 {@code storedItem}</b>：基座用 storedItem，主槽全链路读 target。
     */
    private static InteractionResult useCore(Level level, AltarStructureBlockEntity host, Player player,
                                             InteractionHand hand) {
        BlockPos altarPos = host.getBlockPos().above();
        ItemStack held = player.getItemInHand(hand);

        // 仪式进行中核心槽归祭坛：既不能取走目标物（含 617~667 槽已空的那段窗口），
        // 也不能用新目标物重开仪式（start() 会清掉 absorbedTarget / pendingResult）
        if (host.isRunning()) {
            return rejectWhileRunning(player);
        }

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
            if (!(level instanceof ServerLevel server)) {
                return InteractionResult.CONSUME;
            }
            // 合成在启动这一刻就结算完毕：成品算好、材料/目标物只在原位作为动画幽灵
            if (!host.start(server, recipe.getId(), recipe, held.copyWithCount(1), player)) {
                return InteractionResult.CONSUME;
            }
            if (!player.isCreative()) {
                held.shrink(1);
            }
            level.playSound(null, altarPos, SoundEvents.BEACON_ACTIVATE,
                    SoundSource.BLOCKS, 2.0F, 1.2F);
            return InteractionResult.SUCCESS;
        }

        // 对不上任何配方：走逐条诊断 —— 最接近的那条配方、缺哪些材料、哪几座基座数据不符
        // （带坐标与「需要 X，现有 Y」）、哪些是多放的。原来只有一句「不构成任何配方」，
        // 玩家看不出是计数差一次还是拿错了变体。
        player.displayClientMessage(AltarDiagnostics.explain(held, filled, recipes, player), false);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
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
