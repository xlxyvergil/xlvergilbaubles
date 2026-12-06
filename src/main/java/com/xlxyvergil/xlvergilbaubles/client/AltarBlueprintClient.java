package com.xlxyvergil.xlvergilbaubles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarLayout;
import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlock;
import com.xlxyvergil.xlvergilbaubles.items.AltarBlueprintItem;
import com.xlxyvergil.xlvergilbaubles.registry.XlBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * 祭坛设计图的虚影渲染。
 *
 * <p>玩家拿着 {@link AltarBlueprintItem} 走近标过记号的祭坛时，把这套祭坛需要的
 * <b>12 个基座格点</b>画成线框，已经放对基座方块的是绿框、还空着的是金色框。</p>
 *
 * <p><b>为什么只画基座、不画信标和金字塔：</b>信标金字塔是原版就有的结构，玩家照着信标
 * 自己的光柱摆就行，画出来反而在祭坛周围堆一大片线框，正好挡住最需要看的基座。
 * 祭坛本体同理 —— 玩家刚点过它，位置本来就清楚。</p>
 *
 * <p><b>为什么用线框而不是半透明方块：</b>半透明方块要自定义 {@code RenderType}，还会跟
 * 世界里的方块互相遮挡；线框不受深度写入影响、几格之外也能看清，玩家照着放方块时
 * 不会被虚影本身挡住视线。{@code LevelRenderer.renderLineBox} 的线宽固定 1 像素，正好。</p>
 *
 * <p>基准点存在 {@link BlueprintState} 里，换维度或重进存档会失效 —— 这是有意的，
 * 虚影本来就是临时参考。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, value = Dist.CLIENT)
public final class AltarBlueprintClient {

    /** 虚影只在玩家离祭坛这么近时显示。 */
    private static final double SHOW_RANGE = 24.0D;

    /** 基座格点：已经放着基座方块用绿色，还空着用金色。 */
    private static final float[] PEDESTAL_OK = {0.35F, 0.95F, 0.45F};
    private static final float[] PEDESTAL_MISSING = {1.00F, 0.78F, 0.20F};

    private AltarBlueprintClient() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        Player player = mc.player;
        if (level == null || player == null) {
            return;
        }
        // 只有手上拿着设计图才显示，避免误标记之后一直有虚影挡视线
        if (!(player.getMainHandItem().getItem() instanceof AltarBlueprintItem)
                && !(player.getOffhandItem().getItem() instanceof AltarBlueprintItem)) {
            return;
        }
        BlockPos target = BlueprintState.getTarget();
        if (target == null || !level.getBlockState(target).is(XlBlocks.ALTAR.get())) {
            // 没标记过、或标记的祭坛被拆了：直接找玩家身边的祭坛，省掉右键这一步
            target = BlueprintState.findAltarAbove(level, player.blockPosition());
            if (target == null) {
                BlueprintState.setTarget(null);
                return;
            }
        }
        if (target.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > SHOW_RANGE * SHOW_RANGE) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffer.getBuffer(RenderType.lines());

        // 与 AltarSigilClient 一致：AFTER_PARTICLES 阶段 PoseStack 仍是世界空间，
        // 需要自己减去相机位置；renderLineBox 吃的是绝对坐标。
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        drawPedestals(pose, lines, level, target);
        pose.popPose();

        buffer.endBatch(RenderType.lines());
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
