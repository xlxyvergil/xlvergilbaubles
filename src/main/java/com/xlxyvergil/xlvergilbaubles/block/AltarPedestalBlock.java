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
 */
public class AltarPedestalBlock extends Block {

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


    /**
     * 服务端 tick：递减锁定计时。
     *
     * <p>锁定值本身不同步给客户端 —— 它只影响能否取放，客户端不需要知道；
     * 物品槽内容仍走 {@code getUpdatePacket} 那条路。</p>
     */

    /**
     * 基座现在是<b>普通方块</b>：不再承担「放材料 / 取材料」的职责。
     *
     * <p>这些能力已整体搬到成型后的多方块结构上 —— 12 个基座格由
     * {@code AltarStructureBlockEntity} 承载，带 {@code canPlaceItem} 标志，
     * 放料、取料、合成匹配都走那条路（见 {@code AltarStructureBlock#use}）。</p>
     *
     * <p>这里一律 PASS：对着未成型的基座右键不会塞进任何东西，和普通建筑方块一致。</p>
     */

}
