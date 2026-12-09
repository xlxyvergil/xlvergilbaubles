package com.xlxyvergil.xlvergilbaubles.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 祭坛基座：单物品展示台，12 个环绕祭坛摆成一个环。
 *
 * <p>基座本身<b>不认识祭坛</b>：它只是一个装饰方块，由祭坛反向扫描发现，单向依赖让两边可以
 * 独立修改。未成型时它不承担任何「放材料 / 取材料」职责 —— 那些能力在成型后的多方块结构上，
 * 由带 {@code canPlaceItem} 标志的 {@link AltarStructureBlockEntity} 承载。</p>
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
}
