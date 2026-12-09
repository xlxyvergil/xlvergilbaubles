package com.xlxyvergil.xlvergilbaubles.compat.patchouli;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import vazkii.patchouli.api.IMultiblock;
import vazkii.patchouli.api.IStateMatcher;
import vazkii.patchouli.api.PatchouliAPI;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把结构模板（{@code altar.nbt}）转成 Patchouli 多方块，模板是唯一事实来源。
 *
 * <p>从 mod 类路径直接读模板，而不是走服务端模板管理器：客户端没有 ServerLevel，
 * 而多方块必须在客户端也注册一份，手册才画得出结构图。方块种类按出现顺序映射成
 * {@code a..z}，祭坛核心那一格固定用 {@code '0'}。</p>
 */
public final class TemplateMultiblockBuilder {

    /** 结构中心字符：Patchouli 要求有且只有一个，缺了会抛 "A structure can't have no center"。 */
    private static final char CENTER = '0';

    /** 可用字符池（'0' 留给结构中心）。 */
    private static final String GLYPHS = "abcdefghijklmnopqrstuvwxyz";

    private TemplateMultiblockBuilder() {
    }

    /**
     * 读模板并生成多方块；读不到模板、模板无方块或找不到核心方块时返回 {@code null}，由调用方降级。
     *
     * @param templatePath 类路径下的模板，例如 {@code data/xlvergilbaubles/structure/altar.nbt}
     * @param coreBlock    结构中心方块，对应模板里祭坛方块那一格
     */
    public static IMultiblock build(String templatePath, Block coreBlock) {
        CompoundTag tag = readTemplate(templatePath);
        if (tag == null) {
            return null;
        }
        int[] size = readSize(tag);
        if (size == null) {
            Xlvergilbaubles.LOGGER.warn("[patchouli] 模板 {} 的 size 不合法，手册结构预览不可用", templatePath);
            return null;
        }
        List<String> palette = readPalette(tag);
        if (palette.isEmpty()) {
            Xlvergilbaubles.LOGGER.warn("[patchouli] 模板 {} 没有 palette，手册结构预览不可用", templatePath);
            return null;
        }
        String[][][] cells = new String[size[0]][size[1]][size[2]];
        readBlocks(tag, palette, cells);
        return toMultiblock(cells, coreBlock, templatePath);
    }

    /** 逐格转字符矩阵；Patchouli 第 0 层是最顶层，模板的 y 是从下往上，所以要翻转。 */
    private static IMultiblock toMultiblock(String[][][] cells, Block coreBlock, String templatePath) {
        PatchouliAPI.IPatchouliAPI api = PatchouliAPI.get();
        Map<Block, Character> glyphOf = new LinkedHashMap<>();
        Map<Character, IStateMatcher> matchers = new LinkedHashMap<>();
        glyphOf.put(coreBlock, CENTER);
        matchers.put(CENTER, api.looseBlockMatcher(coreBlock));

        Map<String, Block> resolved = new LinkedHashMap<>();
        int sizeX = cells.length;
        int sizeY = cells[0].length;
        int sizeZ = cells[0][0].length;
        String[][] layers = new String[sizeY][];
        boolean centreSeen = false;
        int nextGlyph = 0;

        for (int layer = 0; layer < sizeY; layer++) {
            int y = sizeY - 1 - layer;
            String[] rows = new String[sizeZ];
            for (int z = 0; z < sizeZ; z++) {
                StringBuilder row = new StringBuilder(sizeX);
                for (int x = 0; x < sizeX; x++) {
                    Block block = resolve(cells[x][y][z], resolved);
                    if (block == null) {
                        // 空位给任意匹配：结构校验只认列出来的方块，预览里也不必要求空气。
                        row.append(' ');
                        continue;
                    }
                    Character glyph = glyphOf.get(block);
                    if (glyph == null) {
                        if (nextGlyph >= GLYPHS.length()) {
                            Xlvergilbaubles.LOGGER.warn("[patchouli] 模板 {} 方块种类超过 26 种，手册结构预览不可用",
                                    templatePath);
                            return null;
                        }
                        glyph = Character.valueOf(GLYPHS.charAt(nextGlyph++));
                        glyphOf.put(block, glyph);
                        matchers.put(glyph, api.looseBlockMatcher(block));
                    }
                    if (glyph.charValue() == CENTER) {
                        centreSeen = true;
                    }
                    row.append(glyph.charValue());
                }
                rows[z] = row.toString();
            }
            layers[layer] = rows;
        }

        // 核心方块不在模板里时不能硬注册：Patchouli 会因缺少中心字符直接抛异常。
        if (!centreSeen) {
            Xlvergilbaubles.LOGGER.warn("[patchouli] 模板 {} 里找不到核心方块，手册结构预览不可用", templatePath);
            return null;
        }

        Object[] targets = new Object[matchers.size() * 2 + 2];
        int i = 0;
        for (Map.Entry<Character, IStateMatcher> entry : matchers.entrySet()) {
            targets[i++] = entry.getKey();
            targets[i++] = entry.getValue();
        }
        targets[i++] = ' ';
        targets[i] = api.anyMatcher();

        IMultiblock multiblock = api.makeMultiblock(layers, targets);
        // '0' 在最顶层（核心层），把纵向偏移归零后底盘正好落在点击方块上。
        multiblock.offset(0, -(multiblock.getSize().getY() - 1), 0);
        return multiblock;
    }

