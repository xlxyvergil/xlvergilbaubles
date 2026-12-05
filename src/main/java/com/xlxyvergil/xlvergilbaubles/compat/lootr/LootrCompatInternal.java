package com.xlxyvergil.xlvergilbaubles.compat.lootr;

import net.minecraft.server.level.ServerPlayer;
import java.util.List;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import noobanidus.mods.lootr.common.api.LootrAPI;
import noobanidus.mods.lootr.common.api.data.ILootrInfo;
import noobanidus.mods.lootr.common.api.data.ILootrInfoProvider;
import noobanidus.mods.lootr.common.api.data.ILootrSavedData;
import noobanidus.mods.lootr.common.entity.LootrChestMinecartEntity;

/**
 * Lootr API 的<b>唯一</b>接触点（包私有，{@code public} 会诱使别处直接调用而绕过闸门）。
 *
 * <p>编译期靠 {@code compileOnly "curse.maven:lootr-361276:8927571"}（1.21.1 线），
 * 运行期只由 {@link LootrCompat} 在 {@code ModList.get().isLoaded("lootr")} 为真时调用。
 * 专用服务器没装 Lootr 时本类永不被主动使用，因此其中对 Lootr 类型的引用不会触发链接，
 * 也就不会 {@code NoClassDefFoundError}。</p>
 *
 * <p><b>1.21.1 的 Lootr 包结构已整体重构</b>（旧的 {@code noobanidus.mods.lootr.data.DataStorage}
 * / {@code ChestData} / {@code api.blockentity.ILootBlockEntity} 都不存在了），本类用到的签名
 * 已对本机缓存 jar（{@code lootr-361276-8927571.jar}）做过 {@code javap} 校验：
 * <ul>
 *   <li>{@code ILootrInfoProvider} —— 容器方块实体与矿车都实现它（{@code LootrChestBlockEntity}
 *       实现 {@code ILootrBlockEntity}，矿车实现 {@code ILootrEntity}，两者都 extends
 *       {@code ILootrInfoProvider}）；它同时提供 {@code hasLootAvailable(ServerPlayer)}</li>
 *   <li>{@code ILootrInfo#getInfoUUID()} → 该容器的 Lootr 唯一 id（旧 {@code getTileId()}）</li>
 *   <li>{@code LootrAPI.INSTANCE.getData(ILootrInfoProvider)} → {@link ILootrSavedData}（可空）</li>
 *   <li>{@code ILootrSavedData} extends {@code IOpeners} → {@code hasOpened(UUID)} 判「该玩家开过没」</li>
 * </ul></p>
 */
final class LootrCompatInternal {

    private LootrCompatInternal() {
    }

    static boolean isLootrContainer(@Nullable BlockEntity blockEntity) {
        return blockEntity instanceof ILootrInfoProvider;
    }

    @Nullable
    static UUID getTileId(@Nullable BlockEntity blockEntity) {
        if (blockEntity instanceof ILootrInfo info) {
            return info.getInfoUUID();
        }
        return null;
    }

    static boolean isUnopened(ServerLevel level, BlockPos pos, @Nullable BlockEntity blockEntity, UUID playerId) {
        if (!(blockEntity instanceof ILootrInfoProvider provider)) {
            return false;
        }
        ILootrSavedData data = LootrAPI.INSTANCE.getData(provider);
        return data != null && !data.hasOpened(playerId);
    }

    static void collectUnopenedCarts(ServerLevel level, BlockPos center, int radius,
                                     UUID playerId, List<BlockPos> out) {
        AABB area = new AABB(
                center.getX() - radius, center.getY() - radius, center.getZ() - radius,
                center.getX() + radius, center.getY() + radius, center.getZ() + radius);
        int radiusSq = radius * radius;
        for (LootrChestMinecartEntity cart : level.getEntitiesOfClass(LootrChestMinecartEntity.class, area)) {
            BlockPos pos = cart.blockPosition();
            if (pos.distSqr(center) > radiusSq) {
                continue;
            }
            ILootrSavedData data = LootrAPI.INSTANCE.getData(cart);
            if (data != null && !data.hasOpened(playerId)) {
                out.add(pos);
            }
        }
    }
}
