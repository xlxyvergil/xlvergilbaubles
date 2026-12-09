package com.xlxyvergil.xlvergilbaubles.altar.multiblock;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.Optional;

/**
 * 祭坛的多方块实现 —— 对照女仆 {@code MultiBlockAltar}，改用 {@link StructureTemplate}（.nbt）。
 *
 * <p>与女仆的唯一差别：女仆有 4 个朝向模板（altar_north/south/east/west），
 * 而祭坛结构中心对称，只需要一个 {@code altar.nbt}。</p>
 *
 * <p>模板文件的坐标原点在模板的西北下角；发放时用 {@code core.offset(info.pos())} 就位，
 * 所以导出模板时要让核心方块落在 {@code (-6, 0, -6)}（13×13 底盘的中心）。</p>
 */
public class AltarMultiBlock implements IMultiBlock {

    /** 模板路径：data/xlvergilbaubles/structures/altar.nbt */
    public static final ResourceLocation TEMPLATE =
            new ResourceLocation(Xlvergilbaubles.MODID, "altar");

    @Override
    public boolean isCoreBlock(BlockState state) {
        return state.is(XlBlocks.ALTAR.get());
    }

    @Override
    public boolean isMatch(Level level, BlockPos core) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        Optional<StructureTemplate> optional = server.getStructureManager().get(TEMPLATE);
        if (optional.isEmpty()) {
            Xlvergilbaubles.LOGGER.warn("[altar] 缺少结构模板 {}，请先用结构方块导出", TEMPLATE);
            return false;
        }
        StructureTemplate template = optional.get();
        for (StructureTemplate.StructureBlockInfo info : paletteOf(template)) {
            BlockPos pos = worldPos(core, info.pos());
            if (!level.getBlockState(pos).equals(info.state())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void build(ServerLevel level, BlockPos core) {
        Optional<StructureTemplate> optional = level.getStructureManager().get(TEMPLATE);
        if (optional.isEmpty()) {
            return;
        }
        StructureTemplate template = optional.get();
        // 渲染宿主（核心格）是「祭坛方块正下方一格」——模型原点在模型底部的中心，
        // 挂在祭坛方块本身会让整座模型向上穿出地面。女仆同理：核心格是鸟居上某块羊毛，
        // 不是结构中心。
        // 先把 269 格世界坐标全部算好（跳过空气格），照女仆 PosListData 的做法一次性存进每个 BE。
        BlockPos renderHost = core.below();
        java.util.List<BlockPos> allPositions = new java.util.ArrayList<>();
        for (StructureTemplate.StructureBlockInfo info : paletteOf(template)) {
            if (info.state().isAir()) {
                continue;
            }
            allPositions.add(worldPos(core, info.pos()));
        }
        java.util.List<BlockPos> posList = java.util.List.copyOf(allPositions);

        for (StructureTemplate.StructureBlockInfo info : paletteOf(template)) {
            if (info.state().isAir()) {
                continue;
            }
            BlockPos pos = worldPos(core, info.pos());
            // 先读原方块：setup 要靠它记住拆除时还原成什么
            BlockState stored = level.getBlockState(pos);
            // 两种「核心」必须分开 —— 之前合成一个 isCore 用，导致玩家只能对着一块
            // 埋在祭坛方块下面的隐形方块操作：
            //   coreSlot      ：玩家点得到的那格祭坛方块，放核心物 / 开仪式 / 取成品
            //   isRenderHost  ：整座 Bedrock 模型的渲染宿主 + 仪式状态（timer/charge）的持有者
            boolean coreSlot = pos.equals(core);
            boolean isRenderHost = pos.equals(renderHost);
            boolean canPlace = coreSlot || stored.is(XlBlocks.PEDESTAL.get());
            level.setBlock(pos, XlBlocks.ALTAR_STRUCTURE.get().defaultBlockState(), Block.UPDATE_ALL);
            if (level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) {
                be.setup(stored, canPlace, isRenderHost);
                be.setHostPos(renderHost);
                be.setPosList(posList);
                if (isRenderHost) {
                    be.setFormed(true);
                    be.setChanged();
                    be.syncToClients();
                }
            }
        }
        level.playSound(null, core, net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE,
                net.minecraft.sounds.SoundSource.BLOCKS, 2.5F, 0.9F);
    }

    /** 读模板第一个 palette 的方块列表（palettes 字段在 1.20.1 是 private，用反射拿）。 */
    @SuppressWarnings("unchecked")
    /**
     * 模板坐标 → 世界坐标。
     *
     * <p>导出的 altar.nbt 是 13×5×13，altar 方块在模板 {@code (6, 4, 6)}（顶部中心），
     * 它下方那格 {@code (6, 3, 6)} 是渲染宿主。调用方传进来的 {@code core} 就是那个渲染宿主位置，
     * 所以模板原点 {@code (0,0,0)} 要落到 {@code core - (6,3,6)}。</p>
     */
    private static BlockPos worldPos(BlockPos core, BlockPos templatePos) {
        // core 是玩家点中的 altar 方块；模板里 altar 在 (6,4,6)，渲染宿主是它下方 (6,3,6)。
        return core.below().offset(templatePos).offset(-6, -3, -6);
    }
    /** 读模板第一个 palette 的方块列表 —— palettes 已由 Access Transformer 开放为 public。 */
    private static java.util.List<StructureTemplate.StructureBlockInfo> paletteOf(StructureTemplate template) {
        return template.palettes.isEmpty() ? java.util.List.of() : template.palettes.get(0).blocks();
    }
}
