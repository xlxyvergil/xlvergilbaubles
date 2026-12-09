package com.xlxyvergil.xlvergilbaubles.compat.patchouli;

/**
 * Patchouli 集成入口：只负责手册侧的多方块注册。
 *
 * <p>调用点必须先用 {@code ModList.get().isLoaded("patchouli")} 判断：本类字节码引用着
 * Patchouli 的类型，没装手册时一触碰就会 {@code NoClassDefFoundError}。祭坛本体不依赖手册。</p>
 */
public final class PatchouliCompat {

    private PatchouliCompat() {
    }

    public static void init() {
        MultiblockRegistry.init();
    }
}
