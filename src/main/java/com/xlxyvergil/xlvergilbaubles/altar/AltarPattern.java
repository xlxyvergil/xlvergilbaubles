package com.xlxyvergil.xlvergilbaubles.altar;

import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 祭坛多方块结构的定义与校验。
 *
 * <p>锚点是<b>核心祭坛方块自己</b>，结构全部由这个坐标推导出来，不写进存档 ——
 * 换句话说「结构」是算出来的，不是记下来的。这样存档里只有一个 {@code formed} 布尔量，
 * 不会出现「坐标表和真实世界对不上」的半坏状态。</p>
 *
 * <h3>组成（自下而上）</h3>
 * <pre>
 *   第 4 层  9×9    ┐
 *   第 3 层  7×7    │ 信标金字塔，每层必须填满、同一层材质统一，
 *   第 2 层  5×5    │ 方块须在 #minecraft:beacon_base_blocks 里
 *   第 1 层  3×3    ┘ （与原版信标金字塔同一条规则）
 *   信标     1     核心正下方
 *   基座     12    {@link AltarLayout} 的 12 个钟面格点，与核心同高
 *   核心     1     锚点自身
 * </pre>
 *
 * <p>共 {@value #MEMBER_COUNT} 格。</p>
 *
 * <h3>本类的现状</h3>
 * <p>成型判定早已改由 {@code altar.nbt} 模板逐格比对（见
 * {@code altar.multiblock.AltarMultiBlock}），本类因此退化为结构常量与报错文案的来源，
 * 没有任何调用入口。下面那张表记录的是旧布局；现行 269 格的形状<b>以模板为准</b>。
 * 信标在旧布局里只是地基的一格，是否被玩家激活完全不参与任何判定。</p>
 */
public final class AltarPattern {

    /** 金字塔层数。满级信标的标准层数，少一层就不算成型。 */
    public static final int PYRAMID_LAYERS = 4;

    /** 整座结构的格数：核心 1 + 信标 1 + 金字塔 164 + 基座 12。 */
    public static final int MEMBER_COUNT = 1 + 1 + 164 + AltarLayout.SLOT_COUNT;

    /** 结构元素的种类，只用于报错。 */
    public enum Kind {
        CORE, BEACON, PYRAMID, PEDESTAL
    }

    /**
     * 校验结果的细分类。
     *
     * <p>{@link #UNLOADED} 不是「结构坏了」：成员格所在的区块没加载时 {@code getBlockState}
     * 会返回空气，照直判会把玩家在远处时的祭坛误解散。调用方看到它应当<b>这一次不判</b>。</p>
     */
    public enum Status {
        OK, UNLOADED, CORE_WRONG, BEACON_MISSING, PYRAMID_INVALID, PEDESTAL_MISSING
    }

    /**
     * 一次校验的结果。
     *
     * @param status 结论
     * @param pos    出问题的那个格子（{@link Status#OK} / {@link Status#UNLOADED} 时可能为 null）
     * @param index  层号（金字塔）/ 基座序号（从 0 起），用不上的场合是 -1
     */
    public record Result(Status status, @Nullable BlockPos pos, int index) {

        public static final Result OK = new Result(Status.OK, null, -1);

        public boolean ok() {
            return this.status == Status.OK;
        }
    }

    private AltarPattern() {
    }

    /**
     * 逐格校验整座结构。
     *
     * <p>顺序按「从中心往外」排：核心 → 信标 → 金字塔 → 基座。前两格最常出问题，
     * 先判它们报错最直接；金字塔是最费时的部分，放倒数第二步。</p>
     *
     * <p>只在服务端调用（{@link Level#hasChunkAt} 在客户端也存在，但结构判定没有客户端用途）。</p>
     */
    public static Result validate(Level level, BlockPos core) {
        // ① 核心方块本身
        if (!level.getBlockState(core).is(XlBlocks.ALTAR.get())) {
            return new Result(Status.CORE_WRONG, core, -1);
        }

        // ② 核心正下方那格信标
        BlockPos beaconPos = core.below();
        if (!level.hasChunkAt(beaconPos)) {
            return new Result(Status.UNLOADED, beaconPos, -1);
        }
        if (!level.getBlockState(beaconPos).is(Blocks.BEACON)) {
            return new Result(Status.BEACON_MISSING, beaconPos, -1);
        }

        // ③ 金字塔：第 i 层在信标下方 i 格，边长 2i+1，整层填满且同层同材质
        for (int layer = 1; layer <= PYRAMID_LAYERS; layer++) {
            int y = beaconPos.getY() - layer;
            Block palette = null;
            for (int dx = -layer; dx <= layer; dx++) {
                for (int dz = -layer; dz <= layer; dz++) {
                    BlockPos p = new BlockPos(beaconPos.getX() + dx, y, beaconPos.getZ() + dz);
                    if (!level.hasChunkAt(p)) {
                        return new Result(Status.UNLOADED, p, layer);
                    }
                    BlockState state = level.getBlockState(p);
                    if (!state.is(BlockTags.BEACON_BASE_BLOCKS)) {
                        return new Result(Status.PYRAMID_INVALID, p, layer);
                    }
                    if (palette == null) {
                        palette = state.getBlock();
                    } else if (palette != state.getBlock()) {
                        return new Result(Status.PYRAMID_INVALID, p, layer);
                    }
                }
            }
        }

        // ④ 12 座基座，位置与 AltarLayout（基座摆放 / JEI 摆位图 / 符文点亮）同源
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            BlockPos p = AltarLayout.at(core, i);
            if (!level.hasChunkAt(p)) {
                return new Result(Status.UNLOADED, p, i);
            }
            if (!level.getBlockState(p).is(XlBlocks.PEDESTAL.get())) {
                return new Result(Status.PEDESTAL_MISSING, p, i);
            }
        }

        return Result.OK;
    }

    /**
     * 把校验结果翻成一句给玩家看的话。
     *
     * <p>放在这里而不是 {@code AltarDiagnostics}：那边管的是配方匹配，这边管的是结构完整性，
     * 两个提示体系互不依赖。{@link Status#OK} 时给的是「可以成型了」的引导语。</p>
     */
    public static Component describe(Result result) {
        return switch (result.status()) {
            case OK -> Component.translatable("message.xlvergilbaubles.altar.form.ready");
            case UNLOADED -> Component.translatable("message.xlvergilbaubles.altar.form.unloaded");
            case CORE_WRONG -> Component.translatable("message.xlvergilbaubles.altar.form.core_wrong");
            case BEACON_MISSING -> Component.translatable(
                    "message.xlvergilbaubles.altar.form.need_beacon", coords(result.pos()));
            case PYRAMID_INVALID -> Component.translatable(
                    "message.xlvergilbaubles.altar.form.bad_pyramid",
                    result.index(), coords(result.pos()));
            case PEDESTAL_MISSING -> Component.translatable(
                    "message.xlvergilbaubles.altar.form.need_pedestal",
                    result.index() + 1, coords(result.pos()));
        };
    }

    /** 坐标串。null 安全：{@link Status#OK} 之类的场合没有坐标。 */
    private static String coords(@Nullable BlockPos pos) {
        if (pos == null) {
            return "?";
        }
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }
}
