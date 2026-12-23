package com.xlxyvergil.xlvergilbaubles.client.fx.candidate;

import com.xlxyvergil.tcclib.client.fx.api.FxAlphaStop;
import com.xlxyvergil.tcclib.client.fx.api.FxAssetId;
import com.xlxyvergil.tcclib.client.fx.api.FxBlendMode;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxColor;
import com.xlxyvergil.tcclib.client.fx.api.FxDisplayPlane;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxMaterial;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxRgbStop;
import com.xlxyvergil.tcclib.client.fx.api.FxTextureFilter;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;
import com.xlxyvergil.tcclib.fx.contract.shard.fxstream.FxColumnStream;
import com.xlxyvergil.xlvergilbaubles.fx.contract.shard.altarambient.AltarAmbientDefinitions;
import com.xlxyvergil.xlvergilbaubles.fx.contract.shard.altarritual.AltarRitualDefinitions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * DEV-CANDIDATE altar definition table used only by the explicit
 * {@code -Dxlvb.fxAltar.mode=candidate} glue (the default Photon path never reads this class).
 *
 * <p>Seven ambient definitions and nine ritual definitions are taken verbatim from the audited
 * immutable tables in {@link AltarAmbientDefinitions} and {@link AltarRitualDefinitions}. The one
 * deliberate difference is the original vertical altar pillar ({@code altar_pillar}): as approved
 * for the candidate's new original look, it is re-authored here with TCCLib's shared
 * {@link FxColumnStream} continuous particle-stream factory (the same builder the accepted
 * workbench corner flows use). The authored definitions classes, their snapshots and the old
 * Photon generator/bindings are NOT modified; {@code altar_sigil_glow} stays absent.</p>
 *
 * <p>Pillar geometry is derived from the altar's own authored heights: the column rises straight
 * up from the golden core ({@code CORE_HEIGHT = 4.5}) to the sigil top ({@code SIGIL_Y = 16}),
 * travel 11.5 blocks. The accepted workbench ambient stream has travel 0.85225 blocks, lifetime
 * 18 ticks, rate 7/tick, cap 144 and half-size 0.036. Keeping the same lifetime, half-size,
 * birth speed, cone angle, duration and alpha plane preserves the accepted look per particle,
 * while the budget is scaled with the altar's column height so linear particle density stays
 * equal: rate 7 * (11.5 / 0.85225) = 94.46 -> authored 94.5/tick; cap 144 * 13.5 = 1944.
 * Steady-state live request is 94.5 * 18 = 1701 with 243 headroom. The palette is an altar-owned
 * warm ramp (white-gold at the core -> gold -> rose -> violet at the sigil top), never a warm
 * Riven-red copy, and it feeds the existing single shared Bloom profile/mask only.</p>
 */
public final class AltarCandidateDefinitions {

    /** Runtime anchor name of the candidate vertical pillar stream source (the golden core). */
    public static final String PILLAR_STREAM_ANCHOR = "altar_pillar_stream_source";
    /** The single FxColumnStream emitter/component id of the candidate pillar. */
    public static final String PILLAR_STREAM_COMPONENT_ID = "pillar_stream_0";

    /** Straight-up travel from the core centre to the sigil top, from the altar's own constants. */
    public static final float PILLAR_STREAM_TRAVEL = AltarRitualDefinitions.SIGIL_Y - AltarRitualDefinitions.CORE_HEIGHT;
    /** Accepted shared-stream lifetime (also the residual fade tail after a normal ritual stop). */
    public static final float PILLAR_STREAM_LIFETIME_TICKS = 18.0F;
    /** Height-budget-scaled emission: 7/tick * (11.5 / 0.85225) rounded to the authored 94.5/tick. */
    public static final float PILLAR_STREAM_RATE_PER_TICK = 94.5F;
    /** Height-budget-scaled hard per-column cap: 144 * (11.5 / 0.85225) rounded to 1944. */
    public static final int PILLAR_STREAM_MAX_PER_COLUMN = 1944;
    /** Same additive soft-glow sprite half extent as the accepted stream (blocks). */
    public static final float PILLAR_STREAM_HALF_SIZE = 0.05F;
    /** Slightly wider birth disk than the thin workbench column for the altar-scale pillar. */
    public static final float PILLAR_STREAM_SPAWN_RADIUS = 0.03F;
    public static final float PILLAR_STREAM_CONE_ANGLE_DEGREES = 0.07F;
    public static final float PILLAR_STREAM_BIRTH_SPEED = 0.6F;
    public static final int PILLAR_STREAM_DURATION_TICKS = 240;

