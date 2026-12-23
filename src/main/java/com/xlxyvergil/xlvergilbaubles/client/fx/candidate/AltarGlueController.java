package com.xlxyvergil.xlvergilbaubles.client.fx.candidate;

import com.xlxyvergil.tcclib.client.fx.api.FxComponentHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxComponentState;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxHostKey;
import com.xlxyvergil.tcclib.client.fx.api.FxQuat;
import com.xlxyvergil.tcclib.client.fx.api.FxStopMode;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.client.fx.api.FxWorldId;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;
import com.xlxyvergil.tcclib.fx.contract.shard.fxservice.FxClientModule;
import com.xlxyvergil.tcclib.fx.contract.shard.fxstream.FxColumnStream;
import com.xlxyvergil.xlvergilbaubles.fx.contract.shard.altarambient.AltarAmbientDefinitions;
import com.xlxyvergil.xlvergilbaubles.fx.contract.shard.altarritual.AltarRitualDefinitions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Pure-Java candidate glue between XLVB's existing altar FX facade calls and TCCLib's shared
 * client FX service. No Minecraft/GL class is referenced here, so the exact same source drives
 * both MC lines and is exercised by a real-service CPU regression. The Minecraft facade
 * ({@code AltarFxEffects}) only resolves the actual client world/level identity, reads the same
 * ghost snapshot the old binding read, and forwards here on the client thread.
 *
 * <p>Ownership: everything lives in the single {@code xlvb:altar} {@link FxClientModule} on the
 * shared {@code FxClientRuntime}/{@code FxClientService}; this class never ticks or reloads the
 * kernel itself. The module's clear listener drops the cached host table whenever the service
 * performs a whole-service cleanup (client level identity/dimension change, unload/logout,
 * resource reload, close).</p>
 *
 * <p>Host keys (all owned by this module; none collides with the workbench host kinds):</p>
 * <ul>
 *   <li>{@code xlvb_altar_structure} at the actual altar structure origin: the seven ambient
 *       layers, pulse ring, candidate pillar stream, halo, rune beams and target beam. Its host
 *       transform is the old Photon root at the host block centre/bottom, which is what all LOCAL
 *       layers and the anchored WORLD layers expect;</li>
 *   <li>{@code xlvb_altar_pedestal} at the real pedestal block position: that pedestal's
 *       {@code altar_stream} and {@code altar_beam}. One key per pedestal is required because the
 *       shared service owns one instance per (host key, effect id) and the old binding had one
 *       stream/beam runtime per occupied pedestal;</li>
 *   <li>{@code xlvb_altar_outflow} at the altar origin: the reverse outflow needs its own
 *       root translation/rotation/scale (deep-space aim + distance/6 scale) and must not move the
 *       LOCAL ambient layers sharing the origin key;</li>
 *   <li>{@code xlvb_altar_burst_absorb}/{@code xlvb_altar_burst_output}: one-shot bursts at the
 *       core and at the altar item height.</li>
 * </ul>
 *
 * <p>Timing is a literal transcription of the old {@code AltarPhotonEffects} binding: ambient
 * always; ritual only while timer >= 0; pulse while ritual; pillar/halo created on the first
 * ritual tick; rune beam k lights at RUNE_START + k*RUNE_STEP; pedestal streams only while
 * RUNE_START <= timer <= SHARD_END for ghosts still filled; outflow only for ABSORB_END <= timer
 * <= OUTFLOW_END; absorb/target beams only for ABSORB_START <= timer < ABSORB_END (the target
 * beam and any per-pedestal beams are intentionally left alone after the original early return at
 * timer > SHARD_END until stopRitual/restart, exactly like the old code); bursts are fired once by
 * the existing client edge detector. Nothing dormant is force-started.</p>
 *
 * <p>Legacy keep-alive: Photon 1.x {@code altar_stream}/{@code altar_outflow} are authored
 * duration=1, looping=false and the old binding reset the emitter every active tick. The shared
 * kernel exposes no age-reset call, so the same public lifecycle is expressed with
 * {@code component.stop(RESIDUAL_FADE); component.start();} in the same tick before the single
 * service tick: start() re-runs the emitter's start reset (age/t/motion accumulator) without
 * clearing already-born particles, so emission continues across the whole original window while
 * residuals keep flying. Modern authored looping=true needs no keep-alive. All normal ritual
 * stops use RESIDUAL_FADE; hard cleanup (out of range/removal/unload/close) uses HARD_DISCARD per
 * owned host key, including residual instances still tracked by the module.</p>
 */
