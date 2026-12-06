package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.block.AltarBlockEntity;
import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlockEntity;
import net.minecraft.Util;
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
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 祭坛法阵的世界坐标渲染器。
 *
 * <h3>为什么不用 BlockEntityRenderer</h3>
 * <p>BE 渲染走 chunk 收集 + 视锥剔除两条路径，法阵又大又高，怎么调 bbox 都会翻车：
 * bbox 小 → 抬头就出视锥、法阵消失；bbox 大 → 跨 section 被重复收录、画好几遍。
 * 参考实现（FantasyEnding / Iron's Spells）都不走 BE，直接在
 * {@code RenderLevelStageEvent} 里用世界坐标画 —— 没有剔除、没有重复、距离只受渲染距离限制。</p>
 *
 * <h3>依次点亮</h3>
 * <p>第 k 个符文在 {@code charge > k} 时点亮，亮起后带一个 0.25 秒的放大 + 提亮脉冲，
 * 与网页原型一致（累积点亮，不回落）。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT)
public final class AltarSigilClient {

    /** 存活中的祭坛。WeakHashMap 保证区块卸载后不会被强引用。 */
    /** 每个祭坛的点亮动画进度，与 charge 独立。 */
    /** 每个祭坛的 {起始毫秒, 上次看到的 charge}。 */
    private static final Map<AltarBlockEntity, long[]> ANIM = new WeakHashMap<>();

    private static final Set<AltarBlockEntity> ACTIVE =
            Collections.newSetFromMap(new WeakHashMap<>());

    private static final float SIGIL_Y = 9.0F;
    private static final float SIGIL_HALF = 7.5F;
    private static final float PX_TO_BLOCK = SIGIL_HALF / 234.0F;
    private static final float RUNE_RING_R = 160.2F * PX_TO_BLOCK;
    private static final float RUNE_HALF = (78.0F * 0.5F) * PX_TO_BLOCK;

    /** 基座符文相对基座顶面的高度。 */
    private static final float PEDESTAL_RUNE_Y = 6.0F;

    /** 基座符文半宽。基座间距最小 2.83 格，取 1.30 让符文字号比法阵上的略小一圈。 */
    private static final float PEDESTAL_RUNE_HALF = 1.30F;
    private static final float CORE_HALF = (229.8F * 0.5F) * PX_TO_BLOCK;

    /** 粉红系：中心偏洋红、符文偏浅粉。 */
    private static final int C_GOLD_CORE = 0xFFD27A;
    private static final int C_GOLD_RUNE = 0xFFD27A;
    private static final int C_GOLD_DIM = 0x6B4A20;
    /** 光晕用比主体更亮的浅金：橙光晕叠在亮天空上会显得脏。 */
    private static final int C_HALO = 0xFFF2CC;

    /** 多层叠加：同尺寸、同中心，只改 alpha，避免出现"两个法阵"。 */
    private static final float STEP_SECONDS = 1.0F;
    /** 12 个全亮后保持多久，然后整轮熄灭重来。 */
    private static final float HOLD_SECONDS = 3.0F;
    /** 主体亮度：不走光照，靠这个值控制整体明暗。 */
    private static final float SIGIL_BRIGHT = 0.92F;

