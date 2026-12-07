package com.xlxyvergil.xlvergilbaubles.mixin;

import com.xlxyvergil.xlvergilbaubles.block.AltarBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * 让被祭坛压住的信标仍然可以「激活」。
 *
 * <h3>为什么原版激活不了</h3>
 * <p>信标能不能用，取决于 {@code tick} 里的光柱扫描：它逐格向上找，一旦遇到
 * {@code getLightBlock(...) >= 15} 的方块就 {@code checkingBeamSections.clear()} 并中断。
 * 而 {@code levels} 只在 {@code beamSections} 非空时才由 {@code updateBase} 更新。
 * 祭坛的 {@code getLightBlock} 刻意设成 15（挡住光柱，避免它从法阵中间穿出来），
 * 于是 {@code beamSections} 永远是空的、{@code levels} 永远停在 0 ——
 * 玩家在信标 GUI 里连效果按钮都点不亮（{@code BeaconScreen} 只读 {@code menu.getLevels()}）。</p>
 *
 * <h3>这里改了什么</h3>
 * <p>只重定向两处 {@code beamSections.isEmpty()} 判定：信标正上方是祭坛时视为「光柱连通」，
 * 让 {@code levels} 能更新、效果能施加。</p>
 *
 * <p><b>光柱本身不放行</b>：{@code beamSections} 依旧是空的，渲染上看不到光柱穿过祭坛，
 * 与「祭坛挡光柱」的原始设定一致。</p>
 */
@Mixin(BeaconBlockEntity.class)
public class BeaconBlockEntityMixin {

    /**
     * 第一处（ordinal 1）：{@code if (!beamSections.isEmpty()) levels = updateBase(...)}
     *
     * <p>祭坛在上方时返回 {@code false}，让判定通过。</p>
     */
    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z", ordinal = 1)
    )
    private static boolean xlvb$updateLevelsUnderAltar(List<?> beamSections, Level level, BlockPos pos,
                                                       BlockState state, BeaconBlockEntity beacon) {
        return beamSections.isEmpty() && !xlvb$altarAbove(level, pos);
    }

    /**
     * 第二处（ordinal 2）：{@code if (levels > 0 && !beamSections.isEmpty()) applyEffects(...)}
     *
     * <p>同样放行，否则等级有了却不发效果，玩家会以为「激活了但没生效」。</p>
     */
    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z", ordinal = 2)
    )
    private static boolean xlvb$applyEffectsUnderAltar(List<?> beamSections, Level level, BlockPos pos,
                                                       BlockState state, BeaconBlockEntity beacon) {
        return beamSections.isEmpty() && !xlvb$altarAbove(level, pos);
    }

    /** 信标正上方是不是祭坛。 */
    private static boolean xlvb$altarAbove(Level level, BlockPos beaconPos) {
        return level.getBlockState(beaconPos.above()).getBlock() instanceof AltarBlock;
    }
}
