package com.xlxyvergil.xlvergilbaubles.client;

import net.neoforged.neoforge.common.NeoForge;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.SevenThunders;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

/**
 * 渡鸦神之键「开镜蓄力」进度条（旧工程 {@code tcc/client/RavenKeyChargeHud.java} 的迁移）。
 *
 * <p>只在「戴七雷系列 + 手持狙击枪 + 开镜」时显示于准心正下方；比例按与服务端
 * {@code SevenThunders#computeAimAmp} 完全相同的公式换算（{@code 连续开镜秒数 / timeToMax}，
 * 连续取值而非旧实现的整秒阶梯），因此条满 = 结算增幅满。</p>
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

    private static final int BAR_WIDTH = 64;
    private static final int BAR_HEIGHT = 4;
    /** 准心中心到进度条的垂直距离 */
    private static final int Y_OFFSET = 14;

    private static final int BORDER = 0x60FFFFFF;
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

        int x = (screenWidth - BAR_WIDTH) / 2;
        int y = screenHeight / 2 + Y_OFFSET;

        // 1px 白色描边，框内保持全透明，仅绘制进度填充
        graphics.fill(x - 1, y - 1, x + BAR_WIDTH + 1, y, BORDER);
        graphics.fill(x - 1, y + BAR_HEIGHT, x + BAR_WIDTH + 1, y + BAR_HEIGHT + 1, BORDER);
        graphics.fill(x - 1, y, x, y + BAR_HEIGHT, BORDER);
        graphics.fill(x + BAR_WIDTH, y, x + BAR_WIDTH + 1, y + BAR_HEIGHT, BORDER);

        int filled = (int) Math.round(BAR_WIDTH * ratio);
        if (filled > 0) {
            graphics.fill(x, y, x + filled, y + BAR_HEIGHT, ratio >= 1.0 ? FILL_FULL : FILL);
        }
    }

    /**
     * 连续开镜 tick 数 → 蓄力比例（0..1），与服务端 {@code computeAimAmp} 的除法口径一致。
     *
     * <p><b>整数除法、按整秒跳档</b>（旧 {@code RavenKeyAimHandler} 就是 {@code ticks / 20}）：
     * 不要改成 {@code / 20.0}，否则 HUD 会显示连续值而服务端仍按秒跳档，两者对不上。</p>
     *
     * <p>{@code timeToMax <= 0} 时返回 1.0：配置成 0 秒即「一开镜就满」，旧实现同样如此。</p>
     */
    private static double chargeRatio(LocalPlayer player, int ticks) {
        double timeToMax = timeToMax(player);
        if (timeToMax <= 0.0D) {
            return 1.0D;
        }
        int elapsedSeconds = ticks / 20;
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
}
