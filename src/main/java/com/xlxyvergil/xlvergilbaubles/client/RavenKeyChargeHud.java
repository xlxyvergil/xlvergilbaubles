package com.xlxyvergil.xlvergilbaubles.client;

import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.items.SevenThunders;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 渡鸦神之键「开镜蓄力」进度条（旧工程 {@code tcc/client/RavenKeyChargeHud.java} 的迁移）。
 *
 * <p>只在「戴七雷系列 + 手持狙击枪 + 开镜」时显示于准心正下方；比例按与服务端
 * {@code SevenThunders#computeAimAmp} 完全相同的公式换算（{@code 整秒开镜时长 / timeToMax}，
 * 秒数与服务端一样走<b>整数除法</b>，即旧实现的整秒阶梯），因此条满 = 结算增幅满。</p>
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
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RavenKeyChargeHud implements IGuiOverlay {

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
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "raven_key_charge", new RavenKeyChargeHud());
    }

    /** 由 FORGE 总线的 {@link RavenKeyChargeTicker} 每客户端 tick 调用一次。 */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        // 单人暂停时服务端不推进计时，HUD 同样冻结，避免读数与服务端不同步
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

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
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
     * 连续开镜 tick 数 → 蓄力比例（0..1），与服务端 {@code computeAimAmp} 的除法口径一致：
     * 秒数用<b>整数除法</b> {@code ticks / 20}（每满 20 tick 才升一档），与服务端实际的
     * 增幅保持同一阶梯，HUD 的条满时刻才等于增幅满的时刻。
     *
     * <p>{@code timeToMax <= 0} 时返回 1.0：配置成 0 秒即「一开镜就满」，旧实现同样如此。</p>
     */
    private static double chargeRatio(LocalPlayer player, int ticks) {
        double timeToMax = timeToMax(player);
        if (timeToMax <= 0.0D) {
            return 1.0D;
        }
        // 按整秒跳档：与 SevenThunders#computeAimAmp 同源，不要写成连续取值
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
