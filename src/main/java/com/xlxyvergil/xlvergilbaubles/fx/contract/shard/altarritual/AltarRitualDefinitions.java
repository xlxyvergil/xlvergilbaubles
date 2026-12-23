package com.xlxyvergil.xlvergilbaubles.fx.contract.shard.altarritual;

import com.xlxyvergil.tcclib.client.fx.api.FxAlphaStop;
import com.xlxyvergil.tcclib.client.fx.api.FxAssetId;
import com.xlxyvergil.tcclib.client.fx.api.FxBeamKind;
import com.xlxyvergil.tcclib.client.fx.api.FxBeamSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxBlendMode;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomChannel;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomControl;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomProfile;
import com.xlxyvergil.tcclib.client.fx.api.FxBurst;
import com.xlxyvergil.tcclib.client.fx.api.FxColor;
import com.xlxyvergil.tcclib.client.fx.api.FxColorGradient;
import com.xlxyvergil.tcclib.client.fx.api.FxColorSource;
import com.xlxyvergil.tcclib.client.fx.api.FxCubicSegment;
import com.xlxyvergil.tcclib.client.fx.api.FxCurve;
import com.xlxyvergil.tcclib.client.fx.api.FxDisplayPlane;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxEmission;
import com.xlxyvergil.tcclib.client.fx.api.FxForceMode;
import com.xlxyvergil.tcclib.client.fx.api.FxMaterial;
import com.xlxyvergil.tcclib.client.fx.api.FxMotion;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbital;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbitalMode;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleBirth;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleOverLifetime;
import com.xlxyvergil.tcclib.client.fx.api.FxPhysics;
import com.xlxyvergil.tcclib.client.fx.api.FxQuat;
import com.xlxyvergil.tcclib.client.fx.api.FxRadialDistribution;
import com.xlxyvergil.tcclib.client.fx.api.FxRandomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxRgbStop;
import com.xlxyvergil.tcclib.client.fx.api.FxSimulationSpace;
import com.xlxyvergil.tcclib.client.fx.api.FxSpawnShape;
import com.xlxyvergil.tcclib.client.fx.api.FxSpawnShapeSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTextureFilter;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailLifetime;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailUvMode;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailWidthBasis;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.client.fx.api.FxUvAnimation;
import com.xlxyvergil.tcclib.client.fx.api.FxVec2;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.client.fx.api.FxVector;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;
import com.xlxyvergil.xlvergilbaubles.fx.contract.AltarRitualService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * XLVB altar ritual slice C5 (second slice): immutable, authored definitions for the ten
 * one-shot/ritual altar effects of this Minecraft line, built only on the public {@code fx.api}
 * port. Definitions only: this class is NOT wired to any facade, controller, client event,
 * renderer or default path. The existing Photon generator and {@code AltarPhotonEffects} remain
 * untouched and default; starting a component is always an explicit host action.
 *
 * <p>This class is the 1.21.1 NeoForge build: {@link #PROFILE} is
 * {@link FxKernelProfile#MODERN_1_21_1}, {@code SIGIL_HALF} is 32.0F, {@code PULSE_RING_GROW_UPPER}
 * is 26.0F, RandomConstant draws are continuous with no legacy flag ({@code Optional.empty}), every
 * enabled orbital carries authored radial 0 / space LOCAL and every force block carries mode
 * Acceleration, and Bloom layers are neutral bindings into the one shared GLOBAL_POST channel
 * ({@code tcclib_wb_global}). Every value below is transcribed from this
 * project's own {@code client.fx.AltarFxAssets} (GEN_VERSION 15) and was cross-checked against
 * the real generated resources of this line (archived baseline and live run-client copy are
 * byte-identical). It does NOT read, parse or copy Photon/LDLib resources or classes at runtime.</p>
 *
 * <p>Version differences kept explicit: legacy stream/outflow author {@code duration=1,
 * looping=false}; modern 1.21.1 authors {@code duration=1, looping=true} because Photon 2.x
 * clears live particles on reset. Both are stored exactly as that line authored them. Whether and
 * when a ritual window starts, keeps alive or destroys a component is business/host timing and is
 * intentionally not implemented here: in particular {@code altar_beam} may be dormant in the
 * existing host logic and is never started by this definition class.</p>
 *
 * <p>Host-binding data that {@code FxBeamSpec} deliberately does not carry (there is no transform
 * field on a beam spec): the two single-beam resources place their root at the origin and have
 * their {@code end} overwritten by the old host binding, so their targets are represented only by
 * named anchors. {@code altar_rune_beams} authors twelve separate beam objects at per-beam local
 * positions with local end {@code (0,15,0)}; those positions/ends are exposed through
 * {@link #runeBeamSourceOffset(int)} / {@link #runeBeamDestinationOffset(int)} and retained as
 * {@code authored.runeBeam.<k>.*} diagnostic parameters for the later glue slice. Parameters are
 * never consumed by the kernel as behaviour.</p>
 *
 * <p>Not authored by Photon and therefore our own deterministic inputs (locked by the regression
 * snapshot, never claimed to equal Photon's RNG sequence): per-definition base seeds, the
 * random-gradient owner salt {@code 0x77C1B0A5D0EE} (same candidate convention as C3/ambient), the
 * mapping of authored {@code minecraft:textures/particle/glow.png} to own {@code
 * tcclib:fx/spark_star}, of authored {@code photon:textures/particle/ring.png} to own
 * {@code tcclib:fx/ring_soft}, and of authored {@code photon:textures/particle/laser.png} to own
 * {@code tcclib:fx/beam_streak}; and the trail residual-fade flag. These mappings are materials
 * decisions, not measured visual equivalence. Values authored in the resources but not
 * representable in the frozen port (texture discard threshold, lights block/sky, renderer shade)
 * are retained verbatim in {@code parameters} for migration/diagnostics only; the kernel/renderer
 * does not simulate them. The renderer's own additive alpha factor and unlit choice are the same
 * documented candidate differences recorded by ambient. See C5-ALTAR-RITUAL-HANDOFF.md.</p>
 */
public final class AltarRitualDefinitions implements AltarRitualService {

    public static final String NAMESPACE = "xlvergilbaubles";

    public static final String STREAM = "altar_stream";
    public static final String OUTFLOW = "altar_outflow";
    public static final String BEAM = "altar_beam";
    public static final String TARGET_BEAM = "altar_target_beam";
    public static final String RUNE_BEAMS = "altar_rune_beams";
    public static final String PULSE_RING = "altar_pulse_ring";
    public static final String HALO = "altar_halo";
    public static final String PILLAR = "altar_pillar";
    public static final String BURST_ABSORB = "altar_burst_absorb";
    public static final String BURST_OUTPUT = "altar_burst_output";

    /** Generated by AltarFxAssets but bound-excluded and intentionally NOT part of either slice. */
    public static final String SIGIL_GLOW_DISABLED = "altar_sigil_glow";

    /** Ritual names in this project's AltarFxAssets authored order. */
    private static final List<String> RITUAL_NAMES = List.of(
            STREAM, OUTFLOW, BEAM, TARGET_BEAM, RUNE_BEAMS, PULSE_RING, HALO, PILLAR, BURST_ABSORB, BURST_OUTPUT);

    /** This project is the 1.21.1 NeoForge line; the legacy build sets the version-specific constants differently. */
    public static final FxKernelProfile PROFILE = FxKernelProfile.MODERN_1_21_1;
    public static final float SIGIL_Y = 16.0F;
    public static final float SIGIL_HALF = 32.0F;
    public static final float CORE_HEIGHT = 4.5F;
    /** pulse_ring sizeOverLifetime grow curve upper bound: authored 13 on 1.20.1, 26 on 1.21.1. */
    public static final float PULSE_RING_GROW_UPPER = 26.0F;
    /** Material TextureMaterial.discardThreshold serialized by this line (1.x 0.01, 2.x 0.1); diagnostic only. */
    public static final float DISCARD_THRESHOLD = 0.1F;

    // ---- beam component / anchor names (consumed by the later host-binding glue, not by the kernel) ----
    public static final String COMPONENT_BEAM = "beam";
    public static final String ANCHOR_BEAM_SOURCE = "beam_source";
    public static final String ANCHOR_BEAM_DESTINATION = "beam_destination";
    public static final String ANCHOR_TARGET_BEAM_SOURCE = "target_beam_source";
    public static final String ANCHOR_TARGET_BEAM_DESTINATION = "target_beam_destination";
    public static final int RUNE_BEAM_COUNT = 12;
    public static final String RUNE_BEAM_COMPONENT_PREFIX = "rune_beam_";
    public static final String RUNE_BEAM_SOURCE_ANCHOR_PREFIX = "rune_source_";
    public static final String RUNE_BEAM_DESTINATION_ANCHOR_PREFIX = "rune_top_";
    /** Authored beam.updatePos local position of each rune beam relative to the altar host origin (root at host centre/bottom). */
    private static final float[] RUNE_BEAM_LOCAL_X = {0.0F, 3.0F, 5.0F, 6.0F, 5.0F, 3.0F, 0.0F, -3.0F, -5.0F, -6.0F, -5.0F, -3.0F};
    private static final float[] RUNE_BEAM_LOCAL_Z = {-6.0F, -5.0F, -3.0F, 0.0F, 3.0F, 5.0F, 6.0F, 5.0F, 3.0F, 0.0F, -3.0F, -5.0F};
    public static final float RUNE_BEAM_LOCAL_Y = 1.0F;
    /** Authored cfg.end offset from each rune beam position: (0, SIGIL_Y - 1, 0). */
    public static final float RUNE_BEAM_END_Y = 15.0F;

    // Authored ARGB colours (AltarFxAssets default palette).
    private static final int C_GOLD = 0xFFFFD27A;
    private static final int C_PINK = 0xFFFF8FE4;
    private static final int C_VIOLET = 0xFFC05CFF;
    private static final int C_WHITE_HOT = 0xFFFFF3D6;
    private static final int C_BEAM = 0xFFFFE9B0;
    private static final int BLOOM_TINT = 0xFFE7C0FF;
    private static final int C_WHITE = 0xFFFFFFFF;

    // Own deterministic seeds (not from the resources; see class javadoc).
    private static final long SEED_STREAM = 0x584C564200000101L;
    private static final long SEED_OUTFLOW = 0x584C564200000102L;
    private static final long SEED_BEAM = 0x584C564200000103L;
    private static final long SEED_TARGET_BEAM = 0x584C564200000104L;
    private static final long SEED_RUNE_BEAMS = 0x584C564200000105L;
    private static final long SEED_PULSE_RING = 0x584C564200000106L;
    private static final long SEED_HALO = 0x584C564200000107L;
    private static final long SEED_PILLAR = 0x584C564200000108L;
    private static final long SEED_BURST_ABSORB = 0x584C564200000109L;
    private static final long SEED_BURST_OUTPUT = 0x584C56420000010AL;

    /** Candidate owner salt matching the C3/ambient random-gradient convention (not a Photon RNG oracle). */
    private static final long RANDOM_GRADIENT_SALT = 0x77C1B0A5D0EEL;

    /** Canonical ids of the single version-wide Bloom profile, identical to TCCLib C3 workbench and ambient. */
    private static final String SHARED_LEGACY_PROFILE_ID = "tcclib-wb-1.20.1-per-emitter";
    private static final String SHARED_MODERN_PROFILE_ID = "tcclib-wb-1.21.1-global-post";
    private static final String SHARED_MODERN_CHANNEL_ID = "tcclib_wb_global";

    // Own assets only (fx-render FxOwnAssets registry). The mappings are our material decisions.
    private static final FxAssetId OWN_SPARK_STAR = new FxAssetId("tcclib", "fx/spark_star");
    private static final FxAssetId OWN_RING_SOFT = new FxAssetId("tcclib", "fx/ring_soft");
    private static final FxAssetId OWN_BEAM_STREAK = new FxAssetId("tcclib", "fx/beam_streak");
    private static final FxAssetId OWN_SHADER = new FxAssetId("tcclib", "fx/builtin_world");

    private static final FxVec3 ONE = new FxVec3(1f, 1f, 1f);
    private static final FxVec3 ZERO3 = new FxVec3(0f, 0f, 0f);
    private static final FxVec3 AXIS_Y = new FxVec3(0f, 1f, 0f);
    private static final FxVector ZERO_VEC = new FxVector(c(0f), c(0f), c(0f));

    private AltarRitualDefinitions() {
    }

    // ------------------------------------------------------------------ public entry (shared with future glue)

    public static FxKernelProfile profile() {
        return PROFILE;
    }

    /** The ten ritual effect paths in authored order. */
    public static List<String> names() {
        return RITUAL_NAMES;
    }

    public static FxEffectId id(String path) {
        return new FxEffectId(NAMESPACE, path);
    }

    /**
     * The single canonical version-wide Bloom profile, record-equal to TCCLib's workbench profile
     * and to {@code AltarAmbientDefinitions.sharedVersionBloomProfile()} for this line. Ritual
     * definitions never open a second whole-frame Bloom pass or their own profile.
     */
    public static FxBloomProfile sharedVersionBloomProfile() {
        return sharedVersionBloomProfile(PROFILE);
    }

    public static FxBloomProfile sharedVersionBloomProfile(FxKernelProfile profile) {
        if (profile != PROFILE) {
            throw new IllegalArgumentException("AltarRitualDefinitions (" + PROFILE.id()
                    + ") cannot author " + (profile == null ? "null" : profile.id())
                    + ": each MC line keeps its own radii/space/colour/legacy profile");
        }
        if (profile.isLegacy()) {
            return new FxBloomProfile(SHARED_LEGACY_PROFILE_ID, FxBloomControl.PER_EMITTER, true, List.of(),
                    bloomParams(1.7f, 0.0f, 0.5f, 1.0f, 1.0f, 3f, 0f));
        }
        FxBloomChannel channel = new FxBloomChannel(SHARED_MODERN_CHANNEL_ID, true, new FxColor(1f, 1f, 1f, 1f),
                bloomParams(1.0f, 0.55f, 0.5f, 1.0f, 1.0f, 5f, 0f));
        return new FxBloomProfile(SHARED_MODERN_PROFILE_ID, FxBloomControl.GLOBAL_POST, true, List.of(channel),
                bloomParams(1.0f, 0.55f, 0.5f, 1.0f, 1.0f, 5f, 0f));
    }

    /** Ten immutable definitions for this build's profile, all sharing the canonical version Bloom profile. */
    public static List<FxEffectDefinition> definitions() {
        return definitions(PROFILE);
    }

    public static List<FxEffectDefinition> definitions(FxKernelProfile profile) {
        if (profile != PROFILE) {
            throw new IllegalArgumentException("AltarRitualDefinitions (" + PROFILE.id()
                    + ") cannot build definitions for " + (profile == null ? "null" : profile.id())
                    + ": 1.20.1 and 1.21.1 authored values must not be mixed");
        }
        return build(profile, sharedVersionBloomProfile(profile));
    }

    /** Builds against a caller-supplied profile; anything other than this line's canonical profile is rejected. */
    public static List<FxEffectDefinition> definitions(FxBloomProfile sharedVersionProfile) {
        FxBloomProfile canonical = sharedVersionBloomProfile();
        if (!canonical.equals(sharedVersionProfile)) {
            throw new IllegalArgumentException("altar ritual definitions require the canonical shared version Bloom profile '"
                    + canonical.profileId() + "' (" + canonical.control() + "), got " + sharedVersionProfile);
        }
        return build(PROFILE, canonical);
    }

    /**
     * Authored local position of rune beam {@code k} relative to the altar host root origin
     * (host block centre at block bottom). Mirrors {@code beam.updatePos(AltarLayout.offsetX(k), 1, offsetZ(k))}.
     */
    public static FxVec3 runeBeamSourceOffset(int k) {
        checkRuneIndex(k);
        return new FxVec3(RUNE_BEAM_LOCAL_X[k], RUNE_BEAM_LOCAL_Y, RUNE_BEAM_LOCAL_Z[k]);
    }

    /** Authored local end offset of rune beam {@code k}, relative to its own source position: (0,15,0). */
    public static FxVec3 runeBeamEndOffset(int k) {
        checkRuneIndex(k);
        return new FxVec3(0f, RUNE_BEAM_END_Y, 0f);
    }

    /** Convenience for glue: destination offset relative to host root origin = source offset + local end. */
    public static FxVec3 runeBeamDestinationOffset(int k) {
        checkRuneIndex(k);
        return new FxVec3(RUNE_BEAM_LOCAL_X[k], RUNE_BEAM_LOCAL_Y + RUNE_BEAM_END_Y, RUNE_BEAM_LOCAL_Z[k]);
    }

    public static String runeBeamSourceAnchor(int k) {
        checkRuneIndex(k);
        return RUNE_BEAM_SOURCE_ANCHOR_PREFIX + k;
    }

    public static String runeBeamDestinationAnchor(int k) {
        checkRuneIndex(k);
        return RUNE_BEAM_DESTINATION_ANCHOR_PREFIX + k;
    }

    private static void checkRuneIndex(int k) {
        if (k < 0 || k >= RUNE_BEAM_COUNT) {
            throw new IllegalArgumentException("rune beam index out of range 0..11: " + k);
        }
    }

    private static List<FxEffectDefinition> build(FxKernelProfile p, FxBloomProfile bloom) {
        List<FxEffectDefinition> out = new ArrayList<>(10);
        out.add(stream(p, bloom));
        out.add(outflow(p, bloom));
        out.add(singleBeam(p, bloom, BEAM, SEED_BEAM, 0.09F, C_BEAM, C_PINK,
                ANCHOR_BEAM_SOURCE, ANCHOR_BEAM_DESTINATION));
        out.add(singleBeam(p, bloom, TARGET_BEAM, SEED_TARGET_BEAM, 0.11F, C_WHITE_HOT, C_GOLD,
                ANCHOR_TARGET_BEAM_SOURCE, ANCHOR_TARGET_BEAM_DESTINATION));
        out.add(runeBeams(p, bloom));
        out.add(pulseRing(p, bloom));
        out.add(halo(p, bloom));
        out.add(pillar(p, bloom));
        out.add(burst(p, bloom, BURST_ABSORB, SEED_BURST_ABSORB, C_BEAM, C_PINK, 26, 0.10F));
        out.add(burst(p, bloom, BURST_OUTPUT, SEED_BURST_OUTPUT, C_WHITE_HOT, C_GOLD, 34, 0.14F));
        return Collections.unmodifiableList(out);
    }

    // ------------------------------------------------------------------ stream: pedestal -> core spiral flow

    private static FxEffectDefinition stream(FxKernelProfile p, FxBloomProfile bloom) {
        FxSpawnShapeSpec shape = cone(0.12F);
        // setStartColor(NumberFunction.color(-1)): solid opaque white; the rainbow arrives via colorOverLifetime.
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, 14f, 20f, false), range(p, 6.0F, 7.5F, true), c(0.18F), solid(C_WHITE), 0f, ZERO3);
        // Legacy authors duration=1, looping=false (host kept it alive by reset); modern authors looping=true.
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(2.0F), Optional.empty(), 160, 0, 1, !p.isLegacy());
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(streamSizeCurve()), rainbow(false), c(0f));
        FxVector center = new FxVector(new FxNumber.CurveValue(streamArcCenterCurve()), c(0f), c(0f));
        FxOrbital orbital = orbital(p, 6.0F, center);
        FxVector force = new FxVector(c(0f), new FxNumber.CurveValue(flowForceCurve()), c(0f));
        FxMotion motion = motion(p, Optional.of(orbital), Optional.of(force), Optional.empty());
        FxBloomBinding bind = layerBloom(p, STREAM);
        FxMaterial mat = glowMaterial();
        // trails: ratio 1, lifetime const .85, time 12, minVertexDistance .05, taper(.30,.04),
        // colorOverTrail default white opaque + addAlpha(0,0) + addAlpha(1,1).
        FxTrailSpec trail = trail(p, 1.0F, 0.85F, 12, 0.05F, taperCurve(0.30F, 0.04F), fadeTailGradient(), bind);
        FxParticleEmitter emitter = new FxParticleEmitter("stream", true, FxSimulationSpace.WORLD,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.of(trail), mat, bind);
        return new FxEffectDefinition(id(STREAM), SEED_STREAM, bloom, List.of(emitter), List.of(), freeze(particleParams()));
    }

    // ------------------------------------------------------------------ outflow: core -> altar reverse flow

    private static FxEffectDefinition outflow(FxKernelProfile p, FxBloomProfile bloom) {
        FxSpawnShapeSpec shape = cone(0.15F);
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, 14f, 20f, false), range(p, 2.0F, 2.6F, true), c(0.25F), solid(C_WHITE), 0f, ZERO3);
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(3.4F), Optional.empty(), 120, 0, 1, !p.isLegacy());
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(outflowSizeCurve()), rainbow(true), c(0f));
        FxVector center = new FxVector(new FxNumber.CurveValue(outflowArcCenterCurve()), c(0f), c(0f));
        FxOrbital orbital = orbital(p, 5.0F, center);
        FxVector force = new FxVector(c(0f), new FxNumber.CurveValue(flowForceCurve()), c(0f));
        FxMotion motion = motion(p, Optional.of(orbital), Optional.of(force), Optional.empty());
        FxBloomBinding bind = layerBloom(p, OUTFLOW);
        FxMaterial mat = glowMaterial();
        // trails: ratio 1, lifetime const .85, time 12, minVertexDistance .05, taper(.40,.05), fadeTailGradient.
        FxTrailSpec trail = trail(p, 1.0F, 0.85F, 12, 0.05F, taperCurve(0.40F, 0.05F), fadeTailGradient(), bind);
        FxParticleEmitter emitter = new FxParticleEmitter("outflow", true, FxSimulationSpace.WORLD,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.of(trail), mat, bind);
        return new FxEffectDefinition(id(OUTFLOW), SEED_OUTFLOW, bloom, List.of(emitter), List.of(), freeze(particleParams()));
    }

    // ------------------------------------------------------------------ beam / target_beam (one authored beam each)

    private static FxEffectDefinition singleBeam(FxKernelProfile p, FxBloomProfile bloom, String name, long seed,
                                                 float widthBase, int colorA, int colorB,
                                                 String sourceAnchor, String destinationAnchor) {
        FxBeamSpec beam = new FxBeamSpec(COMPONENT_BEAM, true, sourceAnchor, destinationAnchor,
                new FxNumber.CurveValue(beamPulseCurve(widthBase)), c(24f),
                randomBetween(gradient(colorA, colorB), gradient(colorB, colorA)),
                new FxUvAnimation(new FxNumber.CurveValue(scrollCurve()), c(0f), new FxVec2(1f, 1f)),
                FxBeamKind.CAMERA_FACING_STRIP, beamMaterial(), layerBloom(p, name));
        return new FxEffectDefinition(id(name), seed, bloom, List.of(), List.of(beam), freeze(beamParams()));
    }

    // ------------------------------------------------------------------ rune_beams: twelve authored beams, one per pedestal

    private static FxEffectDefinition runeBeams(FxKernelProfile p, FxBloomProfile bloom) {
        List<FxBeamSpec> beams = new ArrayList<>(RUNE_BEAM_COUNT);
        FxBloomBinding bind = layerBloom(p, RUNE_BEAMS);
        FxMaterial mat = beamMaterial();
        FxNumber width = new FxNumber.CurveValue(runeBeamWidthCurve());
        FxColorSource color = randomBetween(gradient(C_GOLD, C_PINK), gradient(C_PINK, C_GOLD));
        for (int k = 0; k < RUNE_BEAM_COUNT; k++) {
            FxUvAnimation uv = new FxUvAnimation(new FxNumber.CurveValue(scrollCurve()), c(0f), new FxVec2(1f, 1f));
            beams.add(new FxBeamSpec(RUNE_BEAM_COMPONENT_PREFIX + k, true, runeBeamSourceAnchor(k), runeBeamDestinationAnchor(k),
                    width, c(20f + k), color, uv, FxBeamKind.CAMERA_FACING_STRIP, mat, bind));
        }
        Map<String, FxNumber> params = beamParams();
        params.put("authored.runeBeam.count", c((float) RUNE_BEAM_COUNT));
        for (int k = 0; k < RUNE_BEAM_COUNT; k++) {
            String key = "authored.runeBeam." + k + ".";
            params.put(key + "localX", c(RUNE_BEAM_LOCAL_X[k]));
            params.put(key + "localY", c(RUNE_BEAM_LOCAL_Y));
            params.put(key + "localZ", c(RUNE_BEAM_LOCAL_Z[k]));
            params.put(key + "endX", c(0f));
            params.put(key + "endY", c(RUNE_BEAM_END_Y));
            params.put(key + "endZ", c(0f));
        }
        return new FxEffectDefinition(id(RUNE_BEAMS), SEED_RUNE_BEAMS, bloom, List.of(), beams, freeze(params));
    }

    // ------------------------------------------------------------------ pulse_ring: intermittent expanding horizontal ring

    private static FxEffectDefinition pulseRing(FxKernelProfile p, FxBloomProfile bloom) {
        FxSpawnShapeSpec dot = dot();
        FxParticleBirth birth = new FxParticleBirth(dot, dot,
                range(p, 28f, 32f, false), c(0f), c(1.0F), solid(C_WHITE_HOT), 0f, new FxVec3(0f, SIGIL_Y, 0f));
        // rate 0 + burst time 0, count 1, interval 28, cycles 0 (unbounded cycles, as authored).
        FxBurst burst = new FxBurst(c(1f), c(28f), 0, 0);
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(0f), Optional.of(burst), 8, 0, 200, true);
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(pulseRingGrowCurve()), pulseRingFade(), c(0f));
        FxMotion motion = motion(p, Optional.empty(), Optional.empty(), Optional.empty());
        FxBloomBinding bind = layerBloom(p, PULSE_RING);
        // Authored texture photon ring.png, Horizontal ground quad, cull=false (double-sided), additive.
        FxParticleEmitter emitter = new FxParticleEmitter("pulse_ring", true, FxSimulationSpace.LOCAL,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.empty(), ringMaterial(), bind);
        return new FxEffectDefinition(id(PULSE_RING), SEED_PULSE_RING, bloom, List.of(emitter), List.of(), freeze(particleParams()));
    }

    // ------------------------------------------------------------------ halo: local low-speed breathing glow at core

    private static FxEffectDefinition halo(FxKernelProfile p, FxBloomProfile bloom) {
        FxSpawnShapeSpec shape = circle(0.18F, 1.0F);
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, 20f, 32f, false), c(0f), c(0.10F), solid(C_WHITE_HOT), 0f, new FxVec3(0f, CORE_HEIGHT, 0f));
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(0.6F), Optional.empty(), 40, 0, 160, true);
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(haloSizeCurve()), haloFade(), c(0f));
        FxMotion motion = motion(p, Optional.empty(), Optional.empty(), Optional.empty());
        FxBloomBinding bind = layerBloom(p, HALO);
        FxParticleEmitter emitter = new FxParticleEmitter("halo", true, FxSimulationSpace.LOCAL,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.empty(), glowMaterial(), bind);
        return new FxEffectDefinition(id(HALO), SEED_HALO, bloom, List.of(emitter), List.of(), freeze(particleParams()));
    }

    // ------------------------------------------------------------------ pillar: world rising short-trail column

    private static FxEffectDefinition pillar(FxKernelProfile p, FxBloomProfile bloom) {
        FxSpawnShapeSpec shape = cone(0.18F);
        float rise = SIGIL_Y - CORE_HEIGHT;
        int life = 30;
        float speed = rise / (0.05F * life);
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, life - 6, life + 6, false), range(p, speed * 0.8F, speed * 1.1F, true), c(0.05F),
                randomBetween(gradient(C_GOLD, C_WHITE_HOT), gradient(C_PINK, C_VIOLET)), 0f,
                new FxVec3(0f, CORE_HEIGHT, 0f));
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(1.4F), Optional.empty(), 90, 0, 180, true);
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(pillarSizeCurve()), pillarFade(), c(0f));
        FxMotion motion = motion(p, Optional.of(orbital(p, 2.0F, ZERO_VEC)), Optional.empty(), Optional.empty());
        FxBloomBinding bind = layerBloom(p, PILLAR);
        FxMaterial mat = glowMaterial();
        // trails: ratio .85, lifetime const .5, time 10; minVertexDistance was not set by the generator
        // and the resource carries the Photon default .05; taper(.025,.002), white opaque trail colours.
        FxTrailSpec trail = trail(p, 0.85F, 0.5F, 10, 0.05F, taperCurve(0.025F, 0.002F), whiteOpaqueGradient(), bind);
        FxParticleEmitter emitter = new FxParticleEmitter("pillar", true, FxSimulationSpace.WORLD,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.of(trail), mat, bind);
        return new FxEffectDefinition(id(PILLAR), SEED_PILLAR, bloom, List.of(emitter), List.of(), freeze(particleParams()));
    }

    // ------------------------------------------------------------------ burst_absorb / burst_output: one-shot sphere

    private static FxEffectDefinition burst(FxKernelProfile p, FxBloomProfile bloom, String name, long seed,
                                            int colorA, int colorB, int count, float power) {
        FxSpawnShapeSpec shape = sphere(0.15F);
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, 12f, 22f, false), range(p, power * 14.0F, power * 22.0F, true), c(0.06F),
                randomBetween(gradient(colorA, colorA), gradient(colorB, colorB)), 0f, ZERO3);
        // rate 0 + one burst: time 0, count count, interval 1, cycles 1 (fires once, never repeats).
        FxBurst burst = new FxBurst(c((float) count), c(1f), 1, 0);
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(0f), Optional.of(burst), count * 2, 0, count + 30, false);
        // colorOverLifetime is disabled in both lines: identity white opaque is the no-op the kernel needs.
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(burstSizeCurve()), whiteOpaqueGradient(), c(0f));
        // Authored physics: enabled, gravity 0, friction .92, collision off, removedWhenCollided false.
        // Modern 1.21.1 serializes gravityModifier=0 on the particle config and its PhysicsSetting.getGravity()
        // is gravityModifier*0.613125 -> effective gravity 0; legacy serializes physics.gravity=0 directly.
        FxPhysics physics = new FxPhysics(true, c(0f), c(0.92F), false, false);
        FxMotion motion = motion(p, Optional.empty(), Optional.empty(), Optional.of(physics));
        FxBloomBinding bind = layerBloom(p, name);
        FxMaterial mat = glowMaterial();
        // trails: ratio .7, lifetime const .5, time 8, minVertexDistance default .05, taper(.03,.002), white opaque.
        FxTrailSpec trail = trail(p, 0.7F, 0.5F, 8, 0.05F, taperCurve(0.03F, 0.002F), whiteOpaqueGradient(), bind);
        FxParticleEmitter emitter = new FxParticleEmitter("burst", true, FxSimulationSpace.WORLD,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.of(trail), mat, bind);
        return new FxEffectDefinition(id(name), seed, bloom, List.of(emitter), List.of(), freeze(particleParams()));
    }

    // ------------------------------------------------------------------ shared builders (authored values only)

    /** colorOverLifetime default Gradient white RGB with the authored alpha stop order kept verbatim. */
    private static FxColorSource whiteFade(FxAlphaStop... alphaStops) {
        return new FxColorSource.Gradient(new FxColorGradient(
                List.of(new FxRgbStop(0f, 1f, 1f, 1f), new FxRgbStop(1f, 1f, 1f, 1f)),
                List.of(alphaStops)));
    }

    /** Default Gradient (white RGB, opaque alpha at 0 and 1); also the disabled-colour identity. */
    private static FxColorSource whiteOpaqueGradient() {
        return gradient(0xFFFFFFFF, 0xFFFFFFFF);
    }

    /** GradientColor(from,to): RGB stops at 0/1 with opaque alpha at 0/1. */
    private static FxColorSource gradient(int from, int to) {
        FxColor a = color(from);
        FxColor b = color(to);
        return new FxColorSource.Gradient(new FxColorGradient(
                List.of(new FxRgbStop(0f, a.red(), a.green(), a.blue()),
                        new FxRgbStop(1f, b.red(), b.green(), b.blue())),
                List.of(alpha(0f, 1f), alpha(1f, 1f))));
    }

    /** RandomGradient: blend of the two complete gradients with a per-particle stable factor. */
    private static FxColorSource randomBetween(FxColorSource first, FxColorSource second) {
        return new FxColorSource.RandomBetween(first, second, FxRandomBinding.PARTICLE, RANDOM_GRADIENT_SALT);
    }

    private static FxColorSource solid(int argb) {
        return new FxColorSource.Solid(color(argb));
    }

    /**
     * AltarFxAssets.rainbowGradient(reverse): alpha is rebuilt from scratch (0,0)(.1,1)(.85,.9)(1,0),
     * so there are no default opaque endpoints. RGB rows are listed ascending by normalized lifetime;
     * the reverse variant reverses the stop values, not the float literals. These are the five
     * authored rows of this generator, not sampled or approximated colours.
     */
    private static FxColorSource rainbow(boolean reverse) {
        List<FxRgbStop> rgb = new ArrayList<>(5);
        if (!reverse) {
            rgb.add(rgb(0.0F, 1.0F, 0.95F, 0.84F));    // white-hot
            rgb.add(rgb(0.25F, 1.0F, 0.82F, 0.48F));   // gold
            rgb.add(rgb(0.5F, 1.0F, 0.56F, 0.89F));    // pink
            rgb.add(rgb(0.75F, 0.75F, 0.36F, 1.0F));   // violet
            rgb.add(rgb(1.0F, 0.45F, 0.9F, 1.0F));     // cyan-blue
        } else {
            rgb.add(rgb(0.0F, 0.45F, 0.9F, 1.0F));     // cyan-blue at t=1-1
            rgb.add(rgb(0.25F, 0.75F, 0.36F, 1.0F));   // violet
            rgb.add(rgb(0.5F, 1.0F, 0.56F, 0.89F));    // pink
            rgb.add(rgb(0.75F, 1.0F, 0.82F, 0.48F));   // gold
            rgb.add(rgb(1.0F, 1.0F, 0.95F, 0.84F));    // white-hot at t=1-0
        }
        List<FxAlphaStop> alpha = List.of(alpha(0.0F, 0.0F), alpha(0.1F, 1.0F), alpha(0.85F, 0.9F), alpha(1.0F, 0.0F));
        return new FxColorSource.Gradient(new FxColorGradient(rgb, alpha));
    }

    /** Trail colorOverTrail: default white opaque Gradient + addAlpha(0,0) + addAlpha(1,1), raw duplicates kept. */
    private static FxColorSource fadeTailGradient() {
        return whiteFade(alpha(0f, 1f), alpha(0f, 0f), alpha(1f, 1f), alpha(1f, 1f));
    }

    private static FxColorSource pulseRingFade() {
        return whiteFade(alpha(0f, 1f), alpha(0f, 0f), alpha(0.12F, 1f), alpha(0.6F, 0.5F), alpha(1f, 0f), alpha(1f, 1f));
    }

    private static FxColorSource haloFade() {
        return whiteFade(alpha(0f, 1f), alpha(0f, 0f), alpha(0.4F, 0.7F), alpha(1f, 0f), alpha(1f, 1f));
    }

    private static FxColorSource pillarFade() {
        return whiteFade(alpha(0f, 1f), alpha(0f, 0f), alpha(0.25F, 0.8F), alpha(0.8F, 0.5F), alpha(1f, 0f), alpha(1f, 1f));
    }

    private static FxRgbStop rgb(float position, float red, float green, float blue) {
        return new FxRgbStop(position, red, green, blue);
    }

    private static FxOrbital orbital(FxKernelProfile p, float orbitalY, FxVector centerOffset) {
        // 1.20.1 resource format has neither radial nor authored velocity space field: empty.
        // 1.21.1 serializes radial constant 0 and space "Local" on every enabled module: carried verbatim.
        Optional<FxNumber> radial = p.isLegacy() ? Optional.empty() : Optional.of(c(0f));
        Optional<FxSimulationSpace> space = p.isLegacy() ? Optional.empty() : Optional.of(FxSimulationSpace.LOCAL);
        return new FxOrbital(FxOrbitalMode.ANGULAR_VELOCITY,
                new FxVector(c(0f), c(orbitalY), c(0f)), centerOffset, c(1f), radial, space);
    }

    /** Modern force block carries mode Acceleration (even when disabled); legacy format has no such field. */
    private static Optional<FxForceMode> forceMode(FxKernelProfile p) {
        return p.isLegacy() ? Optional.empty() : Optional.of(FxForceMode.ACCELERATION);
    }

    /**
     * FxMotion transcription. Force space is always the authored/disabled-block LOCAL (independent of
     * particle space); forceRandomized is authored 0 / absent-false. When velocityOverLifetime is
     * disabled the orbital is Optional.empty and the linear vector is the zero structural placeholder
     * (the kernel ignores both when orbital is absent; modern disabled blocks export no numbers).
     */
    private static FxMotion motion(FxKernelProfile p, Optional<FxOrbital> orbital, Optional<FxVector> force,
                                   Optional<FxPhysics> physics) {
        return new FxMotion(ZERO_VEC, orbital, force, FxSimulationSpace.LOCAL, forceMode(p), false, physics, Optional.empty());
    }

    /** Own procedural four-point star for the authored vanilla glow.png layers (same mapping as ambient). */
    private static FxMaterial glowMaterial() {
        return new FxMaterial(OWN_SPARK_STAR, FxTextureFilter.NEAREST, FxBlendMode.ADDITIVE,
                true, false, true, false, FxDisplayPlane.CAMERA_FACING, Optional.of(OWN_SHADER), "");
    }

    /** pulse_ring: authored Horizontal ground quad, cull=false, additive; own soft ring mask sampled LINEAR. */
    private static FxMaterial ringMaterial() {
        return new FxMaterial(OWN_RING_SOFT, FxTextureFilter.LINEAR, FxBlendMode.ADDITIVE,
                true, false, false, false, FxDisplayPlane.HORIZONTAL, Optional.of(OWN_SHADER), "");
    }

    /**
     * Beam layer material: own coloured azure-sheath/warm-core beam texture (modelled by C3b on the
     * authored Photon laser profile, not copied), LINEAR, additive, depth-tested/no depth write, cull on.
     * This is our material mapping decision; actual GPU appearance of warm altar beams is unverified.
     */
    private static FxMaterial beamMaterial() {
        return new FxMaterial(OWN_BEAM_STREAK, FxTextureFilter.LINEAR, FxBlendMode.ADDITIVE,
                true, false, true, false, FxDisplayPlane.CAMERA_FACING, Optional.of(OWN_SHADER), "");
    }

    private static FxBloomBinding layerBloom(FxKernelProfile p, String effectPath) {
        if (p.isLegacy()) {
            return new FxBloomBinding(true, color(BLOOM_TINT), "xlvb_" + effectPath);
        }
        return new FxBloomBinding(true, new FxColor(1f, 1f, 1f, 1f), SHARED_MODERN_CHANNEL_ID);
    }

    /**
     * Attached-trail transcription for every enabled ritual trail. Authored: ratio, lifetime
     * constant fraction (overrides configured time), Stretch UV, sizeAffectsWidth=1,
     * dieWithParticles=0, inheritParticleColor=1, smooth=0, parallelRendering=0/absent,
     * colorOverTrail/colorOverLifetime gradients, additive glow material, own layer Bloom binding.
     * residualFade=true is our residual semantics choice for normal stops (hard discard still purges).
     */
    private static FxTrailSpec trail(FxKernelProfile p, float ratio, float lifeFraction, int configuredTime,
                                     float minVertexDistance, FxCurve widthCurve, FxColorSource colorOverTrail,
                                     FxBloomBinding bloom) {
        return new FxTrailSpec(ratio,
                new FxTrailLifetime.FractionOfParticleLife(c(lifeFraction), true), c(configuredTime),
                new FxNumber.CurveValue(widthCurve), FxTrailWidthBasis.WORLD_HALF_WIDTH,
                true, false, true, colorOverTrail, whiteOpaqueGradient(), glowMaterial(), bloom,
                false, minVertexDistance, FxTrailUvMode.STRETCH, new FxVec2(1f, 1f), false, true);
    }

    private static FxTransform identityTransform() {
        return new FxTransform(new FxVec3(0f, 0f, 0f), FxQuat.IDENTITY, ONE);
    }

    private static FxSpawnShapeSpec circle(float radius, float thickness) {
        return new FxSpawnShapeSpec(FxSpawnShape.CIRCLE, radius, 0f, AXIS_Y, FxRadialDistribution.VERSION_PROFILE, thickness);
    }

    private static FxSpawnShapeSpec cone(float radius) {
        // Cone(angle=0): direction is exactly +Y; radiusThickness serialized 1; arc default 360.
        return new FxSpawnShapeSpec(FxSpawnShape.CONE, radius, 0f, AXIS_Y, FxRadialDistribution.VERSION_PROFILE, 1.0F);
    }

    private static FxSpawnShapeSpec sphere(float radius) {
        return new FxSpawnShapeSpec(FxSpawnShape.SPHERE, radius, 0f, AXIS_Y, FxRadialDistribution.VERSION_PROFILE, 1.0F);
    }
    /** Dot serializes no radius/angle/thickness; zero placeholders are never read by the kernel for DOT. */
    private static FxSpawnShapeSpec dot() {
        return new FxSpawnShapeSpec(FxSpawnShape.DOT, 0f, 0f, AXIS_Y, FxRadialDistribution.VERSION_PROFILE, 0f);
    }

    /** Parameters for ritual particle emitters: authored anchors/diagnostics only, never kernel behaviour. */
    private static Map<String, FxNumber> particleParams() {
        Map<String, FxNumber> m = new LinkedHashMap<>();
        m.put("authored.sigilHalf", c(SIGIL_HALF));
        m.put("authored.sigilY", c(SIGIL_Y));
        m.put("authored.coreHeight", c(CORE_HEIGHT));
        // Authored in the resource material/renderer/lights modules but not representable/executed:
        m.put("authored.discardThreshold", c(DISCARD_THRESHOLD));
        m.put("authored.lightsBlockLight", c(15f));
        m.put("authored.lightsSkyLight", c(15f));
        m.put("authored.rendererShade", c(1f));
        return m;
    }

    /** Parameters for ritual beams: authored anchors/diagnostics only, never kernel behaviour. */
    private static Map<String, FxNumber> beamParams() {
        Map<String, FxNumber> m = new LinkedHashMap<>();
        m.put("authored.sigilHalf", c(SIGIL_HALF));
        m.put("authored.sigilY", c(SIGIL_Y));
        // Authored in the beam material/lights modules but not representable/executed:
        m.put("authored.discardThreshold", c(DISCARD_THRESHOLD));
        m.put("authored.lightsBlockLight", c(15f));
        m.put("authored.lightsSkyLight", c(15f));
        return m;
    }

    private static Map<String, FxNumber> freeze(Map<String, FxNumber> m) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(m));
    }

    private static Map<String, FxNumber> bloomParams(float strength, float threshold, float softKnee, float radius,
                                                     float exposure, float mips, float hdr) {
        Map<String, FxNumber> m = new LinkedHashMap<>();
        m.put("strength", c(strength));
        m.put("threshold", c(threshold));
        m.put("softKnee", c(softKnee));
        m.put("radius", c(radius));
        m.put("exposure", c(exposure));
        m.put("mips", c(mips));
        m.put("hdr", c(hdr));
        return Collections.unmodifiableMap(m);
    }

    // ------------------------------------------------------------------ authored curves

    private static FxCurve streamArcCenterCurve() {
        return ecb(0f, 1.6F, 0f, 1f, 0.35F, 1f, 0.75F, 0.45F, 1f, 0.09F);
    }

    private static FxCurve outflowArcCenterCurve() {
        return ecb(0f, 0.55F, 0f, 1f, 0.35F, 1f, 0.75F, 0.45F, 1f, 0.09F);
    }

    private static FxCurve flowForceCurve() {
        return ecb(0f, 2f, 0f, 0.05F, 0.4F, 0.15F, 0.7F, 0.6F, 1f, 1f);
    }

    private static FxCurve streamSizeCurve() {
        return ecb(0f, 1f, 0f, 1f, 0.3F, 0.95F, 0.7F, 0.6F, 1f, 0f);
    }

    private static FxCurve outflowSizeCurve() {
        return ecb(0f, 1f, 0f, 0.8F, 0.3F, 0.7F, 0.7F, 1f, 1f, 1.3F);
    }

    private static FxCurve pulseRingGrowCurve() {
        return ecb(0f, PULSE_RING_GROW_UPPER, 0f, 0.08F, 0.25F, 0.5F, 0.6F, 0.85F, 1f, 1f);
    }

    private static FxCurve haloSizeCurve() {
        return ecb(0f, 1f, 0f, 0.4F, 0.3F, 1f, 0.7F, 1f, 1f, 0.2F);
    }

    private static FxCurve pillarSizeCurve() {
        return ecb(0f, 1f, 0f, 0.7F, 0.3F, 0.5F, 0.7F, 0.9F, 1f, 1.4F);
    }

    private static FxCurve burstSizeCurve() {
        return ecb(0f, 1f, 0f, 1f, 0.3F, 0.8F, 0.7F, 0.4F, 1f, 0f);
    }

    /** Beam width pulse: Curve(0,width,width*.6,width,width) + ECBCurves(0,.6,.3,1,.7,1,1,.6). */
    private static FxCurve beamPulseCurve(float width) {
        float lower = width * 0.6F;
        return ecb(lower, width, 0f, 0.6F, 0.3F, 1f, 0.7F, 1f, 1f, 0.6F);
    }

    /** Rune beam width: Curve(0,.09,.04,.09,.07) + ECBCurves(0,.45,.3,1,.7,1,1,.45); lower is authored .04. */
    private static FxCurve runeBeamWidthCurve() {
        return ecb(0.04F, 0.09F, 0f, 0.45F, 0.3F, 1f, 0.7F, 1f, 1f, 0.45F);
    }

    /** Authored emitRate curve (yAxis "uv offset"): ECBCurves(0,0,.3,.3,.7,.7,1,1), lower 0 upper 1. */
    private static FxCurve scrollCurve() {
        return ecb(0f, 1f, 0f, 0f, 0.3F, 0.3F, 0.7F, 0.7F, 1f, 1f);
    }

    /**
     * taperCurve(head, tail): Curve(0, head, 0, head, head, "trail position", "width")
     * with ECBCurves(0, tail/head, 0.3, tail/head+0.1, 0.7, 0.6, 1, 1). Float arithmetic order
     * matches the generator so the serialized coefficients round-trip bit for bit.
     */
    private static FxCurve taperCurve(float head, float tail) {
        float ty = tail / head;
        return ecb(0f, head, 0f, ty, 0.3F, ty + 0.1F, 0.7F, 0.6F, 1f, 1f);
    }

    /** FxCurve(lower, upper) with one cubic Bezier segment from the authored eight ECBCurves floats. */
    private static FxCurve ecb(float lower, float upper, float px0, float py0, float cx0, float cy0,
                               float cx1, float cy1, float px1, float py1) {
        FxCubicSegment seg = new FxCubicSegment(new FxVec2(px0, py0), new FxVec2(cx0, cy0),
                new FxVec2(cx1, cy1), new FxVec2(px1, py1));
        return new FxCurve(lower, upper, List.of(seg));
    }

    // ------------------------------------------------------------------ small value helpers

    /** RandomConstant: legacy carries the explicit isDecimals bit; modern has no flag (empty). */
    private static FxNumber range(FxKernelProfile p, float min, float max, boolean legacyDecimals) {
        return new FxNumber.RandomRange(min, max, p.isLegacy() ? Optional.of(legacyDecimals) : Optional.empty());
    }

    private static FxNumber c(float value) {
        return new FxNumber.Constant(value);
    }

    private static FxAlphaStop alpha(float position, float value) {
        return new FxAlphaStop(position, value);
    }

    private static FxColor color(int argb) {
        return new FxColor(((argb >> 16) & 0xff) / 255f, ((argb >> 8) & 0xff) / 255f,
                (argb & 0xff) / 255f, ((argb >>> 24) & 0xff) / 255f);
    }
}
