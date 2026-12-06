package com.xlxyvergil.xlvergilbaubles.altar;

import net.minecraft.core.BlockPos;

/**
 * 祭坛的 12 个基座位置。
 *
 * <p>为什么用硬编码表而不是 {@code sin/cos} 算：半径 5.13 取整后，(3,4) 与 (4,3)
 * 的实际格点距离只有 1.41 格，两个基座会贴在一起。这里改用标准的「半径 6 十二点圆」，
 * 相邻间距最小 2.83 格，每个基座周围都留得下人。</p>
 *
 * <p>顺序与法阵符文的钟位一致：索引 0 在正南（+Z），每 +1 顺时针 30°。
 * 渲染层的符文环半径 5.13 略小于基座环 6.0，视觉上基座正好落在符文外侧一点点。</p>
 */
public final class AltarLayout {

    /** 基座数量，等于法阵符文数量。 */
    public static final int SLOT_COUNT = 12;

    /**
     * 基座相对祭坛的高度差（格）。
     *
     * <p>祭坛坐在满级信标顶上：信标金字塔 4 层 + 信标方块本身 = 5 格，
     * 基座站在金字塔外围的<b>地面</b>上，所以基座比祭坛低 4 格
     * （祭坛在 y+1，基座在 y-4，中间隔 4 层塔身）。</p>
     */
    public static final int PEDESTAL_Y_OFFSET = -4;

    /**
     * 相对祭坛方块的水平偏移，<b>从正北方开始顺时针</b>排列。
     *
     * <p>索引 0 = 正北（{@code -Z}），1 = 东北，3 = 正东，6 = 正南，9 = 正西 —— 和钟面读数一致。
     * 玩家站在祭坛上朝北看，右手边第一个基座就是 0 号。</p>
     *
     * <p>这套顺序是<b>唯一真相</b>：基座摆放、JEI 摆位图、法阵符文的点亮位置全部读它，
     * 三处必须一致，否则玩家照着 JEI 摆完会发现符文在别的地方亮。</p>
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

    /** 第 {@code index} 个基座的世界坐标（比祭坛低 {@link #PEDESTAL_Y_OFFSET} 格）。 */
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
}
