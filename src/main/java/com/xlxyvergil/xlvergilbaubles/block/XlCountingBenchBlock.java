package com.xlxyvergil.xlvergilbaubles.block;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.shop.XlShopMenuProvider;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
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

/**
 * 泰辛工作台方块：右键打开事件改装件商店。
 *
 * <p>方块属性（{@code strength(3,6) + lightLevel(8) + noOcclusion}）由 {@code registry.XlBlocks}
 * 注册时传入。商店链路：{@code useItemOn} → {@link XlShopMenuProvider} → {@code counting_bench} 菜单 →
 * 客户端 {@code XlCountingShopScreen}；下单走 {@code ShopBuyC2SPacket}，服务端在
 * {@code XlShopPurchaseHandler} 里扣货币发改装件。</p>
 *
 * <p><b>1.21.1 改写点</b>：{@code Block#use} 已拆成
 * {@code useItemOn(ItemStack, BlockState, Level, BlockPos, Player, InteractionHand, BlockHitResult)}
 * 与 {@code useWithoutItem(...)}，返回值也从 {@code InteractionResult} 变为
 * {@link ItemInteractionResult}（没有 {@code PASS}，对应值是
 * {@link ItemInteractionResult#PASS_TO_DEFAULT_BLOCK_INTERACTION}）。开屏改走
 * {@code ServerPlayer#openMenu(provider, pos)}。</p>
 */
public class XlCountingBenchBlock extends Block implements EntityBlock {

    public XlCountingBenchBlock(Properties properties) {
        super(properties);
    }

    /**
     * 右键入口：打开泰辛商店。
     *
     * <p>潜行右键保持 {@link ItemInteractionResult#PASS_TO_DEFAULT_BLOCK_INTERACTION}，方便叠方块。</p>
     *
     * <p><b>目录来源</b>：只用 {@code openMenu(player, provider, pos)} 把方块坐标写进开屏包。
     * 商店目录不再单独下发 —— 条目本身就是原版配方（{@code recipe/shop/*.json}），
     * 随 {@code RecipeManager} 同步；菜单不持有目录，客户端读本端配方表
     * （{@code XlShopClientCatalog}），服务端读 {@code XlShopCatalog}。</p>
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

    /** 只用于给顶部自旋核心提供渲染锚点。 */
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new XlCountingBenchBlockEntity(pos, state);
    }
}
