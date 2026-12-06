package com.xlxyvergil.xlvergilbaubles.block;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.shop.XlShopMenuProvider;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Vector3f;

/**
 * 泰辛工作台方块。
 *
 * <p>属性照抄参考工程 {@code com.xlxyvergil.tcc.blocks.TeshinWorkbenchBlock}：
 * {@code strength(3.0F, 6.0F) + lightLevel(8) + noOcclusion()}，由 {@code registry.XlBlocks}
 * 在注册时传入。</p>
 *
 * <p>商店链路（{@code useItemOn} → {@code XlShopMenuProvider} → {@code counting_bench} 菜单 →
 * 客户端 {@code XlCountingShopScreen}；下单走 {@code ShopBuyC2SPacket}，服务端在
 * {@code XlShopPurchaseHandler} 里扣货币发饰品）。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code Block#use} 已拆成
 * {@code useItemOn(ItemStack, BlockState, Level, BlockPos, Player, InteractionHand, BlockHitResult)}
 * 与 {@code useWithoutItem(...)}，返回值也从 {@code InteractionResult} 变为
 * {@link ItemInteractionResult}（没有 {@code PASS}，对应值是
 * {@link ItemInteractionResult#PASS_TO_DEFAULT_BLOCK_INTERACTION}）。开屏改走
 * {@code ServerPlayer#openMenu(provider, pos)}。</p>
 */
public class XlCountingBenchBlock extends Block implements EntityBlock {

    /** 深蓝粒子环：从方块中心向外扩散，颜色比核心更深。 */
    private static final DustParticleOptions RING =
            new DustParticleOptions(new Vector3f(0.06F, 0.20F, 0.55F), 0.5F);

    public XlCountingBenchBlock(Properties properties) {
        super(properties);
    }

    /**
     * 右键入口：打开泰辛商店。
     *
     * <p>潜行右键保持 {@link ItemInteractionResult#PASS_TO_DEFAULT_BLOCK_INTERACTION}，方便叠方块。</p>
     *
     * <p><b>目录同步</b>：照参考工程 {@code TeshinWorkbenchBlock} 的写法，只用
     * {@code openMenu(player, provider, pos)} 把方块坐标写进开屏包；目录由
     * {@code XlShopMenuProvider#createMenu} 在菜单构造期间通过
     * {@code SyncShopCatalogS2CPacket} 先发一趟。菜单因此不持有目录，客户端读的是
     * {@code XlShopClientCatalog}。</p>
     */
    @Override
    public ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                           Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isSecondaryUseActive()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new XlShopMenuProvider(pos), pos);
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** 空手右键也必须开屏（1.21.1 把 {@code use} 拆成两半，不实现这一半会让空手点击落空）。 */
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                            Player player, BlockHitResult hit) {
        if (player.isSecondaryUseActive()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new XlShopMenuProvider(pos), pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    /** 向外扩散的深蓝粒子环：每 2 秒一圈，半径从 0.95 格缩到 0.20 格。 */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        long time = level.getGameTime();
        if (time % 6L != 0L) {
            return;
        }
        double phase = (time % 42L) / 42.0D;
        double radius = 0.95D - phase * 0.75D;
        double centerX = pos.getX() + 0.5D;
        double centerZ = pos.getZ() + 0.5D;
        double y = pos.getY() + 0.25D + phase * 0.85D;
        for (int i = 0; i < 44; i++) {
            double angle = Math.PI * 2.0D * i / 44.0D;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            level.addParticle(RING, centerX + cos * radius, y, centerZ + sin * radius,
                    -cos * 0.010D, 0.0D, -sin * 0.010D);
        }
    }

    /** 只用于给顶部自旋核心提供渲染锚点。 */
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new XlCountingBenchBlockEntity(pos, state);
    }
}
