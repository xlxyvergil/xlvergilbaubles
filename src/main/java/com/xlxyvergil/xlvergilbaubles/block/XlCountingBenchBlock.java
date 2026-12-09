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
 * 泰辛工作台方块。
 *
 * <p>属性照抄参考工程 {@code com.xlxyvergil.tcc.blocks.TeshinWorkbenchBlock}：
 * {@code strength(3.0F, 6.0F) + lightLevel(8) + noOcclusion()}，由 {@code registry.XlBlocks}
 * 在注册时传入。</p>
 *
 * <p>商店链路（{@code use} → {@code XlShopMenuProvider} → {@code counting_bench} 菜单 →
 * 客户端 {@code XlCountingShopScreen}；下单走 {@code ShopBuyC2SPacket}，服务端在
 * {@code XlShopPurchaseHandler} 里扣货币发饰品）。</p>
 */
public class XlCountingBenchBlock extends Block implements EntityBlock {

    public XlCountingBenchBlock(Properties properties) {
        super(properties);
    }

    /**
     * 右键入口：打开泰辛商店。
     *
     * <p>潜行右键保持 {@link InteractionResult#PASS}，方便叠方块。</p>
     *
     * <p><b>目录同步</b>：照参考工程 {@code TeshinWorkbenchBlock} 的写法，用
     * {@code NetworkHooks.openScreen(player, provider, pos)} 只把方块坐标写进开屏包；
     * 目录由 {@code XlShopMenuProvider#createMenu} 在菜单构造期间通过
     * {@code SyncShopCatalogS2CPacket} 先发一趟。菜单因此不持有目录，客户端读的是
     * {@code XlShopClientCatalog}。</p>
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
