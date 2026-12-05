package com.xlxyvergil.xlvergilbaubles.network;

import net.neoforged.neoforge.common.NeoForge;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.xlvergilbaubles.items.Eden;
import net.minecraft.locale.Language;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 「按下伊甸系列技能键」的客户端意图（C2S，空载荷）。
 *
 * <p>服务端复核链（旧实现 event/EdenSeriesSkillHandler 的语义原样保留）：</p>
 * <ol>
 *   <li>正在佩戴伊甸 / 璀耀之歌 / 黄金之一 —— 现查饰品槽，不信客户端；</li>
 *   <li>冷却未到 —— 冷却记在玩家 persistentData 里的 gameTime，跨维度、跨死亡保留；</li>
 *   <li>主手必须是手枪 —— {@link GunTypeChecker#isHoldingConfiguredGunTypes} 现查；</li>
 *   <li>光环真的结算成功（范围内至少给到 1 人）才扣冷却。</li>
 * </ol>
 *
 * <p>与旧实现的有意差异：旧版「先扣冷却再生效」且生效与否都报成功后，空放也会白扣一次；
 * 这里改为先结算、无人生效则不扣冷却并提示（见报告「有意偏离」一节）。</p>
 */
public record EdenSeriesSkillC2SPacket() implements CustomPacketPayload {

    /** 载荷类型标识（1.21.1 用 Type + StreamCodec 取代旧版通道内的数字 id）。 */
    public static final CustomPacketPayload.Type<EdenSeriesSkillC2SPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "eden_series_skill"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EdenSeriesSkillC2SPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public EdenSeriesSkillC2SPacket decode(RegistryFriendlyByteBuf buf) {
            return EdenSeriesSkillC2SPacket.decode(buf);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, EdenSeriesSkillC2SPacket packet) {
            EdenSeriesSkillC2SPacket.encode(packet, buf);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 冷却存储键：记录该玩家下次可用技能的游戏刻。 */
    private static final String COOLDOWN_KEY = "xlvergilbaubles_eden_skill_next";

    /** 每玩家最后一次被受理的游戏刻，用于同 tick 去重。 */
    private static final Map<UUID, Long> LAST_ACCEPTED_TICK = new ConcurrentHashMap<>();

    private static final String KEY_COOLDOWN = "message.xlvergilbaubles.skill.cooldown";
    private static final String KEY_NEED_PISTOL = "message.xlvergilbaubles.skill.need_pistol";
    private static final String KEY_NO_TARGET = "message.xlvergilbaubles.skill.no_target";
    private static final String KEY_ACTIVATED = "message.xlvergilbaubles.skill.activated";

    private static final String FALLBACK_COOLDOWN = "技能冷却中，还需 %s 秒";
    private static final String FALLBACK_NEED_PISTOL = "需要手持手枪才能发动";
    private static final String FALLBACK_NO_TARGET = "范围内没有可作用的队友或女仆";
    private static final String FALLBACK_ACTIVATED = "技能已发动（%s 个目标）";

    public static void encode(EdenSeriesSkillC2SPacket packet, FriendlyByteBuf buf) {
        // 无载荷
    }

    public static EdenSeriesSkillC2SPacket decode(FriendlyByteBuf buf) {
        return new EdenSeriesSkillC2SPacket();
    }

    public static void handle(EdenSeriesSkillC2SPacket packet, IPayloadContext context) {
        ServerPlayer sender = context.player() instanceof ServerPlayer sp ? sp : null;
        ServerPlayer player = sender;
        if (player == null) {
            return;
        }
        context.enqueueWork(() -> activate(player));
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

        ItemStack equipped = CurioSearchHelper.findFirstEquippedStack(player, s -> s.getItem() instanceof Eden);
        if (equipped.isEmpty()) {
            // 客户端已按「是否佩戴」拦过一次；能走到这里说明两端饰品栏不同步，直接忽略
            return;
        }

        long nextUse = player.getPersistentData().getLong(COOLDOWN_KEY);
        if (nextUse > now) {
            long remainingSeconds = (nextUse - now + 19L) / 20L;
            player.displayClientMessage(message(KEY_COOLDOWN, FALLBACK_COOLDOWN, remainingSeconds), true);
            // 1.20.1 的音符盒音效以 Holder 注册，需 get() 取出 SoundEvent
            player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.5F, 0.8F);
            return;
        }
        if (!GunTypeChecker.isHoldingConfiguredGunTypes(player, List.of("pistol"))) {
            player.displayClientMessage(message(KEY_NEED_PISTOL, FALLBACK_NEED_PISTOL), true);
            return;
        }

        int affected = Eden.applyAura(level, player);
        if (affected <= 0) {
            player.displayClientMessage(message(KEY_NO_TARGET, FALLBACK_NO_TARGET), true);
            return;
        }

        int cooldownTicks = Eden.auraCooldownTicks(equipped);
        if (cooldownTicks > 0) {
            player.getPersistentData().putLong(COOLDOWN_KEY, now + cooldownTicks);
        }
        player.displayClientMessage(message(KEY_ACTIVATED, FALLBACK_ACTIVATED, affected), true);
        player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8F, 1.1F);
    }

    /** 玩家下线时清理去重记录。 */
    public static void forget(UUID playerId) {
        LAST_ACCEPTED_TICK.remove(playerId);
    }

    /**
     * 有语言键就用可翻译组件（客户端按自己的语言渲染），没有就用中文兜底文案。
     * 语言表由资源层提供；查不到时绝不能把原始 key 甩给玩家看。
     */
    private static Component message(String key, String fallback, Object... args) {
        if (Language.getInstance().has(key)) {
            return Component.translatable(key, args);
        }
        return Component.literal(args.length == 0 ? fallback : String.format(fallback, args));
    }
}
