package com.xlxyvergil.xlvergilbaubles.block;

import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 泰辛工作台的方块实体（空壳）。
 *
 * <p>方块实体本身不保存任何商店状态 —— 服务端每次开屏现算目录，客户端只从开屏包读。
 * 它存在的唯一理由是给「顶部自旋核心」的渲染器一个锚点（{@code BlockEntityRenderer}
 * 需要一个 BE 才能挂）。</p>
 *
 * <p>1.21.1：本类没有 {@code saveAdditional}/{@code loadAdditional} 覆写，因此不存在
 * {@code load} → {@code loadAdditional(CompoundTag, HolderLookup.Provider)} 的签名迁移问题；
 * 构造器签名（{@code BlockPos, BlockState}）在 1.21.1 未变。</p>
 */
public class XlCountingBenchBlockEntity extends BlockEntity {

    public XlCountingBenchBlockEntity(BlockPos pos, BlockState state) {
        super(XlBlocks.COUNTING_BENCH_BE.get(), pos, state);
    }

    // 无需 ticker / NBT；若顶部核心要做旋转动画，可在此暴露一个只读的
    // level#getGameTime 派生角度，由客户端渲染器直接读。
}
