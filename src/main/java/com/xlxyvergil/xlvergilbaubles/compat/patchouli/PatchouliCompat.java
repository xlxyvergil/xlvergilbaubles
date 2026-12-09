package com.xlxyvergil.xlvergilbaubles.compat.patchouli;

/**
 * Patchouli 集成入口。
 *
 * <p><b>调用点必须先用 {@code ModList.get().isLoaded("patchouli")} 判断</b>：
 * 本类的字节码引用着 Patchouli 的类型，只有确认模组已加载再去触碰它，才不会在
 * 没装手册的环境里抛 {@code NoClassDefFoundError}。</p>
 */
public final class PatchouliCompat {

    private PatchouliCompat() {
    }

    public static void init() {
        MultiblockRegistry.init();
        com.xlxyvergil.xlvergilbaubles.altar.multiblock.MultiBlockManager.init();
    }
}