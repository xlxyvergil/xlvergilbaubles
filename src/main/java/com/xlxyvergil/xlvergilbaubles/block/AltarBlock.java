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
 * 核心祭坛方块 —— <b>玩家摆放的装饰方块，正常渲染</b>。
 *
 * <p>它不是「多方块的不渲染占位」：那一步由成型时的
 * {@link AltarStructureBlock} 取代。这个方块只负责摆在结构正中央、
 * 让 {@code AltarPattern} 认出「这里是一座祭坛的核心」。成型后它会被整座换成
 * {@code altar_structure}，原方块记在 BE 的 {@code storedState} 里，破坏时还原。</p>
 *
 * <p>和女仆的对照：女仆玩家摆的是原版方块（橡木/羊毛），成型时换成 {@code BlockAltar}（不渲染）；
 * 我们玩家摆的是这个方块，成型时换成 {@code altar_structure}（不渲染）—— 同一套模式。</p>
 */
public class AltarBlock extends Block {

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