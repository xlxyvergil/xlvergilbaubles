package com.xlxyvergil.xlvergilbaubles.network;

import com.xlxyvergil.xlvergilbaubles.util.XlvbModLookup;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import net.minecraft.locale.Language;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「按下伊甸·矿物牵引键」的客户端意图（C2S，空载荷）。
 *
 * <p>服务端复核链：</p>
 * <ol>
 *   <li>正在装配伊甸 / 璀耀之歌 / 黄金之一 —— 现查武器改装槽，不信客户端；</li>
 *   <li>冷却未到 —— 冷却记在玩家 persistentData 里的 gameTime，跨维度、跨死亡保留；</li>
 *   <li>搬运矿石或清除流体成功才扣冷却。</li>
 * </ol>
 *
 * <p>与「光环技能键」是两套独立的键与冷却，互不影响；本技能不要求手持手枪
 * （需求：只要装配任意一档即可）。</p>
 */
public record EdenMineralC2SPacket() implements CustomPacketPayload {

    /** 载荷类型标识。 */
    public static final CustomPacketPayload.Type<EdenMineralC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "eden_mineral"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EdenMineralC2SPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public EdenMineralC2SPacket decode(RegistryFriendlyByteBuf buf) {
            return EdenMineralC2SPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, EdenMineralC2SPacket packet) {
            EdenMineralC2SPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 冷却存储键：与光环技能的 {@code xlvergilbaubles_eden_skill_next} 分开记账。 */
    private static final String COOLDOWN_KEY = "xlvergilbaubles_eden_mineral_next";

    /** 冷却时长：10 秒（200 tick）。 */
    private static final int COOLDOWN_TICKS = 200;

    /** 每玩家最后一次被受理的游戏刻，用于同 tick 去重。 */
    private static final Map<UUID, Long> LAST_ACCEPTED_TICK = new ConcurrentHashMap<>();

    private static final String KEY_COOLDOWN = "message.xlvergilbaubles.skill.cooldown";
    private static final String KEY_NONE = "message.xlvergilbaubles.mineral.none";
    private static final String KEY_MOVED = "message.xlvergilbaubles.mineral.moved";

    private static final String FALLBACK_COOLDOWN = "技能冷却中，还需 %s 秒";
    private static final String FALLBACK_NONE = "半径 32 格内没有可牵引的矿物或可清除的流体";
    private static final String FALLBACK_MOVED = "已牵引 %s 个矿物，清除 %s 格流体";

    public static void encode(EdenMineralC2SPacket packet, FriendlyByteBuf buf) {
        // 无载荷
    }

    public static EdenMineralC2SPacket decode(FriendlyByteBuf buf) {
        return new EdenMineralC2SPacket();
    }

    public static void handle(EdenMineralC2SPacket packet, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> activate(player));
        }
    }

    /** 服务端权威结算入口。{@code null} 与非法状态一律静默返回。 */
    public static void activate(ServerPlayer player) {
        if (player == null || player.isDeadOrDying() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();
        Long last = LAST_ACCEPTED_TICK.get(player.getUUID());
        if (last != null && last == now) {
            return;
        }
        LAST_ACCEPTED_TICK.put(player.getUUID(), now);

        ItemStack equipped = XlvbModLookup.findFirstHeldStack(player, s -> s.getItem() instanceof Eden);
        if (equipped.isEmpty()) {
            // 客户端已按「是否装配」拦过一次；能走到这里说明两端武器改装栏不同步，直接忽略
            return;
        }

        long nextUse = player.getPersistentData().getLong(COOLDOWN_KEY);
        if (nextUse > now) {
            long remainingSeconds = (nextUse - now + 19L) / 20L;
            player.displayClientMessage(message(KEY_COOLDOWN, FALLBACK_COOLDOWN, remainingSeconds), true);
            player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.5F, 0.8F);
            return;
        }

        Eden.MineralResult result = Eden.gatherOresAndDrain(level, player);
        if (result.moved() == 0 && result.cleared() == 0) {
            player.displayClientMessage(message(KEY_NONE, FALLBACK_NONE), true);
            return;
        }

        player.getPersistentData().putLong(COOLDOWN_KEY, now + COOLDOWN_TICKS);
        player.displayClientMessage(message(KEY_MOVED, FALLBACK_MOVED, result.moved(), result.cleared()), true);
        player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 0.9F);
    }

    /** 玩家下线时清理去重记录。 */
    public static void forget(UUID playerId) {
        LAST_ACCEPTED_TICK.remove(playerId);
    }

    /** 有语言键就用可翻译组件，没有就用中文兜底，绝不把原始 key 甩给玩家。 */
    private static Component message(String key, String fallback, Object... args) {
        if (Language.getInstance().has(key)) {
            return Component.translatable(key, args);
        }
        return Component.literal(args.length == 0 ? fallback : String.format(fallback, args));
    }
}
