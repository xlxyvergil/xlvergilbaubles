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
 * 祭坛多方块实现：用 {@link StructureTemplate}（{@code altar.nbt}）比对并发放结构。
 * 结构中心对称，只需一份模板；模板原点在西北下角，核心方块导出在 {@code (-6,0,-6)}。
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
        // 渲染宿主是「祭坛方块正下方一格」：模型原点在底部中心，挂在祭坛方块本身会整座穿出地面。
        // 先把 269 格世界坐标（跳过空气格）算好，一次性存进每个 BE。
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
        level.playSound(null, core, net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE,
                net.minecraft.sounds.SoundSource.BLOCKS, 2.5F, 0.9F);
        placeLight(level, core);
    }

    /**
     * 在祭坛方块正上方一格放光源。
     *
     * <p>用独立的 {@code minecraft:light} 而非给 269 格占位方块加 {@code lightLevel}：
     * 后者会让每一格都当发光方块渲染，且拆除后光照迟迟不刷新。只有那一格是光源，
     * 整座结构的亮度由它铺下来。</p>
     *
     * <p>目标格不是空气就跳过 —— 玩家可能已经在那儿放了东西，不能覆盖。</p>
     */
    public static void placeLight(Level level, BlockPos core) {
        BlockPos lightPos = core.above();
        if (!level.getBlockState(lightPos).isAir()) {
            return;
        }
        level.setBlock(lightPos,
                net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 15),
                Block.UPDATE_ALL);
    }

    /** 移除 {@link #placeLight} 放下的光源；只清我们自己放的，别动玩家手里的发光方块。 */
    public static void removeLight(Level level, BlockPos core) {
        BlockPos lightPos = core.above();
        if (level.getBlockState(lightPos).is(net.minecraft.world.level.block.Blocks.LIGHT)) {
            level.setBlock(lightPos,
                    net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL);
        }
    }

    @SuppressWarnings("unchecked")
    /**
     * 模板坐标 → 世界坐标：altar 方块在模板 {@code (6,4,6)}，渲染宿主是它下方 {@code (6,3,6)}，
     * 因此模板原点要落到 {@code core - (6,3,6)}。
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