public final class AltarGlueController {

    public static final String MODULE_ID = "xlvb:altar";
    public static final String HOST_KIND_ORIGIN = "xlvb_altar_structure";
    public static final String HOST_KIND_PEDESTAL = "xlvb_altar_pedestal";
    public static final String HOST_KIND_OUTFLOW = "xlvb_altar_outflow";
    public static final String HOST_KIND_BURST_ABSORB = "xlvb_altar_burst_absorb";
    public static final String HOST_KIND_BURST_OUTPUT = "xlvb_altar_burst_output";

    // Mirrors of AltarStructureBlockEntity's public timing/height constants (kept numeric so this
    // controller stays free of Minecraft classes; the regression test cross-checks the source values).
    public static final int RUNE_START = 40;
    public static final int RUNE_STEP = 40;
    public static final int ABSORB_START = 520;
    public static final int SHARD_END = 600;
    public static final int STREAM_TRAVEL_TICKS = 17;
    public static final int ABSORB_END = 617;
    public static final int OUTFLOW_END = 650;
    public static final int OUTPUT_TICK = 667;
    public static final int TOTAL_TICKS = 677;
    public static final double CORE_HEIGHT = 4.5D;
    public static final double PEDESTAL_ITEM_HEIGHT = 1.05D;
    public static final double ALTAR_ITEM_HEIGHT = 2.55D;
    /** Old Photon energy-stream calibration distance: root scale = actual distance / 6. */
    public static final float STREAM_CALIBRATION_DIST = 6.0F;

    private static final FxVec3 ONE = new FxVec3(1f, 1f, 1f);
    private static final FxTransform IDENTITY = new FxTransform(FxVec3.ZERO, FxQuat.IDENTITY, ONE);

    private final FxClientModule module;
    private final boolean legacy;
    private final LinkedHashMap<Pos, AltarState> states = new LinkedHashMap<>();

    public AltarGlueController(FxClientModule module, FxKernelProfile profile) {
        this.module = Objects.requireNonNull(module, "module");
        this.legacy = Objects.requireNonNull(profile, "profile").isLegacy();
    }

    public FxClientModule module() {
        return module;
    }

    public boolean legacyKeepAlive() {
        return legacy;
    }

    /** Number of altar hosts currently tracked in this world generation. */
    public int trackedHosts() {
        return states.size();
    }

    /** Plain position carrier for one visible pedestal ghost (the real pedestal block position). */
    public record GhostPedestal(long x, long y, long z) {
    }

    private record Pos(long x, long y, long z) {
    }

    private static final class AltarState {
        final FxHostKey origin;
        final FxHostKey outflowKey;
        final FxHostKey burstAbsorbKey;
        final FxHostKey burstOutputKey;
        final LinkedHashMap<Pos, FxHostKey> pedestalKeys = new LinkedHashMap<>();
        final LinkedHashMap<Pos, FxHostKey> activeStreams = new LinkedHashMap<>();
        final LinkedHashMap<Pos, FxHostKey> activeBeams = new LinkedHashMap<>();
        final boolean[] runeLit = new boolean[AltarRitualDefinitions.RUNE_BEAM_COUNT];
        int lastTick = -1;
        boolean pulse;
        boolean pillar;
        boolean halo;
        boolean runes;
        boolean outflow;
        boolean targetBeam;
        long burstAbsorbCount;
        long burstOutputCount;

        AltarState(FxWorldId world, long x, long y, long z) {
            this.origin = new FxHostKey(world, HOST_KIND_ORIGIN, x, y, z);
            this.outflowKey = new FxHostKey(world, HOST_KIND_OUTFLOW, x, y, z);
            this.burstAbsorbKey = new FxHostKey(world, HOST_KIND_BURST_ABSORB, x, y, z);
            this.burstOutputKey = new FxHostKey(world, HOST_KIND_BURST_OUTPUT, x, y, z);
        }
    }

    // ------------------------------------------------------------------ module-scope notifications

    /** Called by the module for every whole-service cleanup; cached host table is stale afterwards. */
    public void onModuleCleared() {
        states.clear();
    }

