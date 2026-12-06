package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.block.AltarBlockEntity;
import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlockEntity;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 祭坛法阵的世界坐标渲染器。
 *
 * <h3>为什么不用 BlockEntityRenderer</h3>
 * <p>BE 渲染走 chunk 收集 + 视锥剔除两条路径，法阵又大又高，怎么调 bbox 都会翻车：
 * bbox 小 → 抬头就出视锥、法阵消失；bbox 大 → 跨 section 被重复收录、画好几遍。
 * 这里在 {@link RenderLevelStageEvent} 里直接用世界坐标画，没有剔除、没有重复，
 * 距离只受渲染距离限制。</p>
 *
 * <h3>依次点亮</h3>
 * <p>空闲时按固定间隔自由循环点亮；仪式中由服务端 timer 驱动，只进不退。
 * 符文亮起瞬间带一个放大 + 提亮脉冲。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code RenderLevelStageEvent} 从
 * {@code net.minecraftforge.client.event} 搬到 {@code net.neoforged.neoforge.client.event}；
 * 本工程不用 {@code @Mod.EventBusSubscriber}，监听器改由
 * {@code XlClientInit#onClientSetup} 用 {@code NeoForge.EVENT_BUS.addListener} 挂到游戏总线。
 * 1.21.1 的关卡渲染仍然是 {@link PoseStack}（{@code RenderState}/节点化渲染是 1.21.4 之后的事），
 * 所以方法体与 1.20.1 一致。</p>
 */
public final class AltarSigilClient {

    private static final Set<AltarBlockEntity> ACTIVE =
            Collections.newSetFromMap(new WeakHashMap<>());

    private static final float SIGIL_Y = 9.0F;
    private static final float SIGIL_HALF = 7.5F;
    private static final float PX_TO_BLOCK = SIGIL_HALF / 234.0F;
    private static final float RUNE_RING_R = 160.2F * PX_TO_BLOCK;
    private static final float RUNE_HALF = (78.0F * 0.5F) * PX_TO_BLOCK;

    /** 基座符文牌中心距离、基座方块底面的格数。 */
    private static final float PEDESTAL_RUNE_Y = 6.0F;

    /**
     * 基座符文半宽。
     *
     * <p>法阵上的符文半宽是 1.25（{@code 78/2 × PX_TO_BLOCK}），这里取 1.30 略大一点 ——
     * 竖牌在斜视角下会被压扁，同尺寸看着反而偏小。基座最小间距 2.83 格，1.30 不会和邻居重叠。</p>
     */
    private static final float PEDESTAL_RUNE_HALF = 1.30F;
    private static final float CORE_HALF = (229.8F * 0.5F) * PX_TO_BLOCK;

    /** 中心花与符文同色。 */
    private static final int C_GOLD_CORE = 0xFFD27A;
    /** 悬浮花主层：亮粉。 */
    private static final int C_PINK_CORE = 0xFF8FE4;
    /** 悬浮花外层：紫，铺开当底晕。 */
    private static final int C_PINK_OUTER = 0xC05CFF;
    /** 悬浮花内芯：浅粉，小而亮。 */
    private static final int C_PINK_INNER = 0xFFD9F7;
    private static final int C_GOLD_RUNE = 0xFFD27A;

    /** 主体亮度：不走光照，靠这个值控制整体明暗。 */
    private static final float SIGIL_BRIGHT = 0.92F;

    private static final ResourceLocation FRAME_TEX = tex("frame");
    private static final ResourceLocation CORE_TEX = tex("core");
    private static final ResourceLocation[] RUNE_TEX = new ResourceLocation[AltarBlockEntity.RUNE_COUNT];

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
        return Xlvergilbaubles.id("textures/block/altar/" + name + ".png");
    }

    private AltarSigilClient() {
    }

    public static void track(AltarBlockEntity be) {
        ACTIVE.add(be);
    }

    public static void untrack(AltarBlockEntity be) {
        ACTIVE.remove(be);
    }

    /** 由 {@code XlClientInit} 挂到 {@code NeoForge.EVENT_BUS}。 */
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

        for (AltarBlockEntity be : ACTIVE) {
            if (be.isRemoved() || be.getLevel() != mc.level) {
                continue;
            }
            double dx = be.getBlockPos().getX() + 0.5 - cam.x;
            double dz = be.getBlockPos().getZ() + 0.5 - cam.z;
            if (dx * dx + dz * dz > 128.0 * 128.0) {
                continue;
            }
            renderSigil(pose, buffer, be);
            renderItems(pose, buffer, be);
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
    private static void renderItems(PoseStack pose, MultiBufferSource buffer, AltarBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float t = (Util.getMillis() % 1_000_000L) / 1000.0F;

        // 祭坛本体上的目标物：和悬浮花的中心同高（1.55），视觉上就是「花托着它」
        ItemStack target = be.getTarget();
        if (!target.isEmpty()) {
            pose.pushPose();
            pose.translate(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + AltarBlockEntity.ALTAR_ITEM_HEIGHT, be.getBlockPos().getZ() + 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(t * 45.0F));
            pose.scale(0.75F, 0.75F, 0.75F);
            mc.getItemRenderer().renderStatic(target, ItemDisplayContext.GROUND,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    pose, buffer, mc.level, 0);
            pose.popPose();
        }

        // 12 个基座上的材料
        BlockPos altarPos = be.getBlockPos();
        for (int k = 0; k < AltarLayout.SLOT_COUNT; k++) {
            BlockPos p = AltarLayout.at(altarPos, k);
            if (!(mc.level.getBlockEntity(p) instanceof AltarPedestalBlockEntity pedestal)) {
                continue;
            }
            ItemStack stack = pedestal.getStored();
            if (stack.isEmpty()) {
                continue;
            }
            pose.pushPose();
            pose.translate(p.getX() + 0.5, p.getY() + AltarBlockEntity.PEDESTAL_ITEM_HEIGHT, p.getZ() + 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(t * 40.0F + k * 30.0F));
            pose.scale(0.55F, 0.55F, 0.55F);
            mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    pose, buffer, mc.level, 0);
            pose.popPose();
        }
    }

    private static void renderSigil(PoseStack pose, MultiBufferSource buffer, AltarBlockEntity be) {
        int timer = be.getTimer();
        if (timer < 0) {
            // 没在合成，一点都不画
            return;
        }
        float t = (Util.getMillis() % 1_000_000L) / 1000.0F;
        float frameSpin = t * 9.0F;
        float coreSpin = -t * 25.7F;

        // 由服务端 timer 驱动：先圈、再花、再符文，最后整体反向淡出。
        float ringP;
        float coreP;
        float[] runeP = new float[AltarBlockEntity.RUNE_COUNT];

        if (timer >= AltarBlockEntity.FADE_START) {
            float p = 1.0F - (timer - AltarBlockEntity.FADE_START)
                    / (float) (AltarBlockEntity.TOTAL_TICKS - AltarBlockEntity.FADE_START);
            ringP = coreP = p;
            for (int k = 0; k < runeP.length; k++) {
                runeP[k] = p;
            }
        } else {
            ringP = ramp(timer - AltarBlockEntity.RING_START, 20);
            coreP = ramp(timer - AltarBlockEntity.CORE_START, 20);
            for (int k = 0; k < runeP.length; k++) {
                runeP[k] = ramp(timer - AltarBlockEntity.RUNE_START - k * AltarBlockEntity.RUNE_STEP,
                        AltarBlockEntity.RUNE_STEP * 2);
            }
        }

        pose.pushPose();
        pose.translate(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + SIGIL_Y, be.getBlockPos().getZ() + 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));

        // 外框 + 12 符文：整体同速自转
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(frameSpin));

        if (ringP > 0.01F) {
            drawQuad(buffer, FRAME_TEX, pose, 0, 0, SIGIL_HALF, C_GOLD_RUNE, ringP * SIGIL_BRIGHT);
        }

        for (int k = 0; k < AltarBlockEntity.RUNE_COUNT; k++) {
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

        // 中心主纹：反向自转
        if (coreP > 0.01F) {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(coreSpin));
            drawQuad(buffer, CORE_TEX, pose, 0, 0, CORE_HALF, C_GOLD_CORE, coreP * SIGIL_BRIGHT);
            pose.popPose();
        }

        pose.popPose();

        // 合成进行时，祭坛正上方浮一层三层叠放的粉花（主层 / 外层紫晕 / 内芯）。
        // 三层尺寸、高度、转速各不相同，各自带相位偏移做上下浮动与透明度呼吸，
        // 叠起来才有「花在缓慢开合」的层次感，单层只会像一张贴纸。
        if (timer >= 0) {
            float now = (Util.getMillis() % 1_000_000L) / 1000.0F;
            float fade = Math.min(1.0F, (float) timer / 12.0F);
            float px = be.getBlockPos().getX() + 0.5F;
            float py = be.getBlockPos().getY();
            float pz = be.getBlockPos().getZ() + 0.5F;

            // 主层：亮粉，标准大小，最高不透明度，顺时针最慢
            bloomLayer(pose, buffer, px, py, pz, now, fade, 0.0F,
                    1.55F, 1.00F, 0.28F, C_PINK_CORE, 1.00F);
            // 外层：紫，1.46 倍大、压低 0.15 格、半透明、反向慢转
            bloomLayer(pose, buffer, px, py, pz, now, fade, 1.2F,
                    1.40F, 1.46F, -0.18F, C_PINK_OUTER, 0.16F);
            // 内芯：浅粉，0.52 倍小、抬高 0.20 格、反向快转
            bloomLayer(pose, buffer, px, py, pz, now, fade, 2.4F,
                    1.75F, 0.52F, -0.42F, C_PINK_INNER, 0.18F);
        }

        // 基座各自的符文牌：位置固定在基座上方，亮灭和法阵上的 12 符文同一个 runeP 驱动。
        // 和"哪个基座的材料被吃掉了"无关 —— 合成时长固定，这纯粹是一条进度指示。
        renderPedestalRunes(pose, buffer, be, runeP);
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
                                            AltarBlockEntity be, float[] runeP) {
        var level = be.getLevel();
        if (level == null) {
            return;
        }
        for (int k = 0; k < AltarBlockEntity.RUNE_COUNT; k++) {
            float v = runeP[k];
            if (v <= 0.01F) {
                continue;
            }
            BlockPos pos = AltarLayout.at(be.getBlockPos(), k);
            if (!(level.getBlockEntity(pos) instanceof AltarPedestalBlockEntity)) {
                continue;
            }
            float eased = 1.0F - (1.0F - v) * (1.0F - v);

            pose.pushPose();
            pose.translate(pos.getX() + 0.5, pos.getY() + PEDESTAL_RUNE_Y, pos.getZ() + 0.5);
            // 竖立的牌子，正面朝向祭坛中心；不自转、不随钟位旋转、不缩放。
            // MC 的 yaw：0 = 朝南(+Z)，90 = 朝西(-X)，180 = 朝北(-Z)，270 = 朝东(+X)。
            int dx = AltarLayout.offsetX(k);
            int dz = AltarLayout.offsetZ(k);
            float yaw = (float) Math.toDegrees(Math.atan2(dx, -dz));
            // Axis.YP 是数学逆时针（+Z→+X），而 yaw 的 90° 指向 -X，符号相反
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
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
     *
     * <p><b>1.21.1 迁移点</b>：{@code VertexConsumer} 的写入 API 改名了 ——
     * {@code vertex(...).color(...).uv(...).overlayCoords(...).uv2(...).normal(...).endVertex()}
     * 变成 {@code addVertex(...).setColor(...).setUv(...).setOverlay(...).setUv2(...).setNormal(...)}，
     * 且 {@code endVertex()} 已删除（每个 {@code addVertex} 就是一枚顶点）。</p>
     */
    private static void drawQuad(MultiBufferSource buffer, ResourceLocation texture, PoseStack pose,
                                 float cx, float cy, float half, int rgb, float alpha) {
        int a = Math.round(alpha * 255.0F);
        if (a <= 0) {
            return;
        }
        VertexConsumer vc = buffer.getBuffer(SigilRenderTypes.sigil(texture));

        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        float[][] uv = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        float[][] local = {{-half, +half}, {-half, -half}, {+half, -half}, {+half, +half}};

        for (int i = 0; i < 4; i++) {
            vc.addVertex(pose.last().pose(), cx + local[i][0], cy + local[i][1], 0.0F)
                    .setColor(r, g, b, a)
                    .setUv(uv[i][0], uv[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setUv2(LightTexture.FULL_BRIGHT & 0xFFFF, LightTexture.FULL_BRIGHT >>> 16);
        }
    }

    /** 供调试命令/日志用的贴图数量（保持与 {@code RUNE_TEX} 同步）。 */
    public static int textureCount() {
        return 2 + RUNE_TEX.length;
    }
}
