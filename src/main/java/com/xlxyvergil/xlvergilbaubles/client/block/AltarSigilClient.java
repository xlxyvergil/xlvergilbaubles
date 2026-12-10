package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;

import net.minecraft.Util;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 祭坛法阵的世界坐标渲染器。
 *
 * <h3>为什么不用 BlockEntityRenderer</h3>
 * <p>BE 渲染走 chunk 收集 + 视锥剔除两条路径，法阵又大又高，怎么调 bbox 都会翻车：
 * bbox 小 → 抬头就出视锥、法阵消失；bbox 大 → 跨 section 被重复收录、画好几遍。
 * 这里在 {@code RenderLevelStageEvent} 里直接用世界坐标画，没有剔除、没有重复，
 * 距离只受渲染距离限制。</p>
 *
 * <h3>依次点亮</h3>
 * <p>空闲时按固定间隔自由循环点亮；仪式中由服务端 timer 驱动，只进不退。
 * 符文亮起瞬间带一个放大 + 提亮脉冲。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT)
public final class AltarSigilClient {

    private static final Set<AltarStructureBlockEntity> ACTIVE =
            Collections.newSetFromMap(new WeakHashMap<>());

    /**
     * 法阵平面高度与半宽。
     *
     * <p>v1.0.6 起整体放大：半宽 7.5 → 16（直径 32 格），高度 12.05 → 16。
     * 符文环、中心花、辉光全部按 {@link #PX_TO_BLOCK} 等比放大，纹样不变形。
     * 基座环（半径 6）保持原位 —— 法阵现在是罩住整座祭坛的巨型天幕，
     * 基座与符文牌都在它的投影之内。</p>
     */
    public static final float SIGIL_Y = 16.0F;
    public static final float SIGIL_HALF = 16.0F;
    private static final float PX_TO_BLOCK = SIGIL_HALF / 234.0F;
    /** 符文环半径（格）。公开给 Photon 环流发射器同源使用。 */
    public static final float RUNE_RING_R = 160.2F * PX_TO_BLOCK;
    // ×0.84：预览 1.2 基础上再缩 30%（实测 12 符文环上太挤）。符文随外框整体自转保留。
    private static final float RUNE_HALF = (78.0F * 0.5F * 0.84F) * PX_TO_BLOCK;

    /** 基座符文牌中心距离、基座方块底面的格数。 */
    private static final float PEDESTAL_RUNE_Y = 5.0F;

    /**
     * 基座符文半宽。
     *
     * <p>法阵上的符文半宽是 1.25（{@code 78/2 × PX_TO_BLOCK}），这里取 1.30 略大一点 ——
     * 竖牌在斜视角下会被压扁，同尺寸看着反而偏小。基座最小间距 2.83 格，1.30 不会和邻居重叠。</p>
     */
    private static final float PEDESTAL_RUNE_HALF = 1.30F;
    /**
     * 符文牌相对基座中心向外（远离祭坛中心）退开的格数。
     *
     * <p>光柱留在基座内（基座中心），符文牌外移到这里 —— 两者层级错开，
     * 12 块符文牌在祭坛外围形成一圈包围。退 3 格后符文环半径约 9 格，
     * 仍在 32 格天幕投影内，且与内侧光柱 clearly 分离。</p>
     */
    private static final float PEDESTAL_RUNE_RETREAT = 3.0F;
    private static final float CORE_HALF = (229.8F * 0.5F) * PX_TO_BLOCK;

    /** 基座材料在被吃掉前多少拍开始缩小（1 秒）。 */
    private static final int PEDESTAL_SHRINK_TICKS = 20;

    /** 最后一次材料消耗的 tick（{@code RUNE_START + RUNE_STEP × (RUNE_COUNT - 1)} = 480）。 */
    private static final int LAST_CONSUME_TICK =
            AltarStructureBlockEntity.RUNE_START + AltarStructureBlockEntity.RUNE_STEP * (AltarStructureBlockEntity.RUNE_COUNT - 1);

