package com.xlxyvergil.xlvergilbaubles.client;

import java.util.Locale;

import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.SevenThunders;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * 渡鸦神之键「开镜蓄力」伤害倍率读数（旧工程 {@code tcc/client/RavenKeyChargeHud.java} 的迁移）。
 *
 * <p>只在「戴七雷系列 + 手持狙击枪 + 开镜」时显示于准心右侧的伤害倍率区；数值按服务端
 * {@code SevenThunders#computeAimAmp} 同一公式换算：{@code 1 + aimMaxAmp × 连续开镜秒数 / timeToMax}。
 * 秒数按每个 tick 连续推进，结算与读数同步平滑变化。基础为 {@code X1}，不再绘制进度条。</p>
 *
 * <p><b>与 {@code AimChargeTracker} 的关系</b>：服务端那份是权威计数（命中清零、断线清理），
 * 但它是服务端状态、不发逐 tick 包。HUD 在本地按同一条件数 tick，只在「服务端清零」时
 * 由 {@link com.xlxyvergil.xlvergilbaubles.network.ResetRavenChargeS2CPacket} 拉回 0 —— 与旧实现同构，
 * 不新增每 tick 网络流量。单人暂停时服务端不推进计时，这里同样冻结。</p>
 *
 * <p><b>timeToMax 的取值</b>：优先用服务端下发的 TOML 同步值
 * （{@link XlvbClientConfig}），同步包还没到时回落本地 COMMON 配置
 * （{@link SevenThunders#aimTimeToMax}），两条路径都不写死数值。</p>
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RavenKeyChargeHud {

    /** 相对屏幕中心（准心）的读数位置：右侧红框区域。 */
    private static final int READOUT_OFFSET_X = 118;
    private static final int READOUT_OFFSET_Y = -2;
    private static final float READOUT_SCALE = 1.5F;

    private static final int FILL = 0xFF7A4DFF;
    private static final int FILL_FULL = 0xFFFFD54F;

    /** 客户端本地累计的连续开镜 tick 数（服务端命中清零时会被拉回 0） */
    private static int aimTicks;
    private static boolean charging;

    private RavenKeyChargeHud() {
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "raven_key_charge"),
                (graphics, partialTick) -> render(graphics));
    }

    /** 由 FORGE 总线的 {@link RavenKeyChargeTicker} 每客户端 tick 调用一次。 */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        // 单人暂停时服务端不推进计时，HUD 同样冻结，避免与服务端不一致
        if (player == null || mc.level == null || mc.isPaused()) {
            resetCharge();
            return;
        }
        charging = SevenThunders.isSeriesWorn(player)
                && GunTypeChecker.isHoldingSniper(player)
                && IClientPlayerGunOperator.fromLocalPlayer(player).isAim();
        if (charging) {
            aimTicks++;
        } else {
            aimTicks = 0;
        }
    }

    /** 清零本地蓄力计时（服务端命中清零后由 S2C 包调用）。 */
    public static void resetCharge() {
        charging = false;
        aimTicks = 0;
    }

    private static void render(GuiGraphics graphics) {
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        LocalPlayer player = Minecraft.getInstance().player;
        if (!charging || player == null || Minecraft.getInstance().options.hideGui) {
            return;
        }

        double ratio = chargeRatio(player, aimTicks);
        double maxAmp = aimMaxAmp(player);
        double multiplier = 1.0D + maxAmp * ratio;
        String label = formatMultiplier(multiplier);
        Font font = Minecraft.getInstance().font;
        int centerX = screenWidth / 2 + READOUT_OFFSET_X;
        int centerY = screenHeight / 2 + READOUT_OFFSET_Y;
        boolean full = maxAmp > 0.0D && ratio >= 1.0D;
        graphics.pose().pushPose();
        graphics.pose().translate(centerX, centerY, 0.0D);
        graphics.pose().scale(READOUT_SCALE, READOUT_SCALE, 1.0F);
        graphics.drawString(font, label, -font.width(label) / 2, -font.lineHeight / 2,
                full ? FILL_FULL : FILL, true);
        graphics.pose().popPose();
    }

    /**
     * 连续开镜 tick 数 → 蓄力比例（0..1），与服务端 {@code computeAimAmp} 的除法口径一致。
     *
     * <p><b>连续进度</b>：用 {@code ticks / 20.0D}，每多一个 tick 都推进比例，到 {@code timeToMax} 秒封顶；
     * 与服务端 {@code SevenThunders#computeAimAmp} 保持同一公式。</p>
     *
     * <p>{@code timeToMax <= 0} 时服务端 {@code computeAimAmp} 返回 0 增幅（无蓄力加成），
     * 所以这里返回 0，让读数停在基础 {@code X1}。</p>
     */
    private static double chargeRatio(LocalPlayer player, int ticks) {
        double timeToMax = timeToMax(player);
        if (timeToMax <= 0.0D) {
            return 0.0D;
        }
        double elapsedSeconds = ticks / 20.0D;
        return Math.max(0.0D, Math.min(1.0D, elapsedSeconds / timeToMax));
    }

    /** 所戴档位的 {@code aimTimeToMax}：同步值优先，未同步时回落本地配置。 */
    private static double timeToMax(LocalPlayer player) {
        String path = SevenThunders.aimTimeToMaxConfigPath(player);
        double fallback = SevenThunders.aimTimeToMax(player);
        if (path == null) {
            return fallback;
        }
        return XlvbClientConfig.getDouble(path, fallback);
    }

    /** 所戴档位的 {@code aimMaxAmp}：已同步的服务端配置优先，未同步时回落本地配置。 */
    private static double aimMaxAmp(LocalPlayer player) {
        String path = SevenThunders.aimMaxAmpConfigPath(player);
        double fallback = SevenThunders.aimMaxAmp(player);
        if (path == null) {
            return fallback;
        }
        return Math.max(0.0D, XlvbClientConfig.getDouble(path, fallback));
    }

    /** 显示实际伤害倍率：最多保留两位小数并去掉尾随 0（基础 {@code X1}，中间值如 {@code X1.5}、{@code X1.53}）。 */
    private static String formatMultiplier(double multiplier) {
        String value = String.format(Locale.ROOT, "%.2f", multiplier);
        while (value.endsWith("0")) {
            value = value.substring(0, value.length() - 1);
        }
        if (value.endsWith(".")) {
            value = value.substring(0, value.length() - 1);
        }
        return "X" + value;
    }
}
