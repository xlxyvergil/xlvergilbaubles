package com.xlxyvergil.xlvergilbaubles.client.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.block.AltarBlockEntity;
import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 祭坛设计图的虚影渲染。
 *
 * <p>开启过设计图的祭坛会把 12 个基座格点画成线框：已经放对基座方块的是绿框、还空着的
 * 是金色框。<b>虚影以祭坛自身坐标为锚点</b>，玩家怎么转头、换手持、走远走近都只影响
 * 看不看得见，不影响虚影长在哪。</p>
 *
 * <h3>显示条件（全部满足才画）</h3>
 * <ol>
 *   <li>该祭坛的 {@link AltarBlockEntity#isShowBlueprint()} 为 {@code true}（右键设计图开启）；</li>
 *   <li>12 个基座还没有全部摆齐 —— 摆齐后自动隐藏，拆掉任意一个会重新出现；</li>
 *   <li>玩家离祭坛不超过 {@link #SHOW_RANGE} 格。</li>
 * </ol>
 *
 * <p><b>为什么不看玩家手持：</b>旧实现要求玩家拿着设计图才显示，结果拿着图路过别的祭坛
 * 也会亮、丢掉图虚影就没了，反而更像 bug。现在开关记在祭坛上，图只负责切换。</p>
 *
 * <p><b>为什么只画基座、不画信标和金字塔：</b>信标金字塔是原版就有的结构，玩家照着信标
 * 自己的光柱摆就行，画出来反而在祭坛周围堆一大片线框，正好挡住最需要看的基座。</p>
 *
 * <p><b>为什么用线框而不是半透明方块：</b>半透明方块要自定义 {@code RenderType}，还会跟
 * 世界里的方块互相遮挡；线框不受深度写入影响、几格之外也能看清，玩家照着放方块时
 * 不会被虚影本身挡住视线。</p>
 *
 * <p><b>1.21.1 迁移点</b>：{@code RenderLevelStageEvent} 从
 * {@code net.minecraftforge.client.event} 搬到 {@code net.neoforged.neoforge.client.event}；
 * 本工程不用 {@code @Mod.EventBusSubscriber}，监听器由
 * {@code client.XlClientInit#onClientSetup} 用 {@code NeoForge.EVENT_BUS.addListener} 挂到
 * 游戏总线（与 {@link AltarSigilClient} 同一套接法）。其余渲染调用（{@code PoseStack}、
 * {@code LevelRenderer.renderLineBox}、{@code RenderType.lines()}）在 1.21.1 未变。</p>
 */
public final class AltarBlueprintClient {

    /** 虚影只在玩家离祭坛这么近时显示。 */
    private static final double SHOW_RANGE = 64.0D;

    /** 基座格点：已经放着基座方块用绿色，还空着用金色。 */
    private static final float[] PEDESTAL_OK = {0.35F, 0.95F, 0.45F};
    private static final float[] PEDESTAL_MISSING = {1.00F, 0.78F, 0.20F};

    /**
     * 客户端在册的祭坛方块实体。
     *
     * <p>由 {@link AltarBlockEntity#setLevel} / {@link AltarBlockEntity#setRemoved()} 维护，
     * 用 {@link WeakHashMap} 兜底：方块实体被 GC 掉时不会在这里留死引用。</p>
     */
    private static final Set<AltarBlockEntity> ACTIVE =
            Collections.newSetFromMap(new WeakHashMap<>());

    private AltarBlueprintClient() {
    }

    public static void track(AltarBlockEntity altar) {
        ACTIVE.add(altar);
    }

    public static void untrack(AltarBlockEntity altar) {
        ACTIVE.remove(altar);
    }

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (ACTIVE.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        Player player = mc.player;
        if (level == null || player == null) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = null;
        VertexConsumer lines = null;

        double px = player.getX();
        double py = player.getY();
        double pz = player.getZ();
        double maxDistSq = SHOW_RANGE * SHOW_RANGE;

        for (AltarBlockEntity altar : ACTIVE) {
            if (altar.isRemoved() || altar.getLevel() != level) {
                continue;
            }
            if (!altar.isShowBlueprint()) {
                continue;
            }
            BlockPos pos = altar.getBlockPos();
            if (pos.distToCenterSqr(px, py, pz) > maxDistSq) {
                continue;
            }
            // 12 个基座全到位：不再画；标记保留，拆掉基座会重新出现
            if (AltarPedestals.allPlaced(level, pos)) {
                continue;
            }

            if (lines == null) {
                // 与 AltarSigilClient 一致：AFTER_PARTICLES 阶段 PoseStack 仍是世界空间，
                // 需要自己减去相机位置；renderLineBox 吃的是绝对坐标。
                pose.pushPose();
                pose.translate(-cam.x, -cam.y, -cam.z);
                buffer = mc.renderBuffers().bufferSource();
                lines = buffer.getBuffer(RenderType.lines());
            }
            drawPedestals(pose, lines, level, pos);
        }

        if (lines != null) {
            pose.popPose();
            buffer.endBatch(RenderType.lines());
        }
    }

    /** 12 个基座格点：该位置已经是基座方块就绿框，还没放就是金色框。 */
    private static void drawPedestals(PoseStack pose, VertexConsumer lines, Level level, BlockPos altar) {
        for (int i = 0; i < AltarLayout.SLOT_COUNT; i++) {
            BlockPos p = AltarLayout.at(altar, i);
            boolean placed = level.getBlockState(p).getBlock() instanceof AltarPedestalBlock;
            float[] c = placed ? PEDESTAL_OK : PEDESTAL_MISSING;
            // 往里收 2% 再画：不收的话线框会和相邻方块的边线完全重合，看起来像没画
            LevelRenderer.renderLineBox(pose, lines,
                    new AABB(p.getX() + 0.02D, p.getY() + 0.02D, p.getZ() + 0.02D,
                            p.getX() + 0.98D, p.getY() + 0.98D, p.getZ() + 0.98D),
                    c[0], c[1], c[2], placed ? 0.95F : 0.75F);
        }
    }
}
