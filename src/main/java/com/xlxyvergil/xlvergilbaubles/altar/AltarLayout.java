package com.xlxyvergil.xlvergilbaubles.altar;

import net.minecraft.core.BlockPos;

/**
 * 祭坛的 12 个基座位置。
 *
 * <p>为什么用硬编码表而不是 {@code sin/cos} 算：半径 5.13 取整后，(3,4) 与 (4,3) 的
 * 实际格点距离只有 1.41 格，两个基座会贴在一起。改用「半径 6 十二点圆」后相邻间距最小
 * 2.83 格，每个基座周围都留得下人。</p>
 *
 * <p>索引 0 在正北（{@code -Z}），每 +1 顺时针 30°。v1.0.6 起法阵放大到直径 32 格
 * （符文环半径 ≈10.95），基座环 6.0 整个落在法阵投影之内 —— 法阵是罩住祭坛的天幕。</p>
 */
public final class AltarLayout {

    /** 基座数量，等于法阵符文数量。 */
    public static final int SLOT_COUNT = 12;

    /**
     * 基座相对祭坛的高度差（格）。
     *
     * <p>和祭坛同一水平面：基座环围着祭坛，材料从同一高度横向飞进核心，
     * 不像以前那样要从下方四格深的地方爬上来。</p>
     */
    public static final int PEDESTAL_Y_OFFSET = 0;

    /**
     * 相对祭坛方块的水平偏移，从正北（{@code -Z}）开始顺时针，按钟面读数：
     * 0 = 北，3 = 东，6 = 南，9 = 西。
     *
     * <p>基座摆放、JEI 摆位图、符文点亮位置都读这张表，三处必须同源，
     * 否则玩家照 JEI 摆完会发现符文亮在别处。</p>
     */
    private static final int[][] OFFSETS = {
            {0, -6}, {3, -5}, {5, -3}, {6, 0},
            {5, 3}, {3, 5}, {0, 6}, {-3, 5},
            {-5, 3}, {-6, 0}, {-5, -3}, {-3, -5},
    };

    private AltarLayout() {
    }

    public static int offsetX(int index) {
        return OFFSETS[Math.floorMod(index, SLOT_COUNT)][0];
    }

    public static int offsetZ(int index) {
        return OFFSETS[Math.floorMod(index, SLOT_COUNT)][1];
    }

    /** 第 {@code index} 个基座的世界坐标（与祭坛同高，水平偏移 {@link #OFFSETS}）。 */
    public static BlockPos at(BlockPos altar, int index) {
        int i = Math.floorMod(index, SLOT_COUNT);
        return altar.offset(OFFSETS[i][0], PEDESTAL_Y_OFFSET, OFFSETS[i][1]);
    }

    /** 反向查询：某个坐标是第几个基座位；不是基座位返回 -1。 */
    public static int indexOf(BlockPos altar, BlockPos pos) {
        int dx = pos.getX() - altar.getX();
        int dy = pos.getY() - altar.getY();
        int dz = pos.getZ() - altar.getZ();
        if (dy != PEDESTAL_Y_OFFSET) {
            return -1;
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (OFFSETS[i][0] == dx && OFFSETS[i][1] == dz) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 按水平偏移查询基座序号；不是基座位返回 -1。
     *
     * <p>给结构校验用：那边手上只有相对核心的 {@code dx/dz}，没有绝对坐标，
     * 走 {@link #indexOf} 还得先拼一个 BlockPos。</p>
     */
    public static int indexOfOffset(int dx, int dz) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (OFFSETS[i][0] == dx && OFFSETS[i][1] == dz) {
                return i;
            }
        }
        return -1;
    }
}