    // ------------------------------------------------------------------ facade entries

    /** Idempotent ambient start at the old root (host block centre, bottom). */
    public void ensureAmbient(FxWorldId world, long hx, long hy, long hz) {
        Objects.requireNonNull(world, "world");
        AltarState st = state(world, hx, hy, hz);
        FxHostKey origin = st.origin;
        for (String name : AltarAmbientDefinitions.names()) {
            module.ensure(origin, AltarRitualDefinitions.id(name));
        }
        module.setHostTransform(origin, root(hx, hy, hz));
        for (String name : AltarAmbientDefinitions.names()) {
            FxEffectHandle h = module.find(origin, AltarRitualDefinitions.id(name)).orElse(null);
            if (h != null && h.component(h.componentIds().get(0)).state() != FxComponentState.ACTIVE) {
                module.startEffect(origin, AltarRitualDefinitions.id(name));
            }
        }
    }

    /** Old setPulse(active): pulse ring exists only while active; normal stop uses residual fade. */
    public void setPulse(FxWorldId world, long hx, long hy, long hz, boolean active) {
        AltarState st = states.get(new Pos(hx, hy, hz));
        if (st == null || !st.origin.world().equals(world)) return;
        FxEffectId id = AltarRitualDefinitions.id(AltarRitualDefinitions.PULSE_RING);
        if (active) {
            if (!st.pulse) {
                module.ensure(st.origin, id);
                module.setHostTransform(st.origin, root(hx, hy, hz));
                module.startEffect(st.origin, id);
                st.pulse = true;
            }
        } else if (st.pulse) {
            module.stopEffect(st.origin, id, FxStopMode.RESIDUAL_FADE);
            st.pulse = false;
        }
    }

