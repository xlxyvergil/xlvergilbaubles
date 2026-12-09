package com.xlxyvergil.xlvergilbaubles.altar;

import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 祭坛多方块结构的定义与校验。
 *
 * <p>锚点是<b>核心祭坛方块自己</b>，结构全部由这个坐标推导出来，不写进存档 ——
 * 「结构」是算出来的，不是记下来的。存档里只有一个 {@code formed} 布尔量。</p>
 *
 * <h3>组成（自下而上，共 269 格）</h3>
 * <pre>
 *   cy-4  底盘     137 格   半径 6.5 格的像素圆（gx²+gz² ≤ 42.25）
 *   cy-3  方塔7×7   49 格 ┐
 *        柱子×12    12 格 │ 柱子格与方塔格不重叠：柱在半径 6，塔在半径 ≤3.5
 *   cy-2  方塔5×5   25 格 │
 *        柱子×12    12 格 │
 *   cy-1  方塔3×3    9 格 │
 *        柱子×12    12 格 ┘
 *   cy    基座×12    12 格   柱顶，与核心同高
 *   cy    核心        1 格   锚点自身
 * </pre>
 *
 * <p><b>台子与柱子接受三种石材任意混搭</b>：石英块 / 黑曜石 / 錾制石英块。不要求同层同材质 ——
 * 玩家想用黑曜石柱子配石英台面就该能搭出来，材质一致性不是结构完整性的一部分。</p>
 *
 * <p>成型后模型会把这些方块统一覆盖成白石英台 + 黑曜石柱 + 镶金的整体外观，所以搭建时的
 * 配色选择只影响成型前的手感，不影响成型结果。</p>
 */
public final class AltarPattern {

    /** 柱子数量，与 {@link AltarLayout#SLOT_COUNT} 一致。 */
    public static final int PILLAR_COUNT = AltarLayout.SLOT_COUNT;

    /** 柱子高度（格）。cy-1 ~ cy-3。 */
    public static final int PILLAR_HEIGHT = 3;

    /** 方塔层数：cy-1 是 3×3，cy-2 是 5×5，cy-3 是 7×7。 */
    public static final int TOWER_LAYERS = 3;

    /** 底盘所在的下沉格数：cy-4。 */
    public static final int DISC_DEPTH = 4;

    /** 底盘半径（格）。6.5 让最外圈正好卡住半径 6 的柱子格。 */
    public static final double DISC_RADIUS = 6.5D;

    /** 底盘半径的平方，避免开根号。 */
    private static final double DISC_RADIUS_SQ = DISC_RADIUS * DISC_RADIUS;

    /** 整座结构的格数：底盘 137 + 方塔 49+25+9 + 柱子 36 + 基座 12 + 核心 1 = 269。 */
    public static final int MEMBER_COUNT = 269;

    /** 结构元素的种类，只用于报错。 */
    public enum Kind {
        CORE, PEDESTAL, PILLAR, TOWER, DISC
    }

    /**
     * 校验结果的细分类。
     *
     * <p>{@link #UNLOADED} 不是「结构坏了」：成员格所在的区块没加载时 {@code getBlockState}
     * 会返回空气，照直判会把玩家在远处时的祭坛误解散。调用方看到它应当<b>这一次不判</b>。</p>
     */
    public enum Status {
        OK, UNLOADED, CORE_WRONG, PEDESTAL_MISSING, PILLAR_MISSING, TOWER_MISSING, DISC_MISSING, BLOCKED
    }

    /**
     * 一次校验的结果。
     *
     * @param status 结论
     * @param pos    出问题的那个格子（{@link Status#OK} / {@link Status#UNLOADED} 时可能为 null）
     * @param index  基座/柱子序号（0 起）或方塔层号（1 起），用不上的场合是 -1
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
     * 按位置锁死的材质要求，<b>不允许混搭</b>。
     *
     * <ul>
     *   <li>柱子 → 只能是黑曜石</li>
     *   <li>底盘 / 方塔 → 只能是平滑石英块（smooth_quartz）</li>
     * </ul>
     *
     * <p>这和模型资产 1:1 对应：模型里台阶是平滑石英、柱身是黑曜石。放错材质会被拒，
     * 手册里的结构示意图就是唯一正确的搭法。</p>
     */
    public static boolean isStructureMaterial(BlockState state, Kind kind) {
        return switch (kind) {
            case PILLAR -> state.is(Blocks.OBSIDIAN);
            case TOWER, DISC -> state.is(Blocks.SMOOTH_QUARTZ);
            default -> false;
        };
    }

    /**
     * 结构格回调。
     *
     * <p>参数是可复用的 {@link BlockPos.MutableBlockPos}，回调里必须<b>立即</b>用完，
     * 不要存引用 —— 下一次 {@code accept} 会把它改掉。这么设计是为了让虚影渲染每帧
     * 枚举 269 个格子时不产生 269 个 {@code BlockPos} 垃圾。</p>
     */
    @FunctionalInterface
    public interface MemberConsumer {
        void accept(BlockPos.MutableBlockPos pos, Kind kind);
    }

