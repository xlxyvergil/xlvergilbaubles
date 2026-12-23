package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.client.sound.AltarAmbientSound;

import net.minecraft.Util;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.multiplayer.ClientLevel;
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
    /** 符文环半径（格）。公开给环流特效发射器同源使用。 */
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
        // 只登记模型宿主；其余 268 个占位 BE 从不进入渲染集合。
        if (be != null && be.isRenderModel()) {
            ACTIVE.add(be);
        }
    }

    public static void untrack(AltarStructureBlockEntity be) {
        if (be != null) {
            ACTIVE.remove(be);
        }
    }

    /**
     * 退服 / 客户端世界卸载时清空宿主登记与祭坛环境音，避免旧世界的条目残留。
     * 区块卸载 / 单座祭坛被拆由 {@link AltarStructureBlockEntity#setRemoved()} 逐条 untrack。
     */
    public static void clearAll() {
        ACTIVE.clear();
        AltarAmbientSound.clearAll();
    }

    /** 世界事件里逐帧复核的宿主资格：已移除 / 旧世界 / 非宿主 / 未加载 / 已被替换的一律不画。 */
    static boolean isEligibleHost(AltarStructureBlockEntity be, ClientLevel level) {
        if (be == null || level == null || be.isRemoved() || be.getLevel() != level || !be.isRenderModel()) {
            return false;
        }
        BlockPos pos = be.getBlockPos();
        boolean loaded = level.isLoaded(pos);
        // 只有已加载时才取 BE：level.getBlockEntity 对未加载坐标不应触发任何区块加载。
        boolean attached = loaded && level.getBlockEntity(pos) == be;
        return AltarWorldRenderPlan.eligibleHost(be.isRemoved(), be.getLevel() == level,
                be.isRenderModel(), loaded, attached);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        // ① 整座模型 + 金色核心：走 AFTER_BLOCK_ENTITIES —— 与旧 BER 同一个绘制时机（不透明阶段之后、
        //    半透明地形之前），只是绕开了 BlockEntityRenderer 调度/视锥，不再受 RuOK 的 BE 数量限额影响。
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            renderModels(event);
            return;
        }
        // ② 原有发光法阵 / 悬浮物品 / 冲击波：保持在 AFTER_PARTICLES，规则与绘制顺序不变。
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
        float partialTick = event.getPartialTick();

        pose.pushPose();
        try {
            pose.translate(-cam.x, -cam.y, -cam.z);

            // 原有发光法阵 / 悬浮物品 / 冲击波：规则保持不变（128 格水平距离），
            // 不用模型包围盒裁剪，避免法阵大天幕在视野边缘被误剔。
            for (AltarStructureBlockEntity be : ACTIVE) {
                if (!isEligibleHost(be, mc.level)) {
                    continue;
                }
                double dx = be.getBlockPos().getX() + 0.5 - cam.x;
                double dz = be.getBlockPos().getZ() + 0.5 - cam.z;
                if (dx * dx + dz * dz > AltarWorldRenderPlan.MAX_RENDER_DISTANCE * AltarWorldRenderPlan.MAX_RENDER_DISTANCE) {
                    continue;
                }
                renderSigil(pose, buffer, be);
                AltarLightColumns.render(pose, buffer, be, partialTick, cam);
                renderItems(pose, buffer, be, partialTick);
                renderShockwave(pose, buffer, be, partialTick);
            }
        } finally {
            pose.popPose();
        }
        buffer.endBatch();
    }

    /**
     * 模型绘制阶段（世界渲染事件的 AFTER_BLOCK_ENTITIES）：对每个已加载宿主，按完整 AABB 做视锥 + 128 格
     * 距离裁剪，每帧至多绘制一次整座祭坛模型与金色核心。资格每帧现查，不跨帧缓存；
     * 已拆除 / 未加载 / 非宿主 / 旧世界的条目在 {@link #isEligibleHost} 里就被剔除。
     */
    private static void renderModels(RenderLevelStageEvent event) {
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
        float partialTick = event.getPartialTick();

        List<AltarStructureBlockEntity> modelHosts = AltarWorldRenderPlan.visibleHosts(
                ACTIVE,
                be -> isEligibleHost(be, mc.level),
                be -> AltarWorldRenderPlan.renderBounds(be.getBlockPos()),
                cam,
                event.getFrustum());
        if (modelHosts.isEmpty()) {
            return;
        }

        pose.pushPose();
        try {
            pose.translate(-cam.x, -cam.y, -cam.z);
            for (AltarStructureBlockEntity be : modelHosts) {
                // 与旧 BlockEntityRenderDispatcher 相同的取光方式（宿主格坐标），保留模型原有明暗。
                int light = LevelRenderer.getLightColor(mc.level, be.getBlockPos());
                AltarCoreRenderer.renderHost(be, partialTick, pose, buffer, light, OverlayTexture.NO_OVERLAY);
            }
        } finally {
            pose.popPose();
        }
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
        int timer = be.getTimer();

        // 祭坛本体上的目标物：起始悬在祭坛方块上方。
        // 基座材料吸完之后（absorbStart 起）它自己飞进金色自旋方块的中心，边飞边缩，
        // 到 ABSORB_END 缩到 0 —— 读作「被吞进核心」。这一段不发碎屑。
        // 合成在 start 那一拍就结算完毕：ABSORB_END 之前画的是被真实取走的目标物幽灵，
        // 之后核心槽里要么是空、要么是落盘的成品。
        ItemStack target = (timer >= 0 && timer < AltarStructureBlockEntity.ABSORB_END)
                ? be.getAbsorbedTarget() : be.getTarget();
        float targetScale = targetScale(timer, be.getAbsorbStartTick(), partialTick);
        if (!target.isEmpty() && targetScale > 0.01F) {
            float tp = targetProgress(timer, be.getAbsorbStartTick(), partialTick);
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
        float pendingScale = pendingScale(timer, partialTick);
        if (!pending.isEmpty() && pendingScale > 0.01F) {
            double bob = 0.05D * Math.sin(t * 2.0F);
            drawGroundGlow(pose, buffer, ix, be.getBlockPos().getY() + 2.06D, iz, 0.42F, C_GOLD_CORE, 0.16F * pendingScale);
            renderOnAltar(pose, buffer, mc, pending, ix, iy + bob, iz, spin, 0.75F * pendingScale);
        }

        // 12 个基座上的材料。
        // 材料在 start 那一拍已被真实取走，这里画的是宿主 BE 同步过来的幽灵快照；
        // 服务端 consumeAt 第 k 拍清第 k 座，所以索引最小的非空幽灵就是下一个要缩小的。
        BlockPos altarPos = be.getBlockPos().above();
        int shrinking = -1;
        if (timer >= 0) {
            for (int k = 0; k < AltarLayout.SLOT_COUNT; k++) {
                if (!be.getRitualGhost(k).isEmpty()) {
                    shrinking = k;
                    break;
                }
            }
        }
        float shrinkScale = pedestalShrinkScale(timer, partialTick, shrinking);

        for (int k = 0; k < AltarLayout.SLOT_COUNT; k++) {
            BlockPos p = AltarLayout.at(altarPos, k);
            if (!(mc.level.getBlockEntity(p) instanceof AltarStructureBlockEntity pedestal)) {
                continue;
            }
            ItemStack stack = timer >= 0 ? be.getRitualGhost(k) : pedestal.getStored();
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

    // 吸收期的横向材料光束（altar_beam）由自有效果运行时承担：泛光 + UV 流动 + 宽度脉动。
    // 竖直光柱由本渲染 pass 内的 AltarLightColumns 绘制为连续竖直柔边光带，不再走粒子 / 光束定义。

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
     * <p>「下一个被吃」由调用方扫幽灵快照得出（索引最小的非空幽灵），本方法按该幽灵的节拍
     * （{@code RUNE_START + ghostIndex × RUNE_STEP}）算剩余时间比例。</p>
     */
    private static float pedestalShrinkScale(int timer, float partialTick, int ghostIndex) {
        if (timer < 0 || ghostIndex < 0) {
            return 1.0F;
        }
        float beat = AltarStructureBlockEntity.RUNE_START
                + ghostIndex * AltarStructureBlockEntity.RUNE_STEP;
        float remain = beat - (timer + partialTick);
        return Mth.clamp(remain / (float) PEDESTAL_SHRINK_TICKS, 0.0F, 1.0F);
    }

    private static void renderSigil(PoseStack pose, MultiBufferSource buffer, AltarStructureBlockEntity be) {
        // 法阵常驻：成型后一直显示，符文全亮 + 整体旋转，不再按仪式节拍逐个点亮/淡出。
        // 合成时额外叠加脉冲波纹与仪式特效（见 clientTick / AltarFxEffects）。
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

        // 底晕：一层径向软金光垫底（环流特效负责边缘的「活」感，这里不再叠多层）。
        if (ringP > 0.01F) {
            drawQuadGlow(buffer, GLOW_TEX, pose, 0, 0, SIGIL_HALF * 0.95F, C_GOLD_CORE, ringP * 0.10F * breathe);
        }

        // 外框 + 12 符文：整体同速自转。
        // 只画单层本体 —— 旧版「同图案放大 1.012×/1.03× 再叠画」在 32 格尺度下
        // 偏移被放大成肉眼可见的重影，已删除；发光感由环流特效 + 泛光承担。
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

    /**
     * 主纹样 / 加法辉光共用。两条 RenderType 都用 {@code POSITION_TEX_COLOR}（Position → UV0 → Color），
     * 所以顶点按 位置 → UV0 → 颜色 写入；该格式不含 UV2 / overlay / 法线，不再写那几项。
     */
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

        // POSITION_TEX_COLOR 的元素顺序是 Position → UV0 → Color：BufferBuilder 只接受与格式
        // 同序的写入（乱序会被 BufferVertexConsumer 静默忽略并抛 Not filled all elements of the vertex）；
        // Oculus 把 position_tex_color 重定向到按该顺序绑属性的着色器，顺序错了 UV 与颜色会互换。
        for (int i = 0; i < 4; i++) {
            vc.vertex(pose.last().pose(), cx + local[i][0], cy + local[i][1], 0.0F)
                    .uv(uv[i][0], uv[i][1])
                    .color(r, g, b, a)
                    .endVertex();
        }
    }
}