    /**
     * Old tickStreams(level, hostPos, timer), transcribed condition-for-condition. The ghost
     * supplier is evaluated only at the point the old binding evaluated ghostFilled (after the
     * outflow window and the original early return).
     */
    public void tickStreams(FxWorldId world, long hx, long hy, long hz, int timer, Supplier<List<GhostPedestal>> ghostSource) {
        Pos pos = new Pos(hx, hy, hz);
        AltarState st = states.get(pos);
        if (st == null || !st.origin.world().equals(world)) {
            ensureAmbient(world, hx, hy, hz);
            st = states.get(pos);
            if (st == null) return;
        }
        if (timer < st.lastTick) {
            // Old timer < lastTick reset: destroy(true) streams/beams/target/outflow/pillar/halo/runes; pulse untouched.
            hardResetRitual(st);
        }
        st.lastTick = timer;
        module.setHostTransform(st.origin, root(hx, hy, hz));

        FxVec3 core = center(hx, hy, hz, CORE_HEIGHT);
        FxEffectId pillarId = AltarRitualDefinitions.id(AltarRitualDefinitions.PILLAR);

        // ── rising vertical pillar (candidate: shared continuous stream, core -> sigil top) ──
        if (!st.pillar) {
            module.ensure(st.origin, pillarId);
            module.setAnchor(st.origin, AltarCandidateDefinitions.PILLAR_STREAM_ANCHOR, core);
            module.startEffect(st.origin, pillarId);
            st.pillar = true;
        }

        // ── core halo: only during crafting ──
        FxEffectId haloId = AltarRitualDefinitions.id(AltarRitualDefinitions.HALO);
        if (!st.halo) {
            module.ensure(st.origin, haloId);
            module.startEffect(st.origin, haloId);
            st.halo = true;
        }

        // ── twelve independent pedestal rune beams, lit clockwise at the authored beat ──
        FxEffectId runeId = AltarRitualDefinitions.id(AltarRitualDefinitions.RUNE_BEAMS);
        if (!st.runes) {
            module.ensure(st.origin, runeId);
            FxVec3 rootOrigin = new FxVec3(hx + 0.5F, (float) hy, hz + 0.5F);
            for (int k = 0; k < AltarRitualDefinitions.RUNE_BEAM_COUNT; k++) {
                FxVec3 so = AltarRitualDefinitions.runeBeamSourceOffset(k);
                FxVec3 de = AltarRitualDefinitions.runeBeamDestinationOffset(k);
                module.setAnchor(st.origin, AltarRitualDefinitions.runeBeamSourceAnchor(k),
                        new FxVec3(rootOrigin.x() + so.x(), rootOrigin.y() + so.y(), rootOrigin.z() + so.z()));
                module.setAnchor(st.origin, AltarRitualDefinitions.runeBeamDestinationAnchor(k),
                        new FxVec3(rootOrigin.x() + de.x(), rootOrigin.y() + de.y(), rootOrigin.z() + de.z()));
            }
            st.runes = true;
        }
        for (int k = 0; k < AltarRitualDefinitions.RUNE_BEAM_COUNT; k++) {
            if (!st.runeLit[k] && timer >= RUNE_START + k * RUNE_STEP) {
                module.ensure(st.origin, runeId);
                module.startComponent(st.origin, runeId, AltarRitualDefinitions.RUNE_BEAM_COMPONENT_PREFIX + k);
                st.runeLit[k] = true;
            }
        }

        // ── reverse output stream: core -> altar, ABSORB_END .. OUTFLOW_END, aimed+scaled root ──
        FxEffectId outflowId = AltarRitualDefinitions.id(AltarRitualDefinitions.OUTFLOW);
        if (timer >= ABSORB_END && timer <= OUTFLOW_END) {
            FxVec3 from = core;
            FxVec3 to = center(hx, hy, hz, ALTAR_ITEM_HEIGHT);
            if (!st.outflow) {
                module.ensure(st.outflowKey, outflowId);
                st.outflow = true;
            }
            module.setHostTransform(st.outflowKey, aimTransform(from, to));
            FxEffectHandle h = module.ensure(st.outflowKey, outflowId);
            if (legacy) {
                keepAlive(h);
            } else if (h.component(h.componentIds().get(0)).state() != FxComponentState.ACTIVE) {
                module.startEffect(st.outflowKey, outflowId);
            }
        } else if (st.outflow) {
            module.stopEffect(st.outflowKey, outflowId, FxStopMode.RESIDUAL_FADE);
            st.outflow = false;
        }

        // ── original early return (modern additionally closes its looping streams here) ──
        if (timer < RUNE_START || timer > SHARD_END) {
            if (!legacy) {
                FxEffectId streamId = AltarRitualDefinitions.id(AltarRitualDefinitions.STREAM);
                for (FxHostKey pk : new ArrayList<>(st.activeStreams.values())) {
                    module.stopEffect(pk, streamId, FxStopMode.RESIDUAL_FADE);
                }
                st.activeStreams.clear();
            }
            return;
        }

        List<GhostPedestal> ghosts = ghostSource == null ? List.of() : ghostSource.get();
        if (ghosts == null) ghosts = List.of();
        Set<Pos> filled = new LinkedHashSet<>();
        for (GhostPedestal g : ghosts) filled.add(new Pos(g.x(), g.y(), g.z()));

        // ── energy streams: pedestal item -> core, one independent instance per visible ghost ──
        FxEffectId streamId = AltarRitualDefinitions.id(AltarRitualDefinitions.STREAM);
        for (Map.Entry<Pos, FxHostKey> entry : new ArrayList<>(st.activeStreams.entrySet())) {
            if (!filled.contains(entry.getKey())) {
                module.stopEffect(entry.getValue(), streamId, FxStopMode.RESIDUAL_FADE);
                st.activeStreams.remove(entry.getKey());
            }
        }
        for (GhostPedestal g : ghosts) {
            Pos slot = new Pos(g.x(), g.y(), g.z());
            FxHostKey pk = pedestalKey(st, slot);
            FxVec3 from = pedestalItemPos(g);
            module.ensure(pk, streamId);
            module.setHostTransform(pk, aimTransform(from, core));
            FxEffectHandle h = module.ensure(pk, streamId);
            if (legacy) {
                keepAlive(h);
            } else if (h.component(h.componentIds().get(0)).state() != FxComponentState.ACTIVE) {
                module.startEffect(pk, streamId);
            }
            st.activeStreams.put(slot, pk);
        }

        // ── absorb beams: ABSORB_START .. ABSORB_END, per still-visible ghost plus the target beam ──
        FxEffectId beamId = AltarRitualDefinitions.id(AltarRitualDefinitions.BEAM);
        FxEffectId targetId = AltarRitualDefinitions.id(AltarRitualDefinitions.TARGET_BEAM);
        if (timer >= ABSORB_START && timer < ABSORB_END) {
            for (Map.Entry<Pos, FxHostKey> entry : new ArrayList<>(st.activeBeams.entrySet())) {
                if (!filled.contains(entry.getKey())) {
                    module.stopEffect(entry.getValue(), beamId, FxStopMode.RESIDUAL_FADE);
                    st.activeBeams.remove(entry.getKey());
                }
            }
            for (GhostPedestal g : ghosts) {
                Pos slot = new Pos(g.x(), g.y(), g.z());
                FxHostKey pk = pedestalKey(st, slot);
                if (!st.activeBeams.containsKey(slot)) {
                    module.ensure(pk, beamId);
                    module.setAnchor(pk, AltarRitualDefinitions.ANCHOR_BEAM_SOURCE, pedestalItemPos(g));
                    module.setAnchor(pk, AltarRitualDefinitions.ANCHOR_BEAM_DESTINATION, core);
                    module.startEffect(pk, beamId);
                    st.activeBeams.put(slot, pk);
                }
            }
            if (!st.targetBeam) {
                module.ensure(st.origin, targetId);
                module.setAnchor(st.origin, AltarRitualDefinitions.ANCHOR_TARGET_BEAM_SOURCE, center(hx, hy, hz, 1.0D));
                module.setAnchor(st.origin, AltarRitualDefinitions.ANCHOR_TARGET_BEAM_DESTINATION, core);
                module.startEffect(st.origin, targetId);
                st.targetBeam = true;
            }
        } else {
            for (FxHostKey pk : st.activeBeams.values()) {
                module.stopEffect(pk, beamId, FxStopMode.RESIDUAL_FADE);
            }
            st.activeBeams.clear();
            if (st.targetBeam) {
                module.stopEffect(st.origin, targetId, FxStopMode.RESIDUAL_FADE);
                st.targetBeam = false;
            }
        }
    }

