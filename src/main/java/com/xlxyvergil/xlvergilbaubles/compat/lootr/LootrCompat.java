package com.xlxyvergil.xlvergilbaubles.compat.lootr;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Lootr 兼容的<b>软依赖闸门</b>（仅此处可被服务端代码直接调用）。
 *
 * <p>本模组不硬依赖 Lootr：{@code build.gradle} 里只有 {@code compileOnly}，
 * {@code mods.toml} 里是 {@code mandatory = false}。所有真正 import
 * {@code noobanidus.mods.lootr.*} 的代码都封在包私有的
 * {@link LootrCompatInternal} 里，而它<b>只在 {@link #isLoaded()} 为 true 时</b>才会被
 * 链接（JVM 是首次主动使用才解析该类的常量池，因此缺 Lootr 时不会
 * {@code NoClassDefFoundError}）。</p>
 *
 * <p>换句话说：本类的方法体里出现 {@code LootrCompatInternal.xxx} 的每一行，前面都必须
 * 有 {@code isLoaded()} 短路 —— 这是整个软依赖的<b>唯一</b>约束，改动时不要拆开。</p>
 */
public final class LootrCompat {

    /** Lootr 的 modId（{@code ModList.get().isLoaded} 的唯一判据）。 */
    public static final String MOD_ID = "lootr";

    private LootrCompat() {
    }

    /**
     * 当前实例是否装了 Lootr。
     *
     * <p>不做静态缓存：{@code ModList} 在极早期（构造器阶段）也可用，缓存反而会在
     * 加载顺序变化时留下一个错误的 false。</p>
     */
    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    /** 该方块实体是不是 Lootr 的战利品容器（未装 Lootr 恒 false）。 */
    public static boolean isLootrContainer(@Nullable BlockEntity blockEntity) {
        return isLoaded() && LootrCompatInternal.isLootrContainer(blockEntity);
    }

    /**
     * 该容器在 Lootr 侧的 tile id（未装 Lootr / 不是 Lootr 容器返回 {@code null}）。
     */
    @Nullable
    public static UUID getTileId(@Nullable BlockEntity blockEntity) {
        return isLoaded() ? LootrCompatInternal.getTileId(blockEntity) : null;
    }

    /**
     * 该 Lootr 容器对指定玩家是否<b>尚未开启</b>。
     *
     * <p>「未开启」= 该玩家在本容器上的 {@code ChestData} 里还没有自己的物品栏快照。
     * 已开过的箱子里 {@code getInventory(playerId)} 非 null，因此不再高亮 —— 这正是
     * 「只描边还没开过的战利品」的语义。</p>
     */
    public static boolean isUnopened(ServerLevel level, BlockPos pos,
                                     @Nullable BlockEntity blockEntity, UUID playerId) {
        return isLoaded() && LootrCompatInternal.isUnopened(level, pos, blockEntity, playerId);
    }

    /**
     * 收集范围内该玩家尚未开启的 Lootr 战利品矿车（结果追加进 {@code out}）。
     */
    public static void collectUnopenedCarts(ServerLevel level, BlockPos center, int radius,
                                            UUID playerId, List<BlockPos> out) {
        if (isLoaded()) {
            LootrCompatInternal.collectUnopenedCarts(level, center, radius, playerId, out);
        }
    }
}