    /** 中心花与符文同色。 */
    private static final int C_GOLD_CORE = 0xFFD27A;
    /** 悬浮花专用粉色 —— 花代表祭坛本身在发光，和法阵的金色区分开。 */
    /** 悬浮花主层：亮粉。 */
    private static final int C_PINK_CORE = 0xFF8FE4;
    /** 悬浮花底晕：紫，铺开当软光。 */
    private static final int C_PINK_OUTER = 0xC05CFF;
    private static final int C_GOLD_RUNE = 0xFFD27A;


    /** 主体亮度：不走光照，靠这个值控制整体明暗。 */
    private static final float SIGIL_BRIGHT = 0.92F;

    private static final ResourceLocation FRAME_TEX = tex("frame");
    private static final ResourceLocation CORE_TEX = tex("core");
    /** 径向软辉光（纯白 + alpha）：光晕、光束、冲击波底光共用。不属于任何材质图案。 */
    private static final ResourceLocation GLOW_TEX = tex("glow");
    /** 能量光束 / 冲击波的暖白金，比法阵金更亮一档。 */
    private static final int C_BEAM = 0xFFE9B0;
    private static final ResourceLocation[] RUNE_TEX = new ResourceLocation[AltarStructureBlockEntity.RUNE_COUNT];

    static {
        for (int i = 0; i < RUNE_TEX.length; i++) {
            RUNE_TEX[i] = tex("rune" + i);
        }
    }

    /** 两个 RGB 整数按 t 线性插值。 */
    private static int blend(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar/" + name + ".png");
    }

    private AltarSigilClient() {
    }

    public static void track(AltarStructureBlockEntity be) {
        ACTIVE.add(be);
    }

    public static void untrack(AltarStructureBlockEntity be) {
        ACTIVE.remove(be);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (ACTIVE.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();

        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);

        for (AltarStructureBlockEntity be : ACTIVE) {
            if (be.isRemoved() || be.getLevel() != mc.level) {
                continue;
            }
            double dx = be.getBlockPos().getX() + 0.5 - cam.x;
            double dz = be.getBlockPos().getZ() + 0.5 - cam.z;
            if (dx * dx + dz * dz > 128.0 * 128.0) {
                continue;
            }
            renderSigil(pose, buffer, be);
            renderItems(pose, buffer, be, event.getPartialTick());
            renderShockwave(pose, buffer, be, event.getPartialTick());
        }

        pose.popPose();
        buffer.endBatch();
    }

