package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.items.ZhenWo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 「按下结界键」的客户端意图（C2S，空载荷）。
 *
 * <p>客户端<b>不做任何判定</b>，它只看自己有没有佩戴（省掉无意义的发包）；一切权威判定
 * 都在服务端这里重新做一遍：</p>
 * <ol>
 *   <li>存活且正在佩戴真我 —— {@link ZhenWo#activateByKey} 内部用
 *       {@code CurioSearchHelper} 现查饰品槽，不信任客户端说法；</li>
 *   <li>结界是否已经在生效 —— 已在生效则静默返回，覆盖「重复按 / 连点」；</li>
 *   <li>同 tick 去重 —— 一个 tick 内重复到达的包直接丢弃，避免恶意连点把服务端线程打满。</li>
 * </ol>
 *
 * <p>失败时不发任何包（客户端本地没有计时器可残留）；成功后按服务端<b>实际写入 NBT 的
 * 剩余 tick</b> 广播，而不是把客户端期望值回显，保证「服务端说了算」。</p>
 */
public record ActivateZhenWoBarrierC2SPacket() implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<ActivateZhenWoBarrierC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "activate_zhen_wo_barrier"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ActivateZhenWoBarrierC2SPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ActivateZhenWoBarrierC2SPacket decode(RegistryFriendlyByteBuf buf) {
            return ActivateZhenWoBarrierC2SPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ActivateZhenWoBarrierC2SPacket packet) {
            ActivateZhenWoBarrierC2SPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 每玩家最后一次被受理的游戏刻，用于同 tick 去重。 */
    private static final Map<UUID, Long> LAST_ACCEPTED_TICK = new ConcurrentHashMap<>();

    public static void encode(ActivateZhenWoBarrierC2SPacket packet, FriendlyByteBuf buf) {
        // 无载荷
    }

    public static ActivateZhenWoBarrierC2SPacket decode(FriendlyByteBuf buf) {
        return new ActivateZhenWoBarrierC2SPacket();
    }

    public static void handle(ActivateZhenWoBarrierC2SPacket packet, IPayloadContext context) {
        ServerPlayer sender = context.player() instanceof ServerPlayer sp ? sp : null;
        ServerPlayer player = sender;
        if (player == null) {
            return;
        }
        context.enqueueWork(() -> {
            long now = player.serverLevel().getGameTime();
            Long last = LAST_ACCEPTED_TICK.get(player.getUUID());
            if (last != null && last == now) {
                return;
            }
            LAST_ACCEPTED_TICK.put(player.getUUID(), now);

            // 服务端复核：佩戴 / 存活 / 结界是否已在生效，全部在 activateByKey 内部重新判定
            ZhenWo.activateByKey(player);

            int remainingTicks = barrierTicks(player);
            if (remainingTicks <= 0) {
                // 没激活（没戴、已失效、或已在生效中被拒），不需要下发任何状态
                return;
            }
            XlvbNet.broadcastBarrier(player, remainingTicks, XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get());
        });
    }

    /** 玩家当前佩戴的真我饰品上记录的结界剩余 tick（未佩戴/无 NBT 返回 0）。 */
    public static int barrierTicks(ServerPlayer player) {
        ItemStack stack = CurioSearchHelper.findFirstEquippedStack(player, s -> s.getItem() instanceof ZhenWo);
        if (stack.isEmpty()) {
            return 0;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (tag == null) {
            return 0;
        }
        return Math.max(0, tag.getInt(ZhenWo.BARRIER_KEY));
    }

    /** 玩家下线时清理去重记录，避免 UUID 表无限增长。 */
    public static void forget(UUID playerId) {
        LAST_ACCEPTED_TICK.remove(playerId);
    }

    /** 真我结界一次激活的广播，供登录补发（{@link XlvbNetSync}）复用。 */
    public static void broadcastIfActive(ServerPlayer wearer) {
        int remainingTicks = barrierTicks(wearer);
        if (remainingTicks > 0) {
            XlvbNet.broadcastBarrier(wearer, remainingTicks, XlvbConfig.ZHEN_WO_BARRIER_RADIUS.get());
            Xlvergilbaubles.LOGGER.debug("Resent barrier state for {} ({} ticks left)", wearer.getGameProfile().getName(), remainingTicks);
        }
    }
}