    private static final float[] LAYER_ALPHA = {1.00F};
    private static final float[] LAYER_SCALE = {1.00F};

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
        return new ResourceLocation(Xlvergilbaubles.MODID, "textures/block/altar/" + name + ".png");
    }

    private AltarSigilClient() {
    }

    public static void track(AltarBlockEntity be) {
        ACTIVE.add(be);
    }

    public static void untrack(AltarBlockEntity be) {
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
     * 画祭坛和 12 个基座上的物品。
     *
     * <p>物品会浮在方块上方、绕 Y 轴慢速自转，每个基座按钟位错开相位
     * （{@code k * 30°}），否则 12 个一起转看起来像一排机器。</p>
     *
     * <p>用 {@code FULL_BRIGHT} 而不是读方块光照：法阵本身就是自发光的，
     * 物品跟着一起亮才不会一半亮一半暗。</p>
     */
    private static void renderItems(PoseStack pose, MultiBufferSource buffer, AltarBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float t = (Util.getMillis() % 1_000_000L) / 1000.0F;

        // 祭坛本体上的目标物：浮在台面上方 1.1 格
        ItemStack target = be.getTarget();
        if (!target.isEmpty()) {
            pose.pushPose();
            pose.translate(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + 1.1, be.getBlockPos().getZ() + 0.5);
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
            pose.translate(p.getX() + 0.5, p.getY() + 1.05, p.getZ() + 0.5);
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
        float t = (Util.getMillis() % 1_000_000L) / 1000.0F;
        float frameSpin = t * 9.0F;
        float coreSpin = -t * 25.7F;

        // 两个状态共用一套绘制，只是每个部件拿到不同的“出现进度”：
        //   空闲 = 自由循环（放下就开始一个个亮）
        //   仪式 = 由服务端 timer 驱动，先圈、再花、再符文，最后整体反向淡出
        float ringP;
        float coreP;
        float[] runeP = new float[AltarBlockEntity.RUNE_COUNT];

        if (timer < 0) {
            long now = System.currentTimeMillis();
            long[] stamp = ANIM.computeIfAbsent(be, b -> new long[]{now});
            float cycle = AltarBlockEntity.RUNE_COUNT * STEP_SECONDS + HOLD_SECONDS;
            float elapsed = ((now - stamp[0]) / 1000.0F) % cycle;
            float anim = Math.min((float) AltarBlockEntity.RUNE_COUNT, elapsed / STEP_SECONDS);
            ringP = 1.0F;
            coreP = 1.0F;
            for (int k = 0; k < runeP.length; k++) {
                runeP[k] = Math.max(0.0F, Math.min(1.0F, anim - k));
            }
        } else if (timer >= AltarBlockEntity.FADE_START) {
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

        // 合成进行时，祭坛正上方浮一朵花：上下浮动 + 平面内自转。
        // 起点 y+2.6 保证永远在模型（最高 5.5/16 格）之上，浮动幅度 0.28 不会沉进方块。
        if (timer >= 0) {
            float now = (Util.getMillis() % 1_000_000L) / 1000.0F;
            float bob = 2.6F + 0.28F * (float) Math.sin(now * 1.6F);
            float fade = Math.min(1.0F, (float) timer / 12.0F);
            pose.pushPose();
            pose.translate(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + bob,
                    be.getBlockPos().getZ() + 0.5);
            pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(now * 22.0F));
            drawQuad(buffer, CORE_TEX, pose, 0, 0, 2.6F, C_GOLD_CORE, 0.85F * fade);
            pose.popPose();
        }

        // 基座各自的符文牌：位置固定在基座上方，亮灭和法阵上的 12 符文同一个 runeP 驱动。
        // 和"哪个基座的材料被吃掉了"无关 —— 合成时长固定，这纯粹是一条进度指示。
        renderPedestalRunes(pose, buffer, be, runeP);
    }

    /**
     * 12 个基座各自的符文牌。
     *
     * <p>竖立在基座上方、正面朝向祭坛中心 —— 玩家站在祭坛上环顾，每一块都是正对着的完整符文。</p>
     *
     * <p>位置直接读 {@link AltarLayout}，和基座摆放、JEI 摆位图三处同源。
     * 只有<b>真的放了基座</b>的位置才画，不会出现悬在空中的符文字。</p>
     *
     * <p>亮灭由 {@code runeP} 驱动，和法阵上的符文完全同步：合成开始时从北（索引 0）
     * 顺时针依次亮起，一圈亮完后统一淡出。尺寸恒定，只有透明度变化。</p>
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
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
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
     * 画一个贴图四边形，按 {@link #LAYER_ALPHA} 叠 {@value #LAYER_ALPHA} 层。
     *
     * <p>各层<b>尺寸与中心完全相同</b>，只有 alpha 不同 —— 这样叠加只会提升亮度，
     * 不会出现「缩放放大导致边缘错位、看起来像两个法阵」的问题。</p>
     */
    private static void drawQuad(MultiBufferSource buffer, ResourceLocation texture, PoseStack pose,
                                 float cx, float cy, float half, int rgb, float alpha) {
        VertexConsumer vc = buffer.getBuffer(SigilRenderTypes.sigil(texture));

        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        float[][] uv = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        float[][] local = {{-half, +half}, {-half, -half}, {+half, -half}, {+half, +half}};

        for (float layerAlpha : LAYER_ALPHA) {
            int a = Math.round(alpha * layerAlpha * 255.0F);
            if (a <= 0) {
                continue;
            }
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
}
