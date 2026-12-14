package com.xlxyvergil.xlvergilbaubles.client.fx;

import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.fx.FXHelper;
import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.fx.IEffect;
import com.lowdragmc.photon.client.gameobject.IFXObject;
import com.lowdragmc.photon.client.gameobject.emitter.Emitter;
import com.lowdragmc.photon.client.gameobject.emitter.beam.BeamEmitter;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.altar.AltarPedestals;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 祭坛仪式特效的运行时绑定 —— 效果本体全部来自 .fx 资源（{@link AltarFxAssets} 生成默认值，
 * 玩家用 {@code /photon_editor} 打开工程调参后导出同名 .fx 即生效）。
 *
 * <h3>本类只做三件事</h3>
 * <ol>
 *   <li><b>加载</b>：{@code FXHelper.getFX(xlvergilbaubles:<name>)} 读 .fx；</li>
 *   <li><b>定位</b>：把发射器原点平移到世界坐标、把局部 +Y 旋到「基座→核心」方向、
 *       按实际距离缩放初速（.fx 里按 6 格标定）；</li>
 *   <li><b>生命周期</b>：能量流每 tick {@link #keepAlive} 续命（只 reset age，
 *       不清粒子 —— {@code FXRuntime.emmit} 会 {@code particles.clear()}，
 *       每 tick 调它等于每 tick 清空所有在飞粒子，流光永远长不出来），
 *       常驻层 looping，仪式结束 / 中断 / 方块拆除时 {@link #stopAll} 清场。</li>
 * </ol>
 *
 * <p>改参数不需要动这里 —— 颜色、速率、拖尾、泛光全在 .fx 里。
 * {@code /xlvb fx reload} 清 FXHelper 缓存并重建活动效果。</p>
 */
public final class AltarPhotonEffects {

    private static final int RUNE_START = AltarStructureBlockEntity.RUNE_START;
    private static final int RUNE_STEP = AltarStructureBlockEntity.RUNE_STEP;
    private static final int ABSORB_START = AltarStructureBlockEntity.ABSORB_START;
    private static final int SHARD_END = AltarStructureBlockEntity.SHARD_END;
    private static final int ABSORB_END = AltarStructureBlockEntity.ABSORB_END;
    private static final int OUTFLOW_END = AltarStructureBlockEntity.OUTFLOW_END;
    private static final double CORE_HEIGHT = AltarStructureBlockEntity.CORE_HEIGHT;
    private static final double PEDESTAL_ITEM_HEIGHT = AltarStructureBlockEntity.PEDESTAL_ITEM_HEIGHT;
    private static final double ALTAR_ITEM_HEIGHT = AltarStructureBlockEntity.ALTAR_ITEM_HEIGHT;

    /** .fx 里能量流初速的标定距离（格）：运行时按 实际距离/6 缩放 root。 */
    private static final float STREAM_CALIBRATION_DIST = 6.0F;

    /** 每座祭坛的活动效果：key = 宿主格坐标。 */
    private static final Map<BlockPos, AltarFx> ACTIVE = new HashMap<>();

    private AltarPhotonEffects() {
    }

    private static final class AltarFx {
        FXRuntime ambient;      // 法阵常驻光效（环流/光尘/星火/光帘/底光盘/溢出/核心光晕）
        FXRuntime pulse;        // 向外扩散的脉冲波纹（仅合成时显示）
        FXRuntime pillar;       // 核心 → 法阵升腾光柱（仅合成时显示）
        FXRuntime halo;         // 核心光晕（仅核心存在的合成时显示）
        FXRuntime runeBeams;    // 12 基座光柱（合成时按节拍逐条点亮）
        final boolean[] runeLit = new boolean[12];
        final Map<BlockPos, FXRuntime> streams = new HashMap<>();
        final Map<BlockPos, FXRuntime> beams = new HashMap<>();
        FXRuntime targetBeam;
        FXRuntime outflow;      // 核心 → 祭坛的成品凝聚流光（ABSORB_END ~ OUTFLOW_END）
        int lastTick = -1;
        /** 建这套特效时用的 Level；换世界后与当前 Level 不一致即视为失效。 */
        Level level;
    }

    // ------------------------------------------------------------------
    // 入口（全部客户端线程，由 AltarStructureBlockEntity.clientTick 驱动）
    // ------------------------------------------------------------------

    /**
     * 模型/法阵的可见范围（水平 128 格，与 AltarCoreRenderer.getViewDistance 一致）。
     * 超出范围模型不渲染，常驻特效也应停（clientTick 据此 stopAll）。
     */
    public static boolean inRenderRange(BlockPos pos) {
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = pos.getX() + 0.5 - cam.x;
        double dz = pos.getZ() + 0.5 - cam.z;
        return dx * dx + dz * dz <= 128.0 * 128.0;
    }

    /**
     * 幂等启动法阵常驻光效：成型后一直显示（环流/光尘/星火/光帘/溢出/光晕）。
     * 已启动则直接返回，不重启。脉冲波纹 {@link #setPulse} 与仪式特效 {@link #tickStreams} 另行叠加。
     */
    public static void ensureAmbient(Level level, BlockPos hostPos) {
        AltarFx fx = ACTIVE.get(hostPos);
        // 换世界兜底：旧的 runtime 绑在已卸载的 Level 上，必须丢掉重建。
        if (fx != null && fx.level != level) {
            stopAll(hostPos);
            fx = null;
        }
        if (fx != null && fx.ambient != null) {
            return;
        }
        if (fx == null) {
            fx = new AltarFx();
            ACTIVE.put(hostPos, fx);
        }
        fx.level = level;
        FX def = new FX();
        addIfPresent(def, AltarFxAssets.RING);
        addIfPresent(def, AltarFxAssets.RING_INNER);
        addIfPresent(def, AltarFxAssets.RING_OUTER);
        addIfPresent(def, AltarFxAssets.SIGIL_DUST);
        addIfPresent(def, AltarFxAssets.RUNE_SPARK);
        addIfPresent(def, AltarFxAssets.VEIL);
        // 不含 SIGIL_GLOW：Horizontal 单面柔光盘俯视可见/仰视剔除，造成两向不一致，已移除
        addIfPresent(def, AltarFxAssets.EDGE_OVERFLOW);
        // 不含 PULSE_RING / PILLAR / RUNE_BEAMS / HALO：脉冲、升腾光柱、基座光柱、核心光晕均仅合成时显示
        if (def.getMainFX().objects().isEmpty()) {
            return;
        }
        FXRuntime runtime = def.createRuntime();
        runtime.getRoot().updatePos(center(hostPos, 0));
        runtime.emmit(new SimpleEffect(level));
        fx.ambient = runtime;
    }

    /** 合成时显示向外扩散的脉冲波纹；仪式结束关闭。 */
    public static void setPulse(Level level, BlockPos hostPos, boolean active) {
        AltarFx fx = ACTIVE.get(hostPos);
        if (fx == null) {
            return;
        }
        if (active) {
            if (fx.pulse == null) {
                FX def = load(AltarFxAssets.PULSE_RING);
                if (def != null) {
                    fx.pulse = def.createRuntime();
                    fx.pulse.getRoot().updatePos(center(hostPos, 0));
                    fx.pulse.emmit(new SimpleEffect(level));
                }
            }
        } else if (fx.pulse != null) {
            fx.pulse.destroy(false);
            fx.pulse = null;
        }
    }

    public static void tickStreams(Level level, BlockPos hostPos, int timer) {
        AltarFx fx = ACTIVE.get(hostPos);
        if (fx == null) {
            ensureAmbient(level, hostPos);
            fx = ACTIVE.get(hostPos);
            if (fx == null) {
                return;
            }
        }
        if (timer < fx.lastTick) {
            for (FXRuntime old : fx.streams.values()) {
                old.destroy(true);
            }
            fx.streams.clear();
            for (FXRuntime old : fx.beams.values()) {
                old.destroy(true);
            }
            fx.beams.clear();
            if (fx.targetBeam != null) {
                fx.targetBeam.destroy(true);
                fx.targetBeam = null;
            }
            if (fx.outflow != null) {
                fx.outflow.destroy(true);
                fx.outflow = null;
            }
            if (fx.pillar != null) {
                fx.pillar.destroy(true);
                fx.pillar = null;
            }
            if (fx.halo != null) {
                fx.halo.destroy(true);
                fx.halo = null;
            }
            if (fx.runeBeams != null) {
                fx.runeBeams.destroy(true);
                fx.runeBeams = null;
            }
            java.util.Arrays.fill(fx.runeLit, false);
        }
        fx.lastTick = timer;

        // ── 升腾光柱（核心 → 法阵）：合成时常驻 looping ──────────
        if (fx.pillar == null) {
            FX def = load(AltarFxAssets.PILLAR);
            if (def != null) {
                fx.pillar = def.createRuntime();
                fx.pillar.getRoot().updatePos(center(hostPos, 0));
                fx.pillar.emmit(new SimpleEffect(level));
            }
        }

        // ── 核心光晕：仅核心存在的合成时显示 ─────────────────────
        if (fx.halo == null) {
            FX def = load(AltarFxAssets.HALO);
            if (def != null) {
                fx.halo = def.createRuntime();
                fx.halo.getRoot().updatePos(center(hostPos, 0));
                fx.halo.emmit(new SimpleEffect(level));
            }
        }

        // ── 基座光柱：按符文点亮节拍（顺时针 k=0→11）逐条点亮 ──────
        if (fx.runeBeams == null) {
            FX def = load(AltarFxAssets.RUNE_BEAMS);
            if (def != null) {
                fx.runeBeams = def.createRuntime();
                fx.runeBeams.getRoot().updatePos(center(hostPos, 0));
            }
        }
        if (fx.runeBeams != null) {
            for (int k = 0; k < 12; k++) {
                if (!fx.runeLit[k] && timer >= RUNE_START + k * RUNE_STEP) {
                    IFXObject beam = fx.runeBeams.findObject("rune_beam_" + k);
                    if (beam != null) {
                        beam.emmit(new SimpleEffect(level));
                        fx.runeLit[k] = true;
                    }
                }
            }
        }

        // ── 反向输出：核心 → 祭坛的成品凝聚流光 ─────────────────
        if (timer >= ABSORB_END && timer <= OUTFLOW_END) {
            if (fx.outflow == null) {
                FX def = load(AltarFxAssets.OUTFLOW);
                if (def != null) {
                    Vector3f from = center(hostPos, CORE_HEIGHT);
                    Vector3f to = center(hostPos, ALTAR_ITEM_HEIGHT);
                    fx.outflow = def.createRuntime();
                    fx.outflow.getRoot().updatePos(from);
                    aimAndScale(fx.outflow.getRoot(), from, to);
                    fx.outflow.emmit(new SimpleEffect(level)); // 首次：挂 effect + 进粒子引擎
                }
            }
            if (fx.outflow != null) {
                keepAlive(fx.outflow);
            }
        } else if (fx.outflow != null) {
            fx.outflow.destroy(false);
            fx.outflow = null;
        }

        // 符文光柱已并入常驻 ambient（ensureAmbient 全亮），不再按节拍逐条点亮。

        if (timer < RUNE_START || timer > SHARD_END) {
            return;
        }

        Vector3f core = center(hostPos, CORE_HEIGHT);
        // 材料在 start 那一拍已被真实取走，流光只读宿主 BE 同步过来的幽灵快照
        AltarStructureBlockEntity fxHost = level.getBlockEntity(hostPos) instanceof AltarStructureBlockEntity h ? h : null;
        var filled = fxHost != null && fxHost.isRunning()
                ? AltarPedestals.ghostFilled(level, hostPos.above(), fxHost)
                : java.util.List.<AltarPedestals.Slot>of();

        // ── 能量流：整个符文期 ─────────────────────────────────
        Iterator<Map.Entry<BlockPos, FXRuntime>> it = fx.streams.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (filled.stream().noneMatch(s -> s.pos().equals(entry.getKey()))) {
                entry.getValue().destroy(false);
                it.remove();
            }
        }
        for (var slot : filled) {
            FXRuntime stream = fx.streams.get(slot.pos());
            if (stream == null) {
                FX def = load(AltarFxAssets.STREAM);
                if (def == null) {
                    continue;
                }
                Vector3f from = pedestalItemPos(slot.pos());
                stream = def.createRuntime();
                stream.getRoot().updatePos(from);
                aimAndScale(stream.getRoot(), from, core);
                stream.emmit(new SimpleEffect(level)); // 首次：挂 effect + 进粒子引擎
                fx.streams.put(slot.pos(), stream);
            }
            keepAlive(stream);
        }

        // ── 吸收光束：ABSORB_START ~ ABSORB_END ────────────────
        if (timer >= ABSORB_START && timer < ABSORB_END) {
            Iterator<Map.Entry<BlockPos, FXRuntime>> bit = fx.beams.entrySet().iterator();
            while (bit.hasNext()) {
                var entry = bit.next();
                if (filled.stream().noneMatch(s -> s.pos().equals(entry.getKey()))) {
                    entry.getValue().destroy(false);
                    bit.remove();
                }
            }
            for (var slot : filled) {
                if (!fx.beams.containsKey(slot.pos())) {
                    FXRuntime beam = spawnBeam(level, AltarFxAssets.BEAM, pedestalItemPos(slot.pos()), core);
                    if (beam != null) {
                        fx.beams.put(slot.pos(), beam);
                    }
                }
            }
            if (fx.targetBeam == null) {
                // 光柱底端向下接到祭坛台面（y≈1.0），而非悬在物品高度，视觉上 core→祭坛贯通
                fx.targetBeam = spawnBeam(level, AltarFxAssets.TARGET_BEAM, center(hostPos, 1.0), core);
            }
        } else {
            for (FXRuntime old : fx.beams.values()) {
                old.destroy(false);
            }
            fx.beams.clear();
            if (fx.targetBeam != null) {
                fx.targetBeam.destroy(false);
                fx.targetBeam = null;
            }
        }
    }

    public static void burstAbsorb(Level level, BlockPos hostPos) {
        spawnBurst(level, AltarFxAssets.BURST_ABSORB, center(hostPos, CORE_HEIGHT));
    }

    public static void burstOutput(Level level, BlockPos hostPos) {
        spawnBurst(level, AltarFxAssets.BURST_OUTPUT, center(hostPos, ALTAR_ITEM_HEIGHT));
    }

    /** 全停（含常驻法阵）：祭坛解散 / 方块拆除 / 区块卸载时用。 */
    public static void stopAll(BlockPos hostPos) {
        AltarFx fx = ACTIVE.remove(hostPos);
        if (fx == null) {
            return;
        }
        if (fx.ambient != null) {
            fx.ambient.destroy(false);
        }
        stopRitualInner(fx);
    }

    /**
     * 跨世界 / 退服时的整体重置。
     *
     * <p><b>为什么必须显式清</b>：{@link #ACTIVE} 是按 BlockPos 索引的，跨世界不会自己归零。
     * 玩家「返回标题 → 重新进入世界」（或跨维度、换存档）后，旧 {@code FXRuntime} 还挂在表里、
     * 且绑在已卸载的 {@code Level} 上；{@link #ensureAmbient} 看到 {@code fx.ambient != null}
     * 就直接返回，新世界的祭坛因此永远不重建特效 —— {@code F3+T} 也救不回来，
     * 只有 {@code /xlvb fx reload} 里的 {@code stopAll} 顺手清了它。</p>
     *
     * <p>调用点：{@code XlClientInit} 把 {@code ClientPlayerNetworkEvent.LoggingOut}
     * （返回标题 / 退服）与客户端 {@code LevelEvent.Unload}（跨维度 / 换存档）都接到这里；
     * {@link #ensureAmbient} 里的 level 校验是最后一道兜底。</p>
     */
    public static void clearAll() {
        for (BlockPos pos : ACTIVE.keySet().toArray(new BlockPos[0])) {
            stopAll(pos);
        }
        ACTIVE.clear();
        FXHelper.clearCache();
    }

    /** 仅停仪式特效（能量流/光束/反向流/脉冲），保留常驻法阵 ambient。仪式结束时用。 */
    public static void stopRitual(BlockPos hostPos) {
        AltarFx fx = ACTIVE.get(hostPos);
        if (fx == null) {
            return;
        }
        stopRitualInner(fx);
        fx.lastTick = -1;
    }

    private static void stopRitualInner(AltarFx fx) {
        for (FXRuntime stream : fx.streams.values()) {
            stream.destroy(false);
        }
        fx.streams.clear();
        for (FXRuntime beam : fx.beams.values()) {
            beam.destroy(false);
        }
        fx.beams.clear();
        if (fx.targetBeam != null) {
            fx.targetBeam.destroy(false);
            fx.targetBeam = null;
        }
        if (fx.outflow != null) {
            fx.outflow.destroy(false);
            fx.outflow = null;
        }
        if (fx.pulse != null) {
            fx.pulse.destroy(false);
            fx.pulse = null;
        }
        if (fx.pillar != null) {
            fx.pillar.destroy(false);
            fx.pillar = null;
        }
        if (fx.halo != null) {
            fx.halo.destroy(false);
            fx.halo = null;
        }
        if (fx.runeBeams != null) {
            fx.runeBeams.destroy(false);
            fx.runeBeams = null;
        }
        java.util.Arrays.fill(fx.runeLit, false);
    }

    /** /xlvb fx reload：清 FX 缓存 + 清全部活动效果（下一拍 clientTick 自动重建）。 */
    public static int reload() {
        for (BlockPos pos : ACTIVE.keySet().toArray(new BlockPos[0])) {
            stopAll(pos);
        }
        return FXHelper.clearCache();
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static FX load(String name) {
        FX fx = FXHelper.getFX(new ResourceLocation(Xlvergilbaubles.MODID, name));
        if (fx == null) {
            Xlvergilbaubles.LOGGER.warn("祭坛特效资源缺失: xlvergilbaubles:{}", name);
        }
        return fx;
    }

    /**
     * 每 tick 续命：只把 age 归零、removed 复位，让 duration=1 的非循环发射器
     * 下一拍继续发射。<b>不能</b>用 {@code FXRuntime.emmit} —— 它内部
     * {@code ParticleEmitter.reset()} 会 {@code particles.clear()}，
     * 每 tick 调一次等于把在飞的粒子和拖尾全部清空，流光永远长不出来。
     * {@code Emitter.reset()} 只清 age/memRandom/removed/velocity，不动 particles。
     */
    private static void keepAlive(FXRuntime runtime) {
        for (IFXObject obj : runtime.getObjects().values()) {
            if (obj instanceof Emitter emitter) {
                emitter.reset();
            }
        }
    }

    /** 把某个 .fx 的全部对象并入目标 FX（共享定义，createRuntime 时才拷贝）。 */
    private static void addIfPresent(FX target, String name) {
        FX fx = load(name);
        if (fx != null) {
            target.getMainFX().objects().addAll(fx.getMainFX().objects());
        }
    }

    private static FXRuntime spawnBeam(Level level, String name, Vector3f from, Vector3f to) {
        FX def = load(name);
        if (def == null) {
            return null;
        }
        FXRuntime runtime = def.createRuntime();
        runtime.getRoot().updatePos(from);
        // 覆写每条光束的 end：局部偏移 = 世界方向向量（root 无旋转，1:1）
        Vector3f end = new Vector3f(to).sub(from);
        for (IFXObject obj : runtime.getObjects().values()) {
            if (obj instanceof BeamEmitter beam) {
                beam.getConfig().getEnd().set(end);
            }
        }
        runtime.emmit(new SimpleEffect(level));
        return runtime;
    }

    private static void spawnBurst(Level level, String name, Vector3f at) {
        FX def = load(name);
        if (def == null) {
            return;
        }
        FXRuntime runtime = def.createRuntime();
        runtime.getRoot().updatePos(at);
        runtime.emmit(new SimpleEffect(level));
    }

    private static Vector3f center(BlockPos hostPos, double h) {
        return new Vector3f(hostPos.getX() + 0.5F, (float) (hostPos.getY() + h), hostPos.getZ() + 0.5F);
    }

    private static Vector3f pedestalItemPos(BlockPos pedestal) {
        return new Vector3f(pedestal.getX() + 0.5F,
                (float) (pedestal.getY() + PEDESTAL_ITEM_HEIGHT),
                pedestal.getZ() + 0.5F);
    }

    /**
     * 把 root 的局部 +Y 对准 from→to，并按距离缩放。
     *
     * <p>缩放是等比的：.fx 里初速按 6 格标定，实际 6.3 格就放大 1.05 倍 ——
     * 速度、出发点散布、拖尾宽度一起跟着走，轨迹形状不变。</p>
     */
    private static void aimAndScale(IFXObject root, Vector3f from, Vector3f to) {
        Vector3f dir = new Vector3f(to).sub(from);
        float dist = dir.length();
        if (dist < 1.0E-4F) {
            return;
        }
        root.updateRotation(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), dir.normalize()));
        float s = dist / STREAM_CALIBRATION_DIST;
        root.updateScale(new Vector3f(s, s, s));
    }

    /** 最小 IEffect：只提供 level；生命周期由本类管理，tick/frame 用接口默认空实现。 */
    private record SimpleEffect(Level level) implements IEffect {
        @Override
        public Level getLevel() {
            return level;
        }
    }
}