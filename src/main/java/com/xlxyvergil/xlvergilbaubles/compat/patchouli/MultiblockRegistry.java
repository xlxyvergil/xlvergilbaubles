package com.xlxyvergil.xlvergilbaubles.compat.patchouli;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPattern;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import vazkii.patchouli.api.IMultiblock;
import vazkii.patchouli.api.IStateMatcher;
import vazkii.patchouli.api.PatchouliAPI;

/**
 * 把祭坛多方块结构注册成 Patchouli 的 multiblock，供手册里的
 * {@code patchouli:multiblock} 页面做结构图解和世界内半透明可视化。
 *
 * <p>坐标取向与 {@code AltarPattern} 一致：第 0 层是底盘（cy-4），第 4 层是基座与核心（cy）。
 * 网格是 13×13 —— 和真实结构的水平尺寸逐格对齐，所以手册里看到的形状就是玩家要搭的形状。</p>
 *
 * <h3>字符含义</h3>
 * <ul>
 *   <li>{@code S} 石材：平滑石英块（{@code smooth_quartz}）——与
 *       {@code AltarPattern#isStructureMaterial} 的结构校验、手册文字条目三者一致</li>
 *   <li>{@code P} 基座</li>
 *   <li>{@code 0} 核心祭坛 —— Patchouli 约定用字符 '0' 标记结构中心，缺了会抛 "A structure can't have no center"</li>
 *   <li>{@code _} 不校验（ANY，台子与柱子用这个）；{@code 空格} 必须是空气（AIR，基座层空隙用这个）</li>
 * </ul>
 */
public final class MultiblockRegistry {

    private static final ResourceLocation ID =
            new ResourceLocation(Xlvergilbaubles.MODID, "altar");

    /** 5 层 × 13×13，自上而下与 AltarPattern 的 forEachMember 同序。 */
    /**
    /**

     * 虚影模板 —— 5 层 × 13×13，静态写死（与女仆的做法一致）。

     *

     * <p>字符：{@code S}=雕纹石英块、{@code O}=黑曜石、{@code P}=基座、{@code 0}=核心、空格=空气。</p>

     *

     * <p>层序：第 0 层是最下面的底盘（cy-4），第 4 层是基座与核心（cy）。

     * 生成时按 {@code AltarPattern#forEachMember} 的规则逐格算出，之后不再变化。</p>

     */

    private static final String[][] TEMPLATE = new String[][]{

            // 底盘（cy-4，像素圆）

            {

                    "    SSSSS    ",

                    "  SSSSSSSSS  ",

                    " SSSSSSSSSSS ",

                    " SSSSSSSSSSS ",

                    "SSSSSSSSSSSSS",

                    "SSSSSSSSSSSSS",

                    "SSSSSSSSSSSSS",

                    "SSSSSSSSSSSSS",

                    "SSSSSSSSSSSSS",

                    " SSSSSSSSSSS ",

                    " SSSSSSSSSSS ",

                    "  SSSSSSSSS  ",

                    "    SSSSS    ",

            },

            // 方塔 7×7 + 柱子（cy-3）

            {

                    "      O      ",

                    "   O     O   ",

                    "             ",

                    " O SSSSSSS O ",

                    "   SSSSSSS   ",

                    "   SSSSSSS   ",

                    "O  SSSSSSS  O",

                    "   SSSSSSS   ",

                    "   SSSSSSS   ",

                    " O SSSSSSS O ",

                    "             ",

                    "   O     O   ",

                    "      O      ",

            },

            // 方塔 5×5 + 柱子（cy-2）

            {

                    "      O      ",

                    "   O     O   ",

                    "             ",

                    " O         O ",

                    "    SSSSS    ",

                    "    SSSSS    ",

                    "O   SSSSS   O",

                    "    SSSSS    ",

                    "    SSSSS    ",

                    " O         O ",

                    "             ",

                    "   O     O   ",

                    "      O      ",

            },

            // 方塔 3×3 + 柱子（cy-1）

            {

                    "      O      ",

                    "   O     O   ",

                    "             ",

                    " O         O ",

                    "             ",

                    "     SSS     ",

                    "O    SSS    O",

                    "     SSS     ",

                    "             ",

                    " O         O ",

                    "             ",

                    "   O     O   ",

                    "      O      ",

            },

            // 基座 12 + 核心（cy）

            {

                    "      P      ",

                    "   P     P   ",

                    "             ",

                    " P         P ",

                    "             ",

                    "             ",

                    "P     0     P",

                    "             ",

                    "             ",

                    " P         P ",

                    "             ",

                    "   P     P   ",

                    "      P      ",

            },

    };

    private MultiblockRegistry() {
    }

    public static void init() {
        PatchouliAPI.IPatchouliAPI api = PatchouliAPI.get();
        // 手册按「唯一合法材质」显示：台阶用雕纹石英块、柱子用黑曜石。
        // 与 AltarPattern#isStructureMaterial 的真实校验 1:1：结构只认雕纹石英块 + 黑曜石，
        // 手册里的预览就是玩家要照着搭的方块，不能画成普通石英块。
        IStateMatcher quartz = api.looseBlockMatcher(net.minecraft.world.level.block.Blocks.SMOOTH_QUARTZ);
        IStateMatcher obsidian = api.looseBlockMatcher(net.minecraft.world.level.block.Blocks.OBSIDIAN);
        IStateMatcher pedestal = api.looseBlockMatcher(XlBlocks.PEDESTAL.get());
        IStateMatcher core = api.looseBlockMatcher(XlBlocks.ALTAR.get());
        // Patchouli 的模板第 0 层是**最顶层**，而 TEMPLATE 是按 y 从下往上写的
        // （第 0 层是底盘）。这里整体翻转，否则手册里看到的结构会上下颠倒。
        String[][] flipped = new String[TEMPLATE.length][];
        for (int i = 0; i < TEMPLATE.length; i++) {
            flipped[i] = TEMPLATE[TEMPLATE.length - 1 - i];
        }
        IMultiblock mb = api.makeMultiblock(flipped,
                'S', quartz,
                'O', obsidian,
                'P', pedestal,
                '0', core);
        // 让「底盘」而不是「核心祭坛」落在右键点到的那个方块上。
        //
        // Patchouli 的锚点公式（DenseMultiblock#build / #simulate）：
        //     offY    = sizeY - yCenter - 1        // yCenter = 中心字符 '0' 所在的模板层
        //     disp.y  = -viewOffY + 1              // forView 分支
        //     origin.y= anchor.y + disp.y
        // 我们的 '0' 标在翻转后的第 0 层（核心层），所以 offY = 5-0-1 = 4，
        // origin.y 就落在 anchor.y-3，底盘自然偏上、核心正好压在点击位置上。
        //
        // offset() 会同步改写 offY 和 viewOffY，把 offY 归零（-4 = -(sizeY-1)）后
        //     disp.y = -0 + 1 = +1  →  origin.y = anchor.y + 1
        // 底盘正好压在点击方块的上面一格，核心在它上方 4 格。
        mb.offset(0, -(mb.getSize().getY() - 1), 0);
        api.registerMultiblock(ID, mb);
    }
}