    /**
     * 枚举整座结构的全部实体格（269 个），顺序是 核心 → 基座 → 逐层 方塔+柱子 → 底盘。
     *
     * <p>校验和虚影渲染共用这一份枚举，避免两处各写一遍坐标循环然后慢慢走偏。</p>
     */
    public static void forEachMember(BlockPos core, MemberConsumer consumer) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int cx = core.getX();
        int cy = core.getY();
        int cz = core.getZ();

        // cy 层：核心 + 12 座基座
        consumer.accept(m.set(cx, cy, cz), Kind.CORE);
        for (int i = 0; i < PILLAR_COUNT; i++) {
            consumer.accept(m.set(cx + AltarLayout.offsetX(i), cy, cz + AltarLayout.offsetZ(i)),
                    Kind.PEDESTAL);
        }

        // cy-1 ~ cy-3：方塔逐层放大，柱子贯穿三层
        for (int dy = 1; dy <= TOWER_LAYERS; dy++) {
            int y = cy - dy;
            int half = dy;   // dy=1 → 3×3，dy=3 → 7×7
            for (int dx = -half; dx <= half; dx++) {
                for (int dz = -half; dz <= half; dz++) {
                    consumer.accept(m.set(cx + dx, y, cz + dz), Kind.TOWER);
                }
            }
            for (int i = 0; i < PILLAR_COUNT; i++) {
                consumer.accept(m.set(cx + AltarLayout.offsetX(i), y, cz + AltarLayout.offsetZ(i)),
                        Kind.PILLAR);
            }
        }