    /** 方块名 → Block，带一次缓存；名字解析不出来或就是空气都按空位处理。 */
    private static Block resolve(String name, Map<String, Block> cache) {
        if (name == null) {
            return null;
        }
        if (cache.containsKey(name)) {
            Block cached = cache.get(name);
            return cached == Blocks.AIR ? null : cached;
        }
        Block block = null;
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id != null) {
            block = BuiltInRegistries.BLOCK.get(id);
        }
        if (block == null) {
            Xlvergilbaubles.LOGGER.warn("[patchouli] 模板里的方块 {} 不存在，预览中按空位处理", name);
        }
        cache.put(name, block == null ? Blocks.AIR : block);
        return block;
    }

    private static int[] readSize(CompoundTag tag) {
        ListTag size = tag.getList("size", Tag.TAG_INT);
        if (size.size() != 3) {
            return null;
        }
        int sizeX = size.getInt(0);
        int sizeY = size.getInt(1);
        int sizeZ = size.getInt(2);
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
            return null;
        }
        return new int[]{sizeX, sizeY, sizeZ};
    }

    /** 两种结构格式都认：新格式 {@code palettes:[{palette:...}]}，旧格式顶层 {@code palette:...}。 */
    private static List<String> readPalette(CompoundTag tag) {
        List<String> names = new ArrayList<>();
        ListTag source;
        if (tag.contains("palettes", Tag.TAG_LIST)) {
            ListTag palettes = tag.getList("palettes", Tag.TAG_LIST);
            source = palettes.isEmpty() ? new ListTag() : palettes.getList(0);
        } else {
            source = tag.getList("palette", Tag.TAG_COMPOUND);
        }
        for (int i = 0; i < source.size(); i++) {
            names.add(source.getCompound(i).getString("Name"));
        }
        return names;
    }

    private static void readBlocks(CompoundTag tag, List<String> palette, String[][][] cells) {
        ListTag blocks = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag entry = blocks.getCompound(i);
            ListTag pos = entry.getList("pos", Tag.TAG_INT);
            if (pos.size() != 3) {
                continue;
            }
            int x = pos.getInt(0);
            int y = pos.getInt(1);
            int z = pos.getInt(2);
            if (x < 0 || y < 0 || z < 0
                    || x >= cells.length || y >= cells[x].length || z >= cells[x][y].length) {
                continue;
            }
            String name = blockName(entry, palette);
            if (name != null && !name.isEmpty()) {
                cells[x][y][z] = name;
            }
        }
    }

    /** 新格式的 {@code state:{Name:...}} 与旧格式的 {@code state:<palette 下标>} 分别处理。 */
    private static String blockName(CompoundTag entry, List<String> palette) {
        Tag state = entry.get("state");
        if (state instanceof CompoundTag compound) {
            return compound.getString("Name");
        }
        int index = entry.getInt("state");
        return index >= 0 && index < palette.size() ? palette.get(index) : null;
    }

    private static CompoundTag readTemplate(String templatePath) {
        try (InputStream in = TemplateMultiblockBuilder.class.getResourceAsStream("/" + templatePath)) {
            if (in == null) {
                Xlvergilbaubles.LOGGER.warn("[patchouli] 类路径下找不到模板 {}", templatePath);
                return null;
            }
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        } catch (IOException e) {
            Xlvergilbaubles.LOGGER.warn("[patchouli] 读取模板 {} 失败", templatePath, e);
            return null;
        }
    }
}