    /** One-shot absorb burst at the core (existing prevClientTimer edge detector calls this once). */
    public void burstAbsorb(FxWorldId world, long hx, long hy, long hz) {
        Objects.requireNonNull(world, "world");
        AltarState st = state(world, hx, hy, hz);
        FxEffectId id = AltarRitualDefinitions.id(AltarRitualDefinitions.BURST_ABSORB);
        module.ensure(st.burstAbsorbKey, id);
        module.setHostTransform(st.burstAbsorbKey, pose(center(hx, hy, hz, CORE_HEIGHT)));
        module.startEffect(st.burstAbsorbKey, id);
        st.burstAbsorbCount++;
    }

    /** One-shot output burst at the altar item height. */
    public void burstOutput(FxWorldId world, long hx, long hy, long hz) {
        Objects.requireNonNull(world, "world");
        AltarState st = state(world, hx, hy, hz);
        FxEffectId id = AltarRitualDefinitions.id(AltarRitualDefinitions.BURST_OUTPUT);
        module.ensure(st.burstOutputKey, id);
        module.setHostTransform(st.burstOutputKey, pose(center(hx, hy, hz, ALTAR_ITEM_HEIGHT)));
        module.startEffect(st.burstOutputKey, id);
        st.burstOutputCount++;
    }

    /** Old stopRitual: normal residual stop of every ritual layer, keeping the seven ambient layers. */
    public void stopRitual(long hx, long hy, long hz) {
        AltarState st = states.get(new Pos(hx, hy, hz));
        if (st == null) return;
        stopRitualInner(st);
        st.lastTick = -1;
    }

    /** Old stopAll: hard discard every handle this altar owns (including residuals) and forget the host. */
    public boolean stopAll(long hx, long hy, long hz) {
        AltarState st = states.remove(new Pos(hx, hy, hz));
        if (st == null) return false;
        hardStopAll(st);
        return true;
    }

    /** Module-scoped whole-altar clear; other modules on the shared service are untouched by the module. */
    public int clearAll() {
        int n = states.size();
        module.stopAll(FxStopMode.HARD_DISCARD);
        states.clear();
        return n;
    }

    /**
     * Candidate {@code /xlvb fx reload}: hard-stop all altar hosts, then publish the rebuilt
     * candidate table through the module's own definition swap (no-op if definitions are
     * unchanged). Returns the number of altar definitions now registered on the module.
     */
    public int reload(List<FxEffectDefinition> rebuilt) {
        module.stopAll(FxStopMode.HARD_DISCARD);
        states.clear();
        module.replaceDefinitions(rebuilt);
        return module.definitions().size();
    }