        // cy-4：底盘像素圆
        int discY = cy - DISC_DEPTH;
        int r = (int) Math.ceil(DISC_RADIUS);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > DISC_RADIUS_SQ) {
                    continue;
                }
                consumer.accept(m.set(cx + dx, discY, cz + dz), Kind.DISC);
            }
        }
    }

    /**
     * 这一格「应该放什么方块」。
     *
     * <p>石材位置统一返回錾制石英块 —— 虚影只需要告诉玩家「这里要一块石材」，
     * 具体用石英、黑曜石还是錾制石英由玩家挑。</p>
     */
    public static BlockState wantedState(Kind kind) {
        return switch (kind) {
            case CORE -> XlBlocks.ALTAR.get().defaultBlockState();
            case PEDESTAL -> XlBlocks.PEDESTAL.get().defaultBlockState();
            case PILLAR, TOWER, DISC -> Blocks.SMOOTH_QUARTZ.defaultBlockState();
        };
    }

    /**
     * 这一格现在是否<b>已经摆对</b>。
     *
     * <p>石材位用 {@link #isStructureMaterial} 宽判，其余按方块类型精确判。</p>
     */
    public static boolean matches(BlockState actual, Kind kind) {
        if (kind == Kind.PILLAR || kind == Kind.TOWER || kind == Kind.DISC) {
            return isStructureMaterial(actual, kind);
        }
        return actual.is(wantedState(kind).getBlock());
    }

    /**
     * 逐格校验整座结构。
     *
     * <p>顺序按「离玩家最近 → 最远」排：核心 → 基座 → 柱子 → 方塔 → 底盘。前两格最常出问题，
     * 先判它们报错最直接；底盘是 137 格的开销，放最后。</p>
     *
     * <p>只在服务端调用（{@link Level#hasChunkAt} 在客户端也存在，但结构判定没有客户端用途）。</p>
     */
    public static Result validate(Level level, BlockPos core) {
        // ① 核心方块本身
        if (!level.getBlockState(core).is(XlBlocks.ALTAR.get())) {
            return new Result(Status.CORE_WRONG, core, -1);
        }

        // ② 12 座基座：与核心同层，位置与 AltarLayout（基座摆放 / JEI 摆位图）同源
        for (int i = 0; i < PILLAR_COUNT; i++) {
            BlockPos p = AltarLayout.at(core, i);
            Result fail = checkLoaded(level, p, Status.PEDESTAL_MISSING, i);
            if (fail != null) {
                return fail;
            }
            if (!level.getBlockState(p).is(XlBlocks.PEDESTAL.get())) {
                return new Result(Status.PEDESTAL_MISSING, p, i);
            }
        }

        // ③ 12 根柱子：cy-1 ~ cy-3
        for (int i = 0; i < PILLAR_COUNT; i++) {
            int dx = AltarLayout.offsetX(i);
            int dz = AltarLayout.offsetZ(i);
            for (int dy = 1; dy <= PILLAR_HEIGHT; dy++) {
                BlockPos p = core.offset(dx, -dy, dz);
                Result fail = checkLoaded(level, p, Status.PILLAR_MISSING, i);
                if (fail != null) {
                    return fail;
                }
                if (!isStructureMaterial(level.getBlockState(p), Kind.PILLAR)) {
                    return new Result(Status.PILLAR_MISSING, p, i);
                }
            }
        }

        // ④ 方塔三层：cy-1 是 3×3，cy-2 是 5×5，cy-3 是 7×7
        for (int layer = 1; layer <= TOWER_LAYERS; layer++) {
            int y = core.getY() - layer;
            int half = layer;   // layer=1 → 3×3，layer=3 → 7×7
            for (int dx = -half; dx <= half; dx++) {
                for (int dz = -half; dz <= half; dz++) {
                    BlockPos p = new BlockPos(core.getX() + dx, y, core.getZ() + dz);
                    Result fail = checkLoaded(level, p, Status.TOWER_MISSING, layer);
                    if (fail != null) {
                        return fail;
                    }
                    if (!isStructureMaterial(level.getBlockState(p), Kind.TOWER)) {
                        return new Result(Status.TOWER_MISSING, p, layer);
                    }
                }
            }
        }

        // ⑤ 底盘：cy-4 的像素圆，半径 6.5 格
        int discY = core.getY() - DISC_DEPTH;
        int r = (int) Math.ceil(DISC_RADIUS);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > DISC_RADIUS_SQ) {
                    continue;   // 圆外，不属于结构
                }
                BlockPos p = new BlockPos(core.getX() + dx, discY, core.getZ() + dz);
                Result fail = checkLoaded(level, p, Status.DISC_MISSING, -1);
                if (fail != null) {
                    return fail;
                }
                if (!isStructureMaterial(level.getBlockState(p), Kind.DISC)) {
                    return new Result(Status.DISC_MISSING, p, -1);
                }
            }
        }

        // ⑥ 其余格子必须是空气
        //
        // 成型后模型会把整座结构覆盖成一体，任何多出来的方块都会从模型里穿出来。
        // 检查范围是 cy-3 ~ cy 四层的 13×13 方框：实体格之外一律要求空气。
        // cy-4 底盘层不查 —— 圆外那四个角不属于结构，玩家爱放什么放什么。
        for (int dy = -TOWER_LAYERS; dy <= 0; dy++) {
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -6; dz <= 6; dz++) {
                    if (isOccupied(dx, dy, dz)) {
                        continue;   // 实体格上面的 ②③④ 已经校验过方块本身
                    }
                    BlockPos p = core.offset(dx, dy, dz);
                    Result fail = checkLoaded(level, p, Status.BLOCKED, -1);
                    if (fail != null) {
                        return fail;
                    }
                    if (!level.getBlockState(p).isAir()) {
                        return new Result(Status.BLOCKED, p, -1);
                    }
                }
            }
        }

        return Result.OK;
    }

    /**
     * 相对核心的 {@code (dx, dy, dz)} 是否是结构的<b>实体格</b>。
     *
     * <p>{@code dy} 用负号表示往下：{@code -1} 是方塔 3×3 那层，{@code -3} 是 7×7 那层，
     * {@code 0} 是基座与核心那层。柱子在这三层里各自都是一个整格，所以每层都要判。</p>
     */
    private static boolean isOccupied(int dx, int dy, int dz) {
        if (dy == 0) {
            return (dx == 0 && dz == 0) || AltarLayout.indexOfOffset(dx, dz) >= 0;
        }
        int half = -dy;   // dy=-1 → 3×3，dy=-2 → 5×5，dy=-3 → 7×7
        if (Math.abs(dx) <= half && Math.abs(dz) <= half) {
            return true;   // 方塔
        }
        return AltarLayout.indexOfOffset(dx, dz) >= 0;   // 柱子
    }

    /**
     * 区块未加载就返回一个 {@link Status#UNLOADED}，否则返回 null 让调用方继续判。
     *
     * <p>抽出来是因为五段校验都要先过这一关，抄五遍容易漏掉某一处 —— 漏了就会在玩家走远时
     * 把祭坛误解散。</p>
     */
    @Nullable
    private static Result checkLoaded(Level level, BlockPos pos, Status missing, int index) {
        if (!level.hasChunkAt(pos)) {
            return new Result(Status.UNLOADED, pos, index);
        }
        return null;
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
            case PEDESTAL_MISSING -> Component.translatable(
                    "message.xlvergilbaubles.altar.form.need_pedestal",
                    result.index() + 1, coords(result.pos()));
            case PILLAR_MISSING -> Component.translatable(
                    "message.xlvergilbaubles.altar.form.need_pillar",
                    result.index() + 1, coords(result.pos()));
            case TOWER_MISSING -> Component.translatable(
                    "message.xlvergilbaubles.altar.form.need_tower",
                    result.index(), coords(result.pos()));
            case DISC_MISSING -> Component.translatable(
                    "message.xlvergilbaubles.altar.form.need_disc", coords(result.pos()));
            case BLOCKED -> Component.translatable(
                    "message.xlvergilbaubles.altar.form.blocked", coords(result.pos()));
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
