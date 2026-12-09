package com.xlxyvergil.xlvergilbaubles.altar.multiblock;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 多方块结构接口：核心方块识别、结构完整性比对、逐格建造三个职责。
 * 只保留祭坛实际用到的三个方法；结构中心对称，不需要按朝向取不同模板。
 */
public interface IMultiBlock {

    /** 点击的方块是否是这个结构的核心方块（子类按自己的核心方块判断）。 */
    boolean isCoreBlock(BlockState state);

    /** 以 {@code core} 为中心，结构是否完整匹配。 */
    boolean isMatch(Level level, BlockPos core);

    /** 逐格放置占位方块并写入方块实体数据。 */
    void build(ServerLevel level, BlockPos core);
}