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
        BlockPos renderHost = core;
        for (StructureTemplate.StructureBlockInfo info : paletteOf(template)) {
            BlockPos pos = worldPos(core, info.pos());
            // 先读原方块：setup 要靠它记住拆除时还原成什么
            BlockState stored = level.getBlockState(pos);
            boolean isCore = pos.equals(renderHost);
            boolean canPlace = isCore || stored.is(XlBlocks.PEDESTAL.get());
            level.setBlock(pos, XlBlocks.ALTAR_STRUCTURE.get().defaultBlockState(), Block.UPDATE_ALL);
            if (level.getBlockEntity(pos) instanceof AltarStructureBlockEntity be) {
                be.setup(stored, canPlace, isCore);
                be.setHostPos(core);
                if (isCore) {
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
    private static java.util.List<StructureTemplate.StructureBlockInfo> paletteOf(StructureTemplate template) {
        try {
            java.lang.reflect.Field field = StructureTemplate.class.getDeclaredField("f_74482_");
            field.setAccessible(true);
            java.util.List<StructureTemplate.Palette> palettes =
                    (java.util.List<StructureTemplate.Palette>) field.get(template);
            return palettes.isEmpty() ? java.util.List.of() : palettes.get(0).blocks();
        } catch (ReflectiveOperationException e) {
            Xlvergilbaubles.LOGGER.error("[altar] 读取结构模板调色板失败", e);
            return java.util.List.of();
        }
    }
}