    /** Legacy PER_EMITTER channel label and pale warm-gold tint (new altar-owned channel, no workbench channel reused). */
    public static final String LEGACY_BLOOM_CHANNEL = "xlvb_altar_pillar_stream";
    public static final int LEGACY_BLOOM_TINT = 0xFFFFE6B8;
    /** The single shared modern whole-frame channel; never a second GLOBAL_POST/Bloom pass. */
    public static final String MODERN_SHARED_CHANNEL = "tcclib_wb_global";

    private static final FxAssetId OWN_GLOW_SOFT = new FxAssetId("tcclib", "fx/glow_soft");
    private static final FxAssetId OWN_SHADER = new FxAssetId("tcclib", "fx/builtin_world");

    private AltarCandidateDefinitions() {
    }

    /** This build's kernel profile, as authored by the existing altar definition tables. */
    public static FxKernelProfile profile() {
        return AltarRitualDefinitions.profile();
    }

    /**
     * Candidate per-layer Bloom binding: legacy uses our own per-emitter warm channel/tint;
     * modern binds to the one shared neutral channel so the pillar is the only new layer feeding
     * the existing emissive mask (no new pass, no profile change).
     */
    public static FxBloomBinding pillarBloom(FxKernelProfile p) {
        if (p.isLegacy()) {
            return new FxBloomBinding(true, new FxColor(((LEGACY_BLOOM_TINT >> 16) & 0xff) / 255f,
                    ((LEGACY_BLOOM_TINT >> 8) & 0xff) / 255f, (LEGACY_BLOOM_TINT & 0xff) / 255f, 1.0f),
                    LEGACY_BLOOM_CHANNEL);
        }
        return new FxBloomBinding(true, new FxColor(1f, 1f, 1f, 1f), MODERN_SHARED_CHANNEL);
    }

    /** Own additive soft-glow material (existing regular TCCLib asset, LINEAR, depth-tested, no depth write, camera-facing). */
    public static FxMaterial pillarMaterial() {
        return new FxMaterial(OWN_GLOW_SOFT, FxTextureFilter.LINEAR, FxBlendMode.ADDITIVE, true, false, false, false,
                FxDisplayPlane.CAMERA_FACING, Optional.of(OWN_SHADER), "");
    }

    /** New altar-owned warm ramp from the core (white-gold) through gold/rose to violet at the sigil top. */
    public static List<FxRgbStop> pillarRamp() {
        return List.of(
                new FxRgbStop(0.00f, 1.00f, 0.94f, 0.78f),
                new FxRgbStop(0.22f, 1.00f, 0.78f, 0.38f),
                new FxRgbStop(0.62f, 1.00f, 0.52f, 0.72f),
                new FxRgbStop(1.00f, 0.72f, 0.32f, 1.00f));
    }

    /** Same public alpha plane as the accepted shared stream. */
    public static List<FxAlphaStop> pillarAlpha() {
        return List.of(
                new FxAlphaStop(0f, 0f),
                new FxAlphaStop(0.10f, 0.85f),
                new FxAlphaStop(0.32f, 1f),
                new FxAlphaStop(0.72f, 0.90f),
                new FxAlphaStop(1f, 0f));
    }