    /** Debug/diagnostic view: all host keys currently owned by the given altar origin position. */
    public List<FxHostKey> ownedKeys(long hx, long hy, long hz) {
        AltarState st = states.get(new Pos(hx, hy, hz));
        List<FxHostKey> out = new ArrayList<>();
        if (st == null) return out;
        out.add(st.origin);
        out.add(st.outflowKey);
        out.add(st.burstAbsorbKey);
        out.add(st.burstOutputKey);
        out.addAll(st.pedestalKeys.values());
        return out;
    }

    /** Diagnostic counters: how many one-shot bursts this altar has fired in the current generation. */
    public long burstAbsorbCount(long hx, long hy, long hz) {
        AltarState st = states.get(new Pos(hx, hy, hz));
        return st == null ? 0L : st.burstAbsorbCount;
    }

    public long burstOutputCount(long hx, long hy, long hz) {
        AltarState st = states.get(new Pos(hx, hy, hz));
        return st == null ? 0L : st.burstOutputCount;
    }

    // ------------------------------------------------------------------ internals

    private AltarState state(FxWorldId world, long hx, long hy, long hz) {
        Pos pos = new Pos(hx, hy, hz);
        AltarState st = states.get(pos);
        if (st != null && !st.origin.world().equals(world)) {
            hardStopAll(st);
            states.remove(pos);
            st = null;
        }
        if (st == null) {
            st = new AltarState(world, hx, hy, hz);
            states.put(pos, st);
        }
        return st;
    }

    private static FxHostKey pedestalKey(AltarState st, Pos slot) {
        return st.pedestalKeys.computeIfAbsent(slot,
                p -> new FxHostKey(st.origin.world(), HOST_KIND_PEDESTAL, p.x(), p.y(), p.z()));
    }

    private void stopRitualInner(AltarState st) {
        FxEffectId streamId = AltarRitualDefinitions.id(AltarRitualDefinitions.STREAM);
        FxEffectId beamId = AltarRitualDefinitions.id(AltarRitualDefinitions.BEAM);
        for (FxHostKey pk : st.activeStreams.values()) {
            module.stopEffect(pk, streamId, FxStopMode.RESIDUAL_FADE);
        }
        st.activeStreams.clear();
        for (FxHostKey pk : st.activeBeams.values()) {
            module.stopEffect(pk, beamId, FxStopMode.RESIDUAL_FADE);
        }
        st.activeBeams.clear();
        if (st.targetBeam) {
            module.stopEffect(st.origin, AltarRitualDefinitions.id(AltarRitualDefinitions.TARGET_BEAM), FxStopMode.RESIDUAL_FADE);
            st.targetBeam = false;
        }
        if (st.outflow) {
            module.stopEffect(st.outflowKey, AltarRitualDefinitions.id(AltarRitualDefinitions.OUTFLOW), FxStopMode.RESIDUAL_FADE);
            st.outflow = false;
        }
        if (st.pulse) {
            module.stopEffect(st.origin, AltarRitualDefinitions.id(AltarRitualDefinitions.PULSE_RING), FxStopMode.RESIDUAL_FADE);
            st.pulse = false;
        }
        if (st.pillar) {
            module.stopEffect(st.origin, AltarRitualDefinitions.id(AltarRitualDefinitions.PILLAR), FxStopMode.RESIDUAL_FADE);
            st.pillar = false;
        }
        if (st.halo) {
            module.stopEffect(st.origin, AltarRitualDefinitions.id(AltarRitualDefinitions.HALO), FxStopMode.RESIDUAL_FADE);
            st.halo = false;
        }
        if (st.runes) {
            module.stopEffect(st.origin, AltarRitualDefinitions.id(AltarRitualDefinitions.RUNE_BEAMS), FxStopMode.RESIDUAL_FADE);
            st.runes = false;
        }
        Arrays.fill(st.runeLit, false);
    }

