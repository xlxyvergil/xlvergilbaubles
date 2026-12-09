package com.xlxyvergil.xlvergilbaubles.compat.patchouli;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.resources.ResourceLocation;
import vazkii.patchouli.api.IMultiblock;
import vazkii.patchouli.api.PatchouliAPI;

/**
 * 注册祭坛的 Patchouli 多方块，供手册的 {@code patchouli:multiblock} 页做结构图解。
 *
 * <p>字符图不写死：启动时从 {@code altar.nbt} 现算，模板改了手册跟着改，不会教玩家搭旧结构。
 * 注册 id 固定 {@code xlvergilbaubles:altar}，entry 里的 {@code multiblock_id} 引用它。</p>
 */
public final class MultiblockRegistry {

    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "altar");

    /** 模板路径：1.21.1 的结构目录名是 {@code structure}（单数）。 */
    private static final String TEMPLATE = "data/xlvergilbaubles/structure/altar.nbt";

    private MultiblockRegistry() {
    }

    public static void init() {
        IMultiblock multiblock = TemplateMultiblockBuilder.build(TEMPLATE, XlBlocks.ALTAR.get());
        if (multiblock == null) {
            Xlvergilbaubles.LOGGER.warn("[patchouli] 读不到祭坛模板 {}，手册里的结构预览不可用", TEMPLATE);
            return;
        }
        PatchouliAPI.get().registerMultiblock(ID, multiblock);
    }
}
