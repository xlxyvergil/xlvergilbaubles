package com.xlxyvergil.xlvergilbaubles.block;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.shop.XlShopMenuProvider;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;

/**
 * 泰辛工作台方块：右键打开事件改装件商店。
 * 方块属性（{@code strength(3,6) + lightLevel(8) + noOcclusion}）由 {@code registry.XlBlocks} 注册时传入。
 */
public class XlCountingBenchBlock extends Block implements EntityBlock {

    public XlCountingBenchBlock(Properties properties) {
        super(properties);
    }

    /**
     * 右键入口：打开商店；潜行右键保持 {@link InteractionResult#PASS}，方便叠方块。
     * 开屏包只带方块坐标，目录由 {@code XlShopMenuProvider#createMenu} 另行下发。
     */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            NetworkHooks.openScreen(serverPlayer, new XlShopMenuProvider(pos), pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    /** 只用于给顶部自旋核心提供渲染锚点。 */
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new XlCountingBenchBlockEntity(pos, state);
    }
}
