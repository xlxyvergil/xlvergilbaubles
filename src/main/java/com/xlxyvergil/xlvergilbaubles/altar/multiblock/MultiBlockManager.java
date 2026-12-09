package com.xlxyvergil.xlvergilbaubles.altar.multiblock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 多方块结构注册表 —— 照女仆 {@code MultiBlockManager}。
 */
public final class MultiBlockManager {

    private static final List<IMultiBlock> MULTI_BLOCK_LIST = new ArrayList<>();

    private MultiBlockManager() {
    }

    /** 在 mod 初始化时调用一次。 */
    public static void init() {
        MULTI_BLOCK_LIST.clear();
        MULTI_BLOCK_LIST.add(new AltarMultiBlock());
    }

    public static List<IMultiBlock> getMultiBlockList() {
        return Collections.unmodifiableList(MULTI_BLOCK_LIST);
    }
}