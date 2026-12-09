package com.xlxyvergil.xlvergilbaubles.altar.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 多方块结构接口 —— 完整照女仆 {@code com.github.tartaricacid.touhoulittlemaid.api.block.IMultiBlock}。
 *
 * <p>女仆只保留真正用到的三个方法（朝向相关的 {@code directionIsSuitable / getCenterPos /
 * getTemplate} 我们不需要：祭坛结构中心对称，没有 4 个朝向模板）。</p>
 */
public interface IMultiBlock {

    /** 点击的方块是否是这个结构的核心方块（女仆：{@code blockState.is(TagBlock.ALTAR_TORII)}）。 */
    boolean isCoreBlock(BlockState state);

    /** 以 {@code core} 为中心，结构是否完整匹配。 */
    boolean isMatch(Level level, BlockPos core);

    /** 建造结构（女仆：逐格 {@code setBlock(ALTAR, UPDATE_ALL)} + {@code setForgeData}）。 */
    void build(ServerLevel level, BlockPos core);
}