package com.xlxyvergil.xlvergilbaubles.altar.multiblock;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 祭坛多方块实现：用 {@link StructureTemplate}（{@code altar.nbt}）比对并发放结构。
 * 模板原点在西北下角，核心方块导出在 {@code (-6,0,-6)}。
 */
public class AltarMultiBlock implements IMultiBlock {

    /** 模板路径：data/xlvergilbaubles/structure/altar.nbt（目录是单数）。 */
    public static final ResourceLocation TEMPLATE =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "altar");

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
        // 渲染宿主是「祭坛方块正下方一格」：模型原点在底部中心，挂在祭坛方块本身会整座穿出地面。
        // 先把 269 格世界坐标（跳过空气格）算好，一次性存进每个 BE。
        BlockPos renderHost = core.below();
        List<BlockPos> allPositions = new ArrayList<>();
        for (StructureTemplate.StructureBlockInfo info : paletteOf(template)) {
            if (info.state().isAir()) {
                continue;
            }
            allPositions.add(worldPos(core, info.pos()));
        }
        List<BlockPos> posList = List.copyOf(allPositions);

        for (StructureTemplate.StructureBlockInfo info : paletteOf(template)) {
            if (info.state().isAir()) {
                continue;
            }
            BlockPos pos = worldPos(core, info.pos());
            // 先读原方块：setup 要靠它记住拆除时还原成什么
            BlockState stored = level.getBlockState(pos);
            // 两种「核心」必须分开：coreSlot 是玩家点得到的祭坛方块（放核心物/开仪式/取成品），
            // isRenderHost 是模型渲染宿主兼仪式状态（timer/charge）持有者。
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
        level.playSound(null, core, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2.5F, 0.9F);
        placeLight(level, core);
    }

    /**
     * 在祭坛方块正上方一格放光源。
     *
     * <p>用独立的 {@code minecraft:light} 而非给占位方块加 {@code lightLevel}：后者会让每一格都当
     * 发光方块，拆除后光照也迟迟不刷新。只有这一格是光源，整座结构的亮度由它铺下来。</p>
     *
     * <p>目标格不是空气就跳过 —— 玩家可能已经在那儿放了东西，不能覆盖。</p>
     */
    public static void placeLight(Level level, BlockPos core) {
        BlockPos lightPos = core.above();
        if (!level.getBlockState(lightPos).isAir()) {
            return;
        }
        level.setBlock(lightPos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15),
                Block.UPDATE_ALL);
    }

    /** 移除 {@link #placeLight} 放下的光源；只清我们自己放的。 */
    public static void removeLight(Level level, BlockPos core) {
        BlockPos lightPos = core.above();
        if (level.getBlockState(lightPos).is(Blocks.LIGHT)) {
            level.setBlock(lightPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /**
     * 模板坐标 → 世界坐标：altar 方块在模板 {@code (6,4,6)}，渲染宿主是它下方 {@code (6,3,6)}，
     * 因此模板原点要落到 {@code core - (6,3,6)}。
     */
    private static BlockPos worldPos(BlockPos core, BlockPos templatePos) {
        return core.below().offset(templatePos).offset(-6, -3, -6);
    }

    /** 读模板第一个 palette 的方块列表 —— palettes 已由 Access Transformer 开放为 public。 */
    private static List<StructureTemplate.StructureBlockInfo> paletteOf(StructureTemplate template) {
        return template.palettes.isEmpty() ? List.of() : template.palettes.get(0).blocks();
    }
}