    /** Old timer<lastTick restart: hard-discard every ritual layer (not pulse, not ambient, not bursts). */
    private void hardResetRitual(AltarState st) {
        FxEffectId streamId = AltarRitualDefinitions.id(AltarRitualDefinitions.STREAM);
        FxEffectId beamId = AltarRitualDefinitions.id(AltarRitualDefinitions.BEAM);
        for (FxHostKey pk : st.activeStreams.values()) {
            module.stopEffect(pk, streamId, FxStopMode.HARD_DISCARD);
        }
        st.activeStreams.clear();
        for (FxHostKey pk : st.activeBeams.values()) {
            module.stopEffect(pk, beamId, FxStopMode.HARD_DISCARD);
        }
        st.activeBeams.clear();
        if (st.targetBeam) {
            module.stopEffect(st.origin, AltarRitualDefinitions.id(AltarRitualDefinitions.TARGET_BEAM), FxStopMode.HARD_DISCARD);
            st.targetBeam = false;
        }
        if (st.outflow) {
            module.stopEffect(st.outflowKey, AltarRitualDefinitions.id(AltarRitualDefinitions.OUTFLOW), FxStopMode.HARD_DISCARD);
            st.outflow = false;
        }
        if (st.pillar) {
            module.stopEffect(st.origin, AltarRitualDefinitions.id(AltarRitualDefinitions.PILLAR), FxStopMode.HARD_DISCARD);
            st.pillar = false;
        }
        if (st.halo) {
            module.stopEffect(st.origin, AltarRitualDefinitions.id(AltarRitualDefinitions.HALO), FxStopMode.HARD_DISCARD);
            st.halo = false;
        }
        if (st.runes) {
            module.stopEffect(st.origin, AltarRitualDefinitions.id(AltarRitualDefinitions.RUNE_BEAMS), FxStopMode.HARD_DISCARD);
            st.runes = false;
        }
        Arrays.fill(st.runeLit, false);
    }

    private void hardStopAll(AltarState st) {
        module.stopHost(st.origin, FxStopMode.HARD_DISCARD);
        module.stopHost(st.outflowKey, FxStopMode.HARD_DISCARD);
        module.stopHost(st.burstAbsorbKey, FxStopMode.HARD_DISCARD);
        module.stopHost(st.burstOutputKey, FxStopMode.HARD_DISCARD);
        for (FxHostKey pk : st.pedestalKeys.values()) {
            module.stopHost(pk, FxStopMode.HARD_DISCARD);
        }
    }

    /**
     * Legacy keep-alive for authored duration=1 / looping=false emitters: the public component
     * stop(RESIDUAL_FADE)+start() pair in the same client tick re-runs the emitter's start reset
     * (age/t removed accumulator, same as old Emitter.reset()) without touching live particles.
     */
    private static void keepAlive(FxEffectHandle h) {
        FxComponentHandle c = h.component(h.componentIds().get(0));
        c.stop(FxStopMode.RESIDUAL_FADE);
        c.start();
    }

    private static FxTransform root(long hx, long hy, long hz) {
        return new FxTransform(new FxVec3(hx + 0.5F, (float) hy, hz + 0.5F), FxQuat.IDENTITY, ONE);
    }

    private static FxTransform pose(FxVec3 at) {
        return new FxTransform(at, FxQuat.IDENTITY, ONE);
    }

    static FxVec3 center(long hx, long hy, long hz, double h) {
        return new FxVec3(hx + 0.5F, (float) (hy + h), hz + 0.5F);
    }

    static FxVec3 pedestalItemPos(GhostPedestal g) {
        return new FxVec3(g.x() + 0.5F, (float) (g.y() + PEDESTAL_ITEM_HEIGHT), g.z() + 0.5F);
    }

    /** Old aimAndScale: uniform distance/6 scale and shortest-arc rotation of local +Y onto from -> to. */
    static FxTransform aimTransform(FxVec3 from, FxVec3 to) {
        float dx = to.x() - from.x();
        float dy = to.y() - from.y();
        float dz = to.z() - from.z();
        double dist = Math.sqrt((double) dx * dx + (double) dy * dy + (double) dz * dz);
        if (dist < 1.0E-4D) {
            return new FxTransform(from, FxQuat.IDENTITY, ONE);
        }
        float nx = (float) (dx / dist);
        float ny = (float) (dy / dist);
        float nz = (float) (dz / dist);
        float s = (float) (dist / STREAM_CALIBRATION_DIST);
        return new FxTransform(from, FxColumnStream.axisToY(nx, ny, nz), new FxVec3(s, s, s));
    }
}
