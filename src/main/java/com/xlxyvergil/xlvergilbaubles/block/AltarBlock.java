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
 * 核心祭坛方块 —— 玩家摆放的装饰方块，按方块模型正常渲染。
 *
 * <p>它只是 {@code MultiBlockManager} 认领的结构核心格：成型后整座换成不渲染的
 * {@link AltarStructureBlock}，原方块记在那一格方块实体的 {@code storedState} 里。</p>
 *
 * <p>碰撞箱按三层台座轮廓拼出，不用整格 —— 否则玩家站在旁边会被一层看不见的墙挡住；
 * 遮挡形状留空，相邻方块朝向它的面才不会被误剔。</p>
 */
public class AltarBlock extends Block {

    /** 模型总高（像素），四层台座收顶到整格高度。 */
    public static final double MODEL_HEIGHT_PX = 16.0;

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(2.0, 0.0, 2.0, 14.0, 3.0, 14.0),
            Block.box(4.0, 3.0, 4.0, 12.0, 13.0, 12.0),
            Block.box(2.0, 13.0, 2.0, 14.0, MODEL_HEIGHT_PX, 14.0));

    public AltarBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(3.0F, 6.0F)
                .lightLevel(state -> 12));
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

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }
}
