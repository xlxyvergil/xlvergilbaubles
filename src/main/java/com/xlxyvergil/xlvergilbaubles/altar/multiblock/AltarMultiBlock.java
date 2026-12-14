package com.xlxyvergil.xlvergilbaubles.altar.multiblock;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 祭坛多方块实现：用 {@link StructureTemplate}（{@code altar.nbt}）比对并发放结构。
 * 结构中心对称，只需一份模板；模板原点在西北下角，核心方块导出在 {@code (-6,0,-6)}。
 *
 * <p>模板放出来之前先自检（{@link #validatedMembers}）：空 palette / 空方块列表 / 尺寸不是 13x5x13 /
 * 核心方块不唯一或不在 (6,4,6) / 缺渲染宿主格 / 缺任一基座，都会被拒绝成型并打一条 warn 日志。</p>
 */
public class AltarMultiBlock implements IMultiBlock {

    /** 模板路径：data/xlvergilbaubles/structures/altar.nbt */
    public static final ResourceLocation TEMPLATE =
            new ResourceLocation(Xlvergilbaubles.MODID, "altar");

    /** 模板里 altar 方块的位置（结构自检用）；渲染宿主是它正下方一格 (6,3,6)。 */
    private static final int TEMPLATE_CORE_X = 6;
    private static final int TEMPLATE_CORE_Y = 4;
    private static final int TEMPLATE_CORE_Z = 6;

    /** 模板尺寸（X × Y × Z）：整座结构固定 13×5×13。 */
    private static final int TEMPLATE_SIZE_X = 13;
    private static final int TEMPLATE_SIZE_Y = 5;
    private static final int TEMPLATE_SIZE_Z = 13;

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
        List<StructureTemplate.StructureBlockInfo> members = validatedMembers(optional.get());
        if (members == null) {
            return false;
        }
        for (StructureTemplate.StructureBlockInfo info : members) {
            BlockPos pos = worldPos(core, info.pos());
            // 区块没加载时不能调 getBlockState（服务端会强制加载区块）：这次判定直接失败，玩家可重试
            if (!level.hasChunkAt(pos)) {
                return false;
            }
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
            Xlvergilbaubles.LOGGER.warn("[altar] 缺少结构模板 {}，请先用结构方块导出", TEMPLATE);
            return;
        }
        // 模板不合格（空 palette / 尺寸错 / 缺核心或基座 …）直接放弃，不放音效、不发光
        List<StructureTemplate.StructureBlockInfo> members = validatedMembers(optional.get());
        if (members == null) {
            return;
        }
        // 渲染宿主是「祭坛方块正下方一格」：模型原点在底部中心，挂在祭坛方块本身会整座穿出地面。
        // 先把全部非空气格（members 已过滤空气格）的世界坐标算好，一次性存进每个 BE。
        BlockPos renderHost = core.below();
        List<BlockPos> allPositions = new ArrayList<>(members.size());
        for (StructureTemplate.StructureBlockInfo info : members) {
            allPositions.add(worldPos(core, info.pos()));
        }
        List<BlockPos> posList = List.copyOf(allPositions);

        for (StructureTemplate.StructureBlockInfo info : members) {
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

    /**
     * 模板坐标 → 世界坐标：altar 方块在模板 {@code (6,4,6)}，渲染宿主是它下方 {@code (6,3,6)}，
     * 因此模板原点要落到 {@code core - (6,3,6)}。
     */
    private static BlockPos worldPos(BlockPos core, BlockPos templatePos) {
        return core.below().offset(templatePos)
                .offset(-TEMPLATE_CORE_X, -(TEMPLATE_CORE_Y - 1), -TEMPLATE_CORE_Z);
    }

    /**
     * 读模板第一个 palette 的方块列表，并做一次结构自检（palettes 已由 Access Transformer 开放为 public）。
     *
     * <p>合格才返回非空气方块列表（保持模板顺序）；任何一项不合格都打一条 warn 日志并返回
     * {@code null} —— 调用方必须把 {@code null} 当成「不成型」，不能当成「空模板所以全匹配」。</p>
     */
    @Nullable
    private static List<StructureTemplate.StructureBlockInfo> validatedMembers(StructureTemplate template) {
        if (template.palettes.isEmpty()) {
            Xlvergilbaubles.LOGGER.warn("[altar] 结构模板 {} 没有 palette，拒绝成型", TEMPLATE);
            return null;
        }
        List<StructureTemplate.StructureBlockInfo> raw = template.palettes.get(0).blocks();
        List<StructureTemplate.StructureBlockInfo> members = new ArrayList<>(raw.size());
        Map<BlockPos, BlockState> stateByPos = new HashMap<>(raw.size());
        for (StructureTemplate.StructureBlockInfo info : raw) {
            if (info.state().isAir()) {
                continue;
            }
            members.add(info);
            stateByPos.put(info.pos(), info.state());
        }
        if (members.isEmpty()) {
            Xlvergilbaubles.LOGGER.warn("[altar] 结构模板 {} 没有任何方块，拒绝成型", TEMPLATE);
            return null;
        }
        // 尺寸：整座结构固定 13×5×13，模板被改错就直接拒绝
        Vec3i size = template.getSize();
        if (size.getX() != TEMPLATE_SIZE_X || size.getY() != TEMPLATE_SIZE_Y || size.getZ() != TEMPLATE_SIZE_Z) {
            Xlvergilbaubles.LOGGER.warn("[altar] 结构模板 {} 尺寸不是 {}x{}x{}（实际 {}x{}x{}）",
                    TEMPLATE, TEMPLATE_SIZE_X, TEMPLATE_SIZE_Y, TEMPLATE_SIZE_Z,
                    size.getX(), size.getY(), size.getZ());
            return null;
        }
        // 核心：模板里必须恰好有一个祭坛方块，且落在 (6,4,6)
        BlockPos coreTemplatePos = new BlockPos(TEMPLATE_CORE_X, TEMPLATE_CORE_Y, TEMPLATE_CORE_Z);
        int coreCount = 0;
        boolean coreAtExpected = false;
        for (StructureTemplate.StructureBlockInfo info : members) {
            if (!info.state().is(XlBlocks.ALTAR.get())) {
                continue;
            }
            coreCount++;
            if (info.pos().equals(coreTemplatePos)) {
                coreAtExpected = true;
            }
        }
        if (coreCount != 1 || !coreAtExpected) {
            Xlvergilbaubles.LOGGER.warn("[altar] 结构模板 {} 的祭坛核心应恰好 1 个且位于 ({},{},{})，实际 {} 个{}",
                    TEMPLATE, TEMPLATE_CORE_X, TEMPLATE_CORE_Y, TEMPLATE_CORE_Z, coreCount,
                    coreAtExpected ? "" : "且位置不符");
            return null;
        }
        // 渲染宿主格：核心正下方那一格必须存在（非空气，members 已滤过空气）
        BlockPos hostTemplatePos = new BlockPos(TEMPLATE_CORE_X, TEMPLATE_CORE_Y - 1, TEMPLATE_CORE_Z);
        if (!stateByPos.containsKey(hostTemplatePos)) {
            Xlvergilbaubles.LOGGER.warn("[altar] 结构模板 {} 缺少渲染宿主格 ({},{},{})，拒绝成型",
                    TEMPLATE, TEMPLATE_CORE_X, TEMPLATE_CORE_Y - 1, TEMPLATE_CORE_Z);
            return null;
        }
        // 12 个基座：模板坐标 = 核心 + AltarLayout 偏移表，必须是基座方块
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            BlockPos pedestalPos = new BlockPos(
                    TEMPLATE_CORE_X + AltarLayout.offsetX(i),
                    TEMPLATE_CORE_Y,
                    TEMPLATE_CORE_Z + AltarLayout.offsetZ(i));
            BlockState pedestalState = stateByPos.get(pedestalPos);
            if (pedestalState == null || !pedestalState.is(XlBlocks.PEDESTAL.get())) {
                Xlvergilbaubles.LOGGER.warn("[altar] 结构模板 {} 缺少第 {} 个基座（模板坐标 {},{},{}），拒绝成型",
                        TEMPLATE, i, pedestalPos.getX(), pedestalPos.getY(), pedestalPos.getZ());
                return null;
            }
        }
        return List.copyOf(members);
    }
}