    /** Fully explicit altar pillar stream preset passed to the shared factory (no workbench constant is read from it). */
    public static FxColumnStream.Spec pillarStreamSpec(FxKernelProfile p) {
        List<FxColumnStream.Column> columns = List.of(
                new FxColumnStream.Column(PILLAR_STREAM_ANCHOR, 0f, PILLAR_STREAM_TRAVEL, 0f));
        return new FxColumnStream.Spec("pillar_stream_", columns, PILLAR_STREAM_LIFETIME_TICKS,
                PILLAR_STREAM_RATE_PER_TICK, PILLAR_STREAM_MAX_PER_COLUMN, PILLAR_STREAM_HALF_SIZE,
                PILLAR_STREAM_SPAWN_RADIUS, PILLAR_STREAM_CONE_ANGLE_DEGREES, PILLAR_STREAM_BIRTH_SPEED,
                PILLAR_STREAM_DURATION_TICKS, pillarRamp(), pillarAlpha(), pillarMaterial(), pillarBloom(p));
    }

    /** Re-authored {@code xlvergilbaubles:altar_pillar}: one vertical FxColumnStream column core -> sigil top. */
    public static FxEffectDefinition pillarStreamDefinition() {
        FxKernelProfile p = profile();
        long authoredSeed = 0L;
        for (FxEffectDefinition d : AltarRitualDefinitions.definitions()) {
            if (d.id().equals(AltarRitualDefinitions.id(AltarRitualDefinitions.PILLAR))) authoredSeed = d.seed();
        }
        FxColumnStream.Spec spec = pillarStreamSpec(p);
        List<FxParticleEmitter> emitters = FxColumnStream.emitters(p, spec);
        FxColumnStream.Column first = spec.columns().get(0);
        Map<String, FxNumber> params = new LinkedHashMap<>();
        params.put("stream.columns", c(spec.columns().size()));
        params.put("stream.ratePerColumnPerTick", c(spec.ratePerTick()));
        params.put("stream.maxParticlesPerColumn", c(spec.maxParticlesPerColumn()));
        params.put("stream.totalParticleBudget", c(spec.totalParticleBudget()));
        params.put("stream.steadyStateLivePerColumn", c(spec.steadyStateLivePerColumn()));
        params.put("stream.headroomPerColumn", c(spec.headroomPerColumn()));
        params.put("stream.lifetimeTicks", c(spec.lifetimeTicks()));
        params.put("stream.birthSpeed", c(spec.birthSpeed()));
        params.put("stream.particleHalfSize", c(spec.particleHalfSize()));
        params.put("stream.spawnRadius", c(spec.spawnRadius()));
        params.put("stream.coneAngleDegrees", c(spec.coneAngleDegrees()));
        params.put("stream.durationTicks", c(spec.durationTicks()));
        params.put("stream.nominalTravelDistance", c(first.length()));
        params.put("stream.linearVelocityValue", c(FxColumnStream.linearVelocityValue(spec, first)));
        params.put("stream.elevationDegrees", c(first.elevationDegrees()));
        params.put("authored.pillarStream.candidateOnly", c(1f));
        params.put("authored.pillarStream.sourceAnchor", c(0f));
        return new FxEffectDefinition(AltarRitualDefinitions.id(AltarRitualDefinitions.PILLAR), authoredSeed,
                AltarRitualDefinitions.sharedVersionBloomProfile(), emitters, List.of(),
                Collections.unmodifiableMap(params));
    }

    /**
     * Candidate table: seven ambient definitions, then the ten ritual names in authored order with
     * the pillar slot replaced by {@link #pillarStreamDefinition()}. Seventeen definitions, all
     * sharing the one canonical version Bloom profile; {@code altar_sigil_glow} never appears.
     */
    public static List<FxEffectDefinition> definitions() {
        List<FxEffectDefinition> out = new ArrayList<>(17);
        out.addAll(AltarAmbientDefinitions.definitions());
        FxEffectId pillarId = AltarRitualDefinitions.id(AltarRitualDefinitions.PILLAR);
        FxEffectDefinition pillarStream = pillarStreamDefinition();
        for (FxEffectDefinition d : AltarRitualDefinitions.definitions()) {
            out.add(d.id().equals(pillarId) ? pillarStream : d);
        }
        return List.copyOf(out);
    }

    private static FxNumber c(float value) {
        return new FxNumber.Constant(value);
    }
}