    /**
     * 画祭坛和 12 个基座上的物品：浮在方块上方、绕 Y 轴慢速自转，基座按钟位错开相位（{@code k * 30°}），
     * 免得 12 个一起转像一排机器。
     *
     * <p>用 {@code FULL_BRIGHT} 而非读方块光照：法阵本身自发光，物品跟着一起亮才不会一半亮一半暗。</p>
     */
    private static void renderItems(PoseStack pose, MultiBufferSource buffer, AltarStructureBlockEntity be, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float t = (Util.getMillis() % 1_000_000L) / 1000.0F;
        double ix = be.getBlockPos().getX() + 0.5;
        double iy = be.getBlockPos().getY() + AltarStructureBlockEntity.ALTAR_ITEM_HEIGHT;
        double iz = be.getBlockPos().getZ() + 0.5;
        float spin = t * 45.0F;

        // 祭坛本体上的目标物：起始悬在祭坛方块上方。
        // 基座材料吸完之后（absorbStart 起）它自己飞进金色自旋方块的中心，边飞边缩，
        // 到 ABSORB_END 缩到 0 —— 读作「被吞进核心」。这一段不发碎屑。
        ItemStack target = be.getTarget();
        float targetScale = targetScale(be.getTimer(), be.getAbsorbStartTick(), partialTick);
        if (!target.isEmpty() && targetScale > 0.01F) {
            float tp = targetProgress(be.getTimer(), be.getAbsorbStartTick(), partialTick);
            // 悬浮呼吸：飞进核心的过程中浮动幅度逐渐收掉，避免轨迹发抖
            double bob = 0.05D * Math.sin(t * 2.0F) * (1.0F - tp);
            double targetY = iy + (AltarStructureBlockEntity.CORE_HEIGHT
                    - AltarStructureBlockEntity.ALTAR_ITEM_HEIGHT) * tp + bob;
            drawGroundGlow(pose, buffer, ix, be.getBlockPos().getY() + 2.06D, iz, 0.42F, C_GOLD_CORE, 0.16F * targetScale);
            renderOnAltar(pose, buffer, mc, target, ix, targetY, iz, spin, 0.75F * targetScale);
        }

        // 612 ~ 662：产物从核心落下、由 0 长到满，读作「在粒子里凝聚成形」。
        // 662 起服务端把真正的成品写进目标物槽，pending 清空，这里自然不再画。
        ItemStack pending = be.getPendingResult();
        float pendingScale = pendingScale(be.getTimer(), partialTick);
        if (!pending.isEmpty() && pendingScale > 0.01F) {
            double bob = 0.05D * Math.sin(t * 2.0F);
            drawGroundGlow(pose, buffer, ix, be.getBlockPos().getY() + 2.06D, iz, 0.42F, C_GOLD_CORE, 0.16F * pendingScale);
            renderOnAltar(pose, buffer, mc, pending, ix, iy + bob, iz, spin, 0.75F * pendingScale);
        }

        // 12 个基座上的材料。
        // 服务端 consumeAt 吃的是 filled 列表的第 0 个，而 filled 按钟位索引升序扫出来 ——
        // 顺序确定，所以客户端自己扫一遍就能知道下一个被吃的是哪一个，不必额外同步。
        BlockPos altarPos = be.getBlockPos().above();
        int shrinking = -1;
        if (be.getTimer() >= 0) {
            List<AltarPedestals.Slot> filled = AltarPedestals.filled(mc.level, altarPos);
            if (!filled.isEmpty()) {
                shrinking = filled.get(0).index();
            }
        }
        float shrinkScale = pedestalShrinkScale(be.getTimer(), partialTick);

        for (int k = 0; k < AltarLayout.SLOT_COUNT; k++) {
            BlockPos p = AltarLayout.at(altarPos, k);
            if (!(mc.level.getBlockEntity(p) instanceof AltarStructureBlockEntity pedestal)) {
                continue;
            }
            ItemStack stack = pedestal.getStored();
            if (stack.isEmpty()) {
                continue;
            }
            // 只有「下一个被吃」的那个收缩，其余保持满尺寸
            float scale = 0.55F * (k == shrinking ? shrinkScale : 1.0F);
            if (scale <= 0.01F) {
                continue;
            }
            // 基座物品也轻轻浮动，相位按钟位错开
            double bob = 0.04D * Math.sin(t * 2.0F + k * 0.9D);
            drawGroundGlow(pose, buffer, p.getX() + 0.5D, p.getY() + 1.02D, p.getZ() + 0.5D,
                    0.30F, C_GOLD_CORE, 0.14F * (k == shrinking ? shrinkScale : 1.0F));
            pose.pushPose();
            pose.translate(p.getX() + 0.5, p.getY() + AltarStructureBlockEntity.PEDESTAL_ITEM_HEIGHT + bob, p.getZ() + 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(t * 40.0F + k * 30.0F));
            pose.scale(scale, scale, scale);
            mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    pose, buffer, mc.level, 0);
            pose.popPose();
        }
    }

    /** 在祭坛主槽上方画一件物品，{@code scale} 是最终尺寸（已含缩放动画）。 */
    private static void renderOnAltar(PoseStack pose, MultiBufferSource buffer, Minecraft mc, ItemStack stack,
                                      double x, double y, double z, float spin, float scale) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.scale(scale, scale, scale);
        mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                pose, buffer, mc.level, 0);
        pose.popPose();
    }

    /** 物品脚下的一小圈金色软光：读作「悬浮在能量上」。 */
    private static void drawGroundGlow(PoseStack pose, MultiBufferSource buffer,
                                       double x, double y, double z, float half, int rgb, float alpha) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        drawQuadGlow(buffer, GLOW_TEX, pose, 0, 0, half, rgb, alpha);
        pose.popPose();
    }

    // 吸收期能量光束已移交 Photon（altar_beam.fx / altar_target_beam.fx）：
    // 泛光 + UV 流动 + 宽度脉动，/photon_editor 可视化调参。手绘四边形路径删除。

    /**
     * 成品落定那一拍的冲击波：一圈金环从祭坛向外扩散并淡出，垫一层软光。
     * 窗口就是 OUTPUT_TICK → TOTAL_TICKS 那 10 tick，timer 归 -1 后自然停画。
     */
    private static void renderShockwave(PoseStack pose, MultiBufferSource buffer,
                                        AltarStructureBlockEntity be, float partialTick) {
        int timer = be.getTimer();
        if (timer < AltarStructureBlockEntity.OUTPUT_TICK) {
            return;
        }
        float span = AltarStructureBlockEntity.TOTAL_TICKS - AltarStructureBlockEntity.OUTPUT_TICK;
        float p = Mth.clamp((timer + partialTick - AltarStructureBlockEntity.OUTPUT_TICK) / span, 0.0F, 1.0F);
        float half = 0.4F + p * 3.4F;
        float alpha = 1.0F - p;
        pose.pushPose();
        pose.translate(be.getBlockPos().getX() + 0.5,
                be.getBlockPos().getY() + AltarStructureBlockEntity.ALTAR_ITEM_HEIGHT,
                be.getBlockPos().getZ() + 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        drawQuadGlow(buffer, FRAME_TEX, pose, 0, 0, half, C_BEAM, alpha * 0.85F);
        drawQuadGlow(buffer, GLOW_TEX, pose, 0, 0, half * 0.8F, C_GOLD_CORE, alpha * 0.30F);
        pose.popPose();
    }

    /**
     * 祭坛上那件目标物的缩放：从它「真正开始被吸」的那一拍（{@code absorbStart}）起线性收缩，
     * 到 {@link AltarStructureBlockEntity#ABSORB_END} 归零。
     *
     * <p>{@code absorbStart} 由服务端记录并同步 —— 起点取决于基座材料何时被吃空
     * （3 个材料的配方在 tick 120，12 个要等到 480）。写死 {@link AltarStructureBlockEntity#ABSORB_START}
     * 会造成「碎屑已经在飞、个头却还不动」的脱节。</p>
     *
     * <p>没在跑仪式、或还没开始吸时恒为 1；吸收收尾后也恒为 1（那时槽里是落盘的成品）。</p>
     */
    /**
     * 主槽目标物「飞进核心」的进度：从 {@code absorbStart} 的 0 线性走到 {@code ABSORB_END} 的 1。
     *
     * <p>和 {@link #targetScale} 拆成两个函数：缩放走平方衰减（前快后慢），位移走线性，
     * 两条曲线分开调才不会互相牵制 —— 想要「先原地缩一点再飞进去」就直接改这里。</p>
     */
    private static float targetProgress(int timer, int absorbStart, float partialTick) {
        if (timer < 0 || absorbStart < 0) {
            return 0.0F;
        }
        float t = timer + partialTick;
        if (t <= absorbStart) {
            return 0.0F;
        }
        if (t >= AltarStructureBlockEntity.ABSORB_END) {
            return 1.0F;
        }
        return Mth.clamp((t - absorbStart)
                / (float) (AltarStructureBlockEntity.ABSORB_END - absorbStart), 0.0F, 1.0F);
    }

    private static float targetScale(int timer, int absorbStart, float partialTick) {
        if (timer < 0 || absorbStart < 0) {
            return 1.0F;
        }
        float t = timer + partialTick;
        if (t >= AltarStructureBlockEntity.ABSORB_END) {
            // 吸收已收尾：槽里要么空、要么已经是落盘的成品，一律按正常大小画。
            // 少了这一条，662 之后 timer 早已越过 ABSORB_END，1-p 变负被夹成 0，成品会凭空消失。
            return 1.0F;
        }
        if (t <= absorbStart) {
            return 1.0F;
        }
        float p = Mth.clamp((t - absorbStart) / (float) (AltarStructureBlockEntity.ABSORB_END - absorbStart), 0.0F, 1.0F);
        // 开始快、后面慢：平方衰减 —— 前半程就缩掉大部分体积，后半程缓慢收尾。
        // 线性会让长跨度的吸收期「整段都在龟速变小」，看不出正在被吸。
        float remain = 1.0F - p;
        return Mth.clamp(remain * remain, 0.0F, 1.0F);
    }

    /**
     * 预告产物的缩放：从 {@link AltarStructureBlockEntity#ABSORB_END} 的 0 长到
     * {@link AltarStructureBlockEntity#OUTPUT_TICK} 的 1。
     */
    private static float pendingScale(int timer, float partialTick) {
        if (timer < 0) {
            return 0.0F;
        }
        float t = timer + partialTick;
        if (t <= AltarStructureBlockEntity.ABSORB_END) {
            return 0.0F;
        }
        float p = (t - AltarStructureBlockEntity.ABSORB_END)
                / (float) (AltarStructureBlockEntity.OUTPUT_TICK - AltarStructureBlockEntity.ABSORB_END);
        return Mth.clamp(p, 0.0F, 1.0F);
    }

    /**
     * 基座材料的缩放：下一个要被吃掉的那个在最后 {@link #PEDESTAL_SHRINK_TICKS} 拍内缩到 0，
     * 其余保持满尺寸。
     *
     * <p>「下一个被吃」由调用方扫 {@code filled} 得出（索引最小者），本方法只负责按时间算比例。</p>
     */
    private static float pedestalShrinkScale(int timer, float partialTick) {
        int next = nextConsumeTick(timer);
        if (next < 0 || next > LAST_CONSUME_TICK) {
            return 1.0F;   // 12 份材料已经吃完，后面不会再缩
        }
        float remain = next - (timer + partialTick);
        return Mth.clamp(remain / (float) PEDESTAL_SHRINK_TICKS, 0.0F, 1.0F);
    }

    /** 下一拍消耗发生在哪个 tick；返回 -1 表示仪式没在跑。 */
    private static int nextConsumeTick(int timer) {
        if (timer < 0) {
            return -1;
        }
        int rel = timer - AltarStructureBlockEntity.RUNE_START;
        if (rel <= 0) {
            return AltarStructureBlockEntity.RUNE_START;
        }
        int steps = (rel + AltarStructureBlockEntity.RUNE_STEP - 1) / AltarStructureBlockEntity.RUNE_STEP;
        return AltarStructureBlockEntity.RUNE_START + AltarStructureBlockEntity.RUNE_STEP * steps;
    }

    private static void renderSigil(PoseStack pose, MultiBufferSource buffer, AltarStructureBlockEntity be) {
        // 法阵常驻：成型后一直显示，符文全亮 + 整体旋转，不再按仪式节拍逐个点亮/淡出。
        // 合成时额外叠加脉冲波纹与仪式特效（见 clientTick / AltarPhotonEffects）。
        float t = (Util.getMillis() % 1_000_000L) / 1000.0F;
        float frameSpin = t * 9.0F;
        float coreSpin = -t * 25.7F;
        // 全局呼吸：所有辉光层共用一条慢正弦，整阵像一盏缓缓吐纳的灯
        float breathe = 0.78F + 0.22F * (float) Math.sin(t * 2.3F);

        // 常驻全亮
        float ringP = 1.0F;
        float coreP = 1.0F;
        float[] runeP = new float[AltarStructureBlockEntity.RUNE_COUNT];
        for (int k = 0; k < runeP.length; k++) {
            runeP[k] = 1.0F;
        }

        pose.pushPose();
        pose.translate(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + SIGIL_Y, be.getBlockPos().getZ() + 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));

        // 底晕：一层径向软金光垫底（ Photon 环流负责边缘的「活」感，这里不再叠多层）。
        if (ringP > 0.01F) {
            drawQuadGlow(buffer, GLOW_TEX, pose, 0, 0, SIGIL_HALF * 0.95F, C_GOLD_CORE, ringP * 0.10F * breathe);
        }

        // 外框 + 12 符文：整体同速自转。
        // 只画单层本体 —— 旧版「同图案放大 1.012×/1.03× 再叠画」在 32 格尺度下
        // 偏移被放大成肉眼可见的重影，已删除；发光感由 Photon 环流 + 泛光承担。
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(frameSpin));

        if (ringP > 0.01F) {
            drawQuad(buffer, FRAME_TEX, pose, 0, 0, SIGIL_HALF, C_GOLD_RUNE, ringP * SIGIL_BRIGHT);
        }

        for (int k = 0; k < AltarStructureBlockEntity.RUNE_COUNT; k++) {
            float v = runeP[k];
            if (v <= 0.01F) {
                continue;   // 没出现就完全不画
            }
            float e = 1.0F - (1.0F - v) * (1.0F - v);       // 先快后慢
            float pulse = v < 1.0F ? 1.0F + 0.16F * (float) Math.sin(v * Math.PI) : 1.0F;

            double th = Math.toRadians(k * 30.0);
            float cx = (float) (Math.sin(th) * RUNE_RING_R);
            float cy = (float) (Math.cos(th) * RUNE_RING_R);

            pose.pushPose();
            pose.translate(cx, cy, 0.0F);
            pose.mulPose(Axis.ZP.rotationDegrees(-k * 30.0F));
            drawQuad(buffer, RUNE_TEX[k], pose, 0.0F, 0.0F, RUNE_HALF * pulse, C_GOLD_RUNE, e * SIGIL_BRIGHT);
            pose.popPose();
        }
        pose.popPose();

        // 中心主纹：反向自转，单层本体（重影叠画已删除）
        if (coreP > 0.01F) {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(coreSpin));
            float coreHalf = CORE_HALF * (1.0F + 0.015F * (float) Math.sin(t * 1.8F));
            drawQuad(buffer, CORE_TEX, pose, 0, 0, coreHalf, C_GOLD_CORE, coreP * SIGIL_BRIGHT);
            pose.popPose();
        }

        pose.popPose();

        // 悬浮花已删除：常驻特效足够丰富，额外一朵粉花反而杂乱。

        // 基座各自的符文牌：位置固定在基座上方，亮灭和法阵上的 12 符文同一个 runeP 驱动。
        // 和"哪个基座的材料被吃掉了"无关 —— 合成时长固定，这纯粹是一条进度指示。
        renderPedestalRunes(pose, buffer, be);
    }

    /**
     * 画悬浮花的一层。
     *
     * <p>高度与透明度各自带相位偏移做正弦呼吸 —— 三层不同步才有「花开合」的错落感，
     * 同步升降会变成一整块上下平移的贴图。</p>
     *
     * @param phase   相位偏移（弧度），三层各给一个不同值
     * @param baseY   基准高度（格）
     * @param scale   相对主层的尺寸倍数
     * @param spin    自转角速度（弧度/秒，负值为反向）
     * @param rgb     颜色
     * @param opacity 基准不透明度
     */
    private static void bloomLayer(PoseStack pose, MultiBufferSource buffer,
                                   float px, float py, float pz, float now, float fade,
                                   float phase, float baseY, float scale, float spin,
                                   int rgb, float opacity) {
        float bob = baseY + 0.16F * (float) Math.sin(now * 1.6F + phase);
        float breathe = opacity * (0.82F + 0.18F * (float) Math.sin(now * 2.1F + phase));
        // 主层半宽 2.2 格，其余层按倍数缩放
        float half = 2.2F * scale;

        pose.pushPose();
        pose.translate(px, py + bob, pz);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        // rad/s → deg/s
        pose.mulPose(Axis.ZP.rotationDegrees((float) Math.toDegrees(now * spin)));
        drawQuad(buffer, CORE_TEX, pose, 0, 0, half, rgb, breathe * fade);
        pose.popPose();
    }

    /**
     * 12 个基座各自的符文牌。
     *
     * <p>竖立在基座上方、正面朝向祭坛中心 —— 玩家环顾时每块都是正对的完整符文。</p>
     *
     * <p>位置读 {@link AltarLayout}，与基座摆放、JEI 摆位图三处同源；只画真的放了基座的位置，
     * 不会出现悬空的符文字。亮灭由 {@code runeP} 驱动，和法阵的 12 符文完全同步。</p>
     */
    private static void renderPedestalRunes(PoseStack pose, MultiBufferSource buffer,
                                            AltarStructureBlockEntity be) {
        var level = be.getLevel();
        if (level == null) {
            return;
        }
        int timer = be.getTimer();
        if (timer < 0) {
            return; // 基座符文牌仅合成时显示，按节拍逐个点亮
        }
        float now = (Util.getMillis() % 1_000_000L) / 1000.0F;
        for (int k = 0; k < AltarStructureBlockEntity.RUNE_COUNT; k++) {
            float v = ramp(timer - AltarStructureBlockEntity.RUNE_START - k * AltarStructureBlockEntity.RUNE_STEP,
                    AltarStructureBlockEntity.RUNE_STEP * 2);
            if (v <= 0.01F) {
                continue;
            }
            BlockPos pos = AltarLayout.at(be.getBlockPos().above(), k);
            if (!(level.getBlockEntity(pos) instanceof AltarStructureBlockEntity)) {
                continue;
            }
            float eased = 1.0F - (1.0F - v) * (1.0F - v);
            // 符牌轻轻上下浮动，12 块各错开相位，像悬在气流里
            float bob = 0.06F * (float) Math.sin(now * 1.4F + k * 0.7F);

            // 符文牌外移：从基座中心沿「远离祭坛中心」方向退 RETREAT 格，
            // 与基座内的光柱层级错开，12 块在祭坛外围形成一圈包围。
            int dx = AltarLayout.offsetX(k);
            int dz = AltarLayout.offsetZ(k);
            float len = Mth.sqrt(dx * dx + dz * dz);
            double rx = pos.getX() + 0.5 + (dx / len) * PEDESTAL_RUNE_RETREAT;
            double rz = pos.getZ() + 0.5 + (dz / len) * PEDESTAL_RUNE_RETREAT;

            pose.pushPose();
            pose.translate(rx, pos.getY() + PEDESTAL_RUNE_Y + bob, rz);
            // 竖立的牌子，正面朝向祭坛中心；不自转、不随钟位旋转、不缩放。
            // MC 的 yaw：0 = 朝南(+Z)，90 = 朝西(-X)，180 = 朝北(-Z)，270 = 朝东(+X)。
            float yaw = (float) Math.toDegrees(Math.atan2(dx, -dz));
            // Axis.YP 是数学逆时针（+Z→+X），而 yaw 的 90° 指向 -X，符号相反
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            // 单层本体：放大叠画的辉光层在近距离是明显重影，已删除
            drawQuad(buffer, RUNE_TEX[k], pose, 0.0F, 0.0F,
                    PEDESTAL_RUNE_HALF, C_GOLD_RUNE, eased * SIGIL_BRIGHT);
            pose.popPose();
        }
    }

    /** {@code ticks} 从 0 涨到 {@code span} 时返回 0→1，越界夹紧。 */
    private static float ramp(int ticks, int span) {
        if (ticks <= 0) {
            return 0.0F;
        }
        return Math.min(1.0F, ticks / (float) span);
    }

    /**
     * 画一个贴图四边形。
     *
     * <p>顶点固定全亮（{@code FULL_BRIGHT}），颜色和透明度都由参数决定：
     * 纹样贴图本身是纯白 + alpha，染色只在这里发生。</p>
     */
    private static void drawQuad(MultiBufferSource buffer, ResourceLocation texture, PoseStack pose,
                                 float cx, float cy, float half, int rgb, float alpha) {
        drawQuadInternal(buffer, texture, pose, cx, cy, half, rgb, alpha, false);
    }

    /** 加法辉光版四边形：叠在主纹样上的一层光，只亮不挡。 */
    private static void drawQuadGlow(MultiBufferSource buffer, ResourceLocation texture, PoseStack pose,
                                     float cx, float cy, float half, int rgb, float alpha) {
        drawQuadInternal(buffer, texture, pose, cx, cy, half, rgb, alpha, true);
    }

    private static void drawQuadInternal(MultiBufferSource buffer, ResourceLocation texture, PoseStack pose,
                                         float cx, float cy, float half, int rgb, float alpha, boolean glow) {
        int a = Math.round(alpha * 255.0F);
        if (a <= 0) {
            return;
        }
        VertexConsumer vc = buffer.getBuffer(glow ? SigilRenderTypes.sigilGlow(texture) : SigilRenderTypes.sigil(texture));

        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        float[][] uv = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        float[][] local = {{-half, +half}, {-half, -half}, {+half, -half}, {+half, +half}};

        for (int i = 0; i < 4; i++) {
            vc.vertex(pose.last().pose(), cx + local[i][0], cy + local[i][1], 0.0F)
                    .color(r, g, b, a)
                    .uv(uv[i][0], uv[i][1])
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(LightTexture.FULL_BRIGHT)
                    .normal(pose.last().normal(), 0.0F, 0.0F, 1.0F)
                    .endVertex();
        }
    }
}
