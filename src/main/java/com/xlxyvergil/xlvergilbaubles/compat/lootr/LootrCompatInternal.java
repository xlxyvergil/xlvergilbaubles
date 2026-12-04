package com.xlxyvergil.xlvergilbaubles.compat.lootr;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import noobanidus.mods.lootr.api.blockentity.ILootBlockEntity;
import noobanidus.mods.lootr.data.ChestData;
import noobanidus.mods.lootr.data.DataStorage;
import noobanidus.mods.lootr.entity.LootrChestMinecartEntity;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Lootr API 的<b>唯一</b>接触点（包私有，{@code public} 会诱使别处直接调用而绕过闸门）。
 *
 * <p>编译期靠 {@code compileOnly fg.deobf("curse.maven:lootr-361276:7263076")}，
 * 运行期只由 {@link LootrCompat} 在 {@code ModList.get().isLoaded("lootr")} 为真时调用。
 * 专用服务器没装 Lootr 时本类永不被主动使用，因此其中对 Lootr 类型的引用不会触发链接，
 * 也就不会 {@code NoClassDefFoundError}。</p>
 *
 * <p>用到的 Lootr 0.7.34.88 签名（已对本机缓存 jar 做过 {@code javap} 校验）：
 * <ul>
 *   <li>{@code ILootBlockEntity#getTileId()} → {@link UUID}</li>
 *   <li>{@code DataStorage.getContainerData(ServerLevel, BlockPos, UUID)} → {@link ChestData}（可空）</li>
 *   <li>{@code ChestData#getInventory(UUID)} → 可空（null = 该玩家还没开过）</li>
 *   <li>{@code LootrChestMinecartEntity#getOpeners()} → {@code Set<UUID>}</li>
 * </ul></p>
 */
final class LootrCompatInternal {

    private LootrCompatInternal() {
    }

    static boolean isLootrContainer(@Nullable BlockEntity blockEntity) {
        return blockEntity instanceof ILootBlockEntity;
    }

    @Nullable
    static UUID getTileId(@Nullable BlockEntity blockEntity) {
        if (blockEntity instanceof ILootBlockEntity loot) {
            return loot.getTileId();
        }
        return null;
    }

    static boolean isUnopened(ServerLevel level, BlockPos pos, @Nullable BlockEntity blockEntity, UUID playerId) {
        if (!(blockEntity instanceof ILootBlockEntity loot)) {
            return false;
        }
        UUID tileId = loot.getTileId();
        if (tileId == null) {
            return false;
        }
        ChestData data = DataStorage.getContainerData(level, pos, tileId);
        return data != null && data.getInventory(playerId) == null;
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
            if (!cart.getOpeners().contains(playerId)) {
                out.add(pos);
            }
        }
    }
}
