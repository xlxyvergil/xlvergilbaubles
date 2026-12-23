package com.xlxyvergil.xlvergilbaubles.fx.contract.shard.altarambient;

import com.xlxyvergil.tcclib.client.fx.api.FxAlphaStop;
import com.xlxyvergil.tcclib.client.fx.api.FxAssetId;
import com.xlxyvergil.tcclib.client.fx.api.FxBlendMode;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomChannel;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomControl;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomProfile;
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
import com.xlxyvergil.tcclib.client.fx.api.FxNoise;
import com.xlxyvergil.tcclib.client.fx.api.FxNoiseQuality;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbital;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbitalMode;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleBirth;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleOverLifetime;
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
import com.xlxyvergil.tcclib.client.fx.api.FxVec2;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.client.fx.api.FxVector;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;
import com.xlxyvergil.xlvergilbaubles.fx.contract.AltarAmbientService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * XLVB altar ambient slice C5 (first slice): immutable, authored definitions for the seven
 * resident altar effects of this Minecraft line, built only on the public {@code fx.api} port.
 *
 * <p>This class is the 1.21.1 NeoForge build: {@link #PROFILE} is
 * {@link FxKernelProfile#MODERN_1_21_1}, {@code SIGIL_HALF} is 32.0F (so ring radii and
 * {@code SIGIL_RING_R} are twice the 1.20.1 line values, never copied across) and the single
 * shared Bloom control is {@code GLOBAL_POST} with neutral per-layer bindings. Every value below is transcribed
 * from this project's own {@code client.fx.AltarFxAssets} (GEN_VERSION 15) and was cross-checked
 * against the real generated resources under
 * {@code baseline/resources/X21/run-client/ldlib2/assets/xlvergilbaubles/fx/}. It does NOT read,
 * parse or copy Photon/LDLib resources or classes at runtime.</p>
 *
 * <p>Scope of this slice: definitions only. No facade/controller/adapter, no client event, no
 * renderer, no default-path change; the existing Photon generator and {@code AltarPhotonEffects}
 * stay untouched and remain the default. {@code altar_sigil_glow} is deliberately not defined.</p>
 *
 * <p>One runtime/profile/backend per version: {@link #sharedVersionBloomProfile()} returns the
 * canonical single version-level Bloom profile (record-equal to the TCCLib workbench profile of
 * the same line) so altar and workbench definitions can be registered into the same
 * {@code FxKernelRuntime}. All seven definitions reference that same profile; the modern line
 * uses one {@code GLOBAL_POST} channel ({@code tcclib_wb_global}) with neutral per-layer
 * bindings and never opens a second whole-frame Bloom pass for the altar.</p>
 *
 * <p>Not authored by Photon and therefore our own deterministic inputs (locked by the regression
 * snapshot, never claimed to equal Photon's RNG sequence): the per-definition base {@code seed}s,
 * the random-gradient owner salt {@code 0x77C1B0A5D0EE} (same candidate convention as C3), the
 * material mapping of the authored {@code minecraft:textures/particle/glow.png} sprite onto the
 * own procedural {@code tcclib:fx/spark_star} sprite, and the trail residual-fade flag. Values
 * authored in the resource but not representable in the frozen port (texture discard threshold,
 * lights block/sky values, renderer shade) are retained verbatim in the definition
 * {@code parameters} map for migration/diagnostics; the kernel does not simulate those fields.
 * See C5-ALTAR-AMBIENT-HANDOFF.md for the complete gap table.</p>
 */
public final class AltarAmbientDefinitions implements AltarAmbientService {

    public static final String NAMESPACE = "xlvergilbaubles";

    public static final String RING = "altar_ring";
    public static final String RING_INNER = "altar_ring_inner";
    public static final String RING_OUTER = "altar_ring_outer";
    public static final String SIGIL_DUST = "altar_sigil_dust";
    public static final String RUNE_SPARK = "altar_rune_spark";
    public static final String VEIL = "altar_veil";
    public static final String EDGE_OVERFLOW = "altar_edge_overflow";

    /** Generated by AltarFxAssets but bound-excluded and intentionally NOT implemented. */
    public static final String SIGIL_GLOW_DISABLED = "altar_sigil_glow";

    private static final List<String> AMBIENT_NAMES = List.of(
            RING, RING_INNER, RING_OUTER, SIGIL_DUST, RUNE_SPARK, VEIL, EDGE_OVERFLOW);

    /** This project is the 1.21.1 NeoForge line; the legacy build sets these three constants differently. */
    public static final FxKernelProfile PROFILE = FxKernelProfile.MODERN_1_21_1;
    public static final float SIGIL_Y = 16.0F;
    public static final float SIGIL_HALF = 32.0F;
    /** Material TextureMaterial.discardThreshold serialized by this line (1.x 0.01, 2.x 0.1). */
    public static final float DISCARD_THRESHOLD = 0.1F;

    /** AltarFxAssets: SIGIL_RING_R = 160.2F * (SIGIL_HALF / 234.0F), evaluated in float. */
    public static final float SIGIL_RING_R = 160.2F * (SIGIL_HALF / 234.0F);

    // Authored ARGB colours (AltarFxAssets default palette).
    private static final int C_GOLD = 0xFFFFD27A;
    private static final int C_PINK = 0xFFFF8FE4;
    private static final int C_VIOLET = 0xFFC05CFF;
    private static final int C_WHITE_HOT = 0xFFFFF3D6;
    private static final int BLOOM_TINT = 0xFFE7C0FF;

    // Own deterministic seeds (not from the resource; see class javadoc).
    private static final long SEED_RING = 0x584C564200000001L;
    private static final long SEED_RING_INNER = 0x584C564200000002L;
    private static final long SEED_RING_OUTER = 0x584C564200000003L;
    private static final long SEED_SIGIL_DUST = 0x584C564200000004L;
    private static final long SEED_RUNE_SPARK = 0x584C564200000005L;
    private static final long SEED_VEIL = 0x584C564200000006L;
    private static final long SEED_EDGE_OVERFLOW = 0x584C564200000007L;

    /** Candidate owner salt matching the C3 random-gradient convention (not a Photon RNG oracle). */
    private static final long RANDOM_GRADIENT_SALT = 0x77C1B0A5D0EEL;

    /** Canonical ids of the single version-wide Bloom profile, identical to the TCCLib C3 workbench profile. */
    private static final String SHARED_LEGACY_PROFILE_ID = "tcclib-wb-1.20.1-per-emitter";
    private static final String SHARED_MODERN_PROFILE_ID = "tcclib-wb-1.21.1-global-post";
    private static final String SHARED_MODERN_CHANNEL_ID = "tcclib_wb_global";

    // Own assets only (fx-render FxOwnAssets registry): the authored glow.png is a crisp 8x8
    // four-point sprite; C3b already mapped that authored asset to our own spark_star + NEAREST.
    private static final FxAssetId OWN_PARTICLE_SPRITE = new FxAssetId("tcclib", "fx/spark_star");
    private static final FxAssetId OWN_SHADER = new FxAssetId("tcclib", "fx/builtin_world");

    private static final FxVec3 ONE = new FxVec3(1f, 1f, 1f);
    private static final FxVec3 AXIS_Y = new FxVec3(0f, 1f, 0f);
    private static final FxVector ZERO_VEC = new FxVector(c(0f), c(0f), c(0f));
    private static final long LIGHTS_BLOCK = 15L;
    private static final long LIGHTS_SKY = 15L;

    private AltarAmbientDefinitions() {
    }

    // ------------------------------------------------------------------ public entry (shared with future glue)

    /** This build's kernel profile (legacy 1.20.1 here). */
    public static FxKernelProfile profile() {
        return PROFILE;
    }

    /** The seven ambient effect paths in authored order. */
    public static List<String> names() {
        return AMBIENT_NAMES;
    }

    public static FxEffectId id(String path) {
        return new FxEffectId(NAMESPACE, path);
    }

    /**
     * The single canonical version-wide Bloom profile. For one runtime/profile/backend per version
     * the altar definitions must share this exact record with the other TCCLib FX content; the
     * returned value is record-equal to {@code FxWorkbenchDefinitions.bloomProfile(profile)} for
     * the same line. {@code GLOBAL_POST} has one channel only and the altar never adds a pass.
     */
    public static FxBloomProfile sharedVersionBloomProfile() {
        return sharedVersionBloomProfile(PROFILE);
    }

    public static FxBloomProfile sharedVersionBloomProfile(FxKernelProfile profile) {
        if (profile != PROFILE) {
            throw new IllegalArgumentException("AltarAmbientDefinitions (" + PROFILE.id()
                    + ") cannot author " + (profile == null ? "null" : profile.id())
                    + ": each MC line keeps its own radii/space/colour profile");
        }
        if (profile.isLegacy()) {
            // Canonical TCCLib C3 legacy profile (1.7 strength / 3 RGBA8 stages / no HDR). Values
            // are inherited verbatim so both definition sets are accepted by one FxKernelRuntime.
            return new FxBloomProfile(SHARED_LEGACY_PROFILE_ID, FxBloomControl.PER_EMITTER, true, List.of(),
                    bloomParams(1.7f, 0.0f, 0.5f, 1.0f, 1.0f, 3f, 0f));
        }
        // Canonical TCCLib C3 modern profile: one shared GLOBAL_POST channel. Numbers remain the
        // C3 candidate calibration inputs (Photon 2.2.12 real config: mip 5, threshold 1.001,
        // intensity 0.7), not re-tuned by the altar slice and not a verified visual parameter set.
        FxBloomChannel channel = new FxBloomChannel(SHARED_MODERN_CHANNEL_ID, true, new FxColor(1f, 1f, 1f, 1f),
                bloomParams(1.0f, 0.55f, 0.5f, 1.0f, 1.0f, 5f, 0f));
        return new FxBloomProfile(SHARED_MODERN_PROFILE_ID, FxBloomControl.GLOBAL_POST, true, List.of(channel),
                bloomParams(1.0f, 0.55f, 0.5f, 1.0f, 1.0f, 5f, 0f));
    }

    /**
     * Seven immutable definitions for this build's profile, all sharing the canonical version
     * Bloom profile. The returned list is a fresh immutable snapshot; the definitions themselves
     * are immutable and safe to share across instances.
     */
    public static List<FxEffectDefinition> definitions() {
        return definitions(PROFILE);
    }

    public static List<FxEffectDefinition> definitions(FxKernelProfile profile) {
        if (profile != PROFILE) {
            throw new IllegalArgumentException("AltarAmbientDefinitions (" + PROFILE.id()
                    + ") cannot build definitions for " + (profile == null ? "null" : profile.id())
                    + ": 1.20.1 and 1.21.1 radii/space/colour/legacy flags must not be mixed");
        }
        return build(profile, sharedVersionBloomProfile(profile));
    }

    /**
     * Builds the table against a caller-supplied shared version profile. The supplied profile must
     * be record-equal to {@link #sharedVersionBloomProfile()} (one runtime accepts one global
     * profile); anything else is rejected instead of silently opening another Bloom setup.
     */
    public static List<FxEffectDefinition> definitions(FxBloomProfile sharedVersionProfile) {
        FxBloomProfile canonical = sharedVersionBloomProfile();
        if (!canonical.equals(sharedVersionProfile)) {
            throw new IllegalArgumentException("altar definitions require the canonical shared version Bloom profile '"
                    + canonical.profileId() + "' (" + canonical.control() + "), got " + sharedVersionProfile);
        }
        return build(PROFILE, canonical);
    }

    private static List<FxEffectDefinition> build(FxKernelProfile p, FxBloomProfile bloom) {
        List<FxEffectDefinition> out = new ArrayList<>(7);
        // Three rotating blade rings: radius = SIGIL_HALF * factor, orbital Y, rate = input * 3.5.
        out.add(ring(p, bloom, RING, SEED_RING, 0.50F, 2.5F, 2.0F, C_GOLD, C_PINK));
        out.add(ring(p, bloom, RING_INNER, SEED_RING_INNER, 0.57F, -2.0F, 1.6F, C_PINK, C_VIOLET));
        out.add(ring(p, bloom, RING_OUTER, SEED_RING_OUTER, 0.85F, 1.5F, 1.2F, C_VIOLET, C_GOLD));
        out.add(sigilDust(p, bloom));
        out.add(runeSpark(p, bloom));
        out.add(veil(p, bloom));
        out.add(edgeOverflow(p, bloom));
        return Collections.unmodifiableList(out);
    }

    // ------------------------------------------------------------------ three rotating rings

    private static FxEffectDefinition ring(FxKernelProfile p, FxBloomProfile bloom, String name, long seed,
                                           float radiusFactor, float orbitY, float rateInput, int colorA, int colorB) {
        float radius = SIGIL_HALF * radiusFactor;
        FxSpawnShapeSpec shape = new FxSpawnShapeSpec(FxSpawnShape.CIRCLE, radius, 0f, AXIS_Y,
                FxRadialDistribution.VERSION_PROFILE, 0.05F);
        // new RandomGradient(); copyGradient(color0, colorA, colorA); copyGradient(color1, colorB, colorB).
        FxColorSource startColor = randomBetween(gradient(colorA, colorA), gradient(colorB, colorB));
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, 30f, 50f, false), c(0f), c(0.16F), startColor, 0f, new FxVec3(0f, SIGIL_Y, 0f));
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(rateInput * 3.5F), Optional.empty(), 360, 0, 200, true);
        // colorOverLifetime: default white RGB + addAlpha(0,0), addAlpha(0.5,0.9), addAlpha(1,0).
        FxColorSource fade = whiteFade(
                alpha(0f, 1f), alpha(0f, 0f), alpha(0.5F, 0.9F), alpha(1f, 0f), alpha(1f, 1f));
        FxParticleOverLifetime over = new FxParticleOverLifetime(c(1f), fade, c(0f));
        // velocityOverLifetime enabled: orbital (0, orbitY, 0), zero linear/offset, speed modifier 1.
        FxOrbital orbital = orbital(p, orbitY, ZERO_VEC);
        FxMotion motion = new FxMotion(ZERO_VEC, Optional.of(orbital), Optional.empty(),
                FxSimulationSpace.LOCAL, forceMode(p), false, Optional.empty(), Optional.empty());
        FxMaterial particleMat = particleMaterial();
        FxBloomBinding bind = layerBloom(p, name);
        // trails: ratio .9, lifetime const .7, time 14, minVertexDistance .05, taper(.35,.04).
        FxTrailSpec trail = trail(p, 0.9F, 0.7F, 14, 0.05F, taperCurve(0.35F, 0.04F), whiteOpaqueGradient(), bind);
        FxParticleEmitter emitter = new FxParticleEmitter("ring", true, FxSimulationSpace.LOCAL,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.of(trail), particleMat, bind);
        Map<String, FxNumber> params = commonParams();
        params.put("authored.radiusFactor", c(radiusFactor));
        params.put("authored.orbitY", c(orbitY));
        params.put("authored.rateInput", c(rateInput));
        params.put("authored.rateMultiplier", c(3.5F));
        return new FxEffectDefinition(id(name), seed, bloom, List.of(emitter), List.of(), freeze(params));
    }

    // ------------------------------------------------------------------ sigil dust (world, continuous noise)

    private static FxEffectDefinition sigilDust(FxKernelProfile p, FxBloomProfile bloom) {
        boolean legacy = p.isLegacy();
        float radius = SIGIL_RING_R * 1.05F;
        FxSpawnShapeSpec shape = new FxSpawnShapeSpec(FxSpawnShape.CIRCLE, radius, 0f, AXIS_Y,
                FxRadialDistribution.VERSION_PROFILE, 1.0F);
        // copyGradient(color0, C_GOLD, C_WHITE_HOT); copyGradient(color1, C_PINK, C_VIOLET).
        FxColorSource startColor = randomBetween(gradient(C_GOLD, C_WHITE_HOT), gradient(C_PINK, C_VIOLET));
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, 50f, 90f, false), c(0f), c(0.06F), startColor, 0f, new FxVec3(0f, SIGIL_Y, 0f));
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(4.5F), Optional.empty(), 400, 0, 240, true);
        FxColorSource fade = whiteFade(
                alpha(0f, 1f), alpha(0f, 0f), alpha(0.3F, 0.7F), alpha(0.7F, 0.5F), alpha(1f, 0f), alpha(1f, 1f));
        FxParticleOverLifetime over = new FxParticleOverLifetime(c(1f), fade, c(0f));
        FxVector linear = new FxVector(c(0f), c(-0.35F), c(0f));
        FxOrbital orbital = orbital(p, 0.15F, ZERO_VEC);
        // Legacy 1.20.1 NoiseSetting has no legacy flag (Optional.empty) and serializes Noise2D.
        // Modern 1.21.1 authors setLegacy(true) and serializes Noise3D; both are preserved per line.
        FxNoise noise = new FxNoise(legacy ? FxNoiseQuality.NOISE_2D : FxNoiseQuality.NOISE_3D,
                legacy ? Optional.empty() : Optional.of(Boolean.TRUE),
                c(0.6F), new FxVector(c(0.12F), c(0.06F), c(0.12F)), c(0f), c(0f));
        FxMotion motion = new FxMotion(linear, Optional.of(orbital), Optional.empty(),
                FxSimulationSpace.LOCAL, forceMode(p), false, Optional.empty(), Optional.of(noise));
        FxMaterial particleMat = particleMaterial();
        FxBloomBinding bind = layerBloom(p, SIGIL_DUST);
        // trails.enable = 0 in both lines: no FxTrailSpec is attached.
        FxParticleEmitter emitter = new FxParticleEmitter("sigil_dust", true, FxSimulationSpace.WORLD,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.empty(), particleMat, bind);
        Map<String, FxNumber> params = commonParams();
        params.put("authored.radiusFactor", c(1.05F));
        params.put("authored.sigilRingR", c(SIGIL_RING_R));
        return new FxEffectDefinition(id(SIGIL_DUST), SEED_SIGIL_DUST, bloom, List.of(emitter), List.of(), freeze(params));
    }

    // ------------------------------------------------------------------ rune spark (world, short trail)

    private static FxEffectDefinition runeSpark(FxKernelProfile p, FxBloomProfile bloom) {
        FxSpawnShapeSpec shape = new FxSpawnShapeSpec(FxSpawnShape.CIRCLE, SIGIL_RING_R, 0f, AXIS_Y,
                FxRadialDistribution.VERSION_PROFILE, 0.12F);
        // copyGradient(color0, C_WHITE_HOT, C_GOLD); copyGradient(color1, C_PINK, C_WHITE_HOT).
        FxColorSource startColor = randomBetween(gradient(C_WHITE_HOT, C_GOLD), gradient(C_PINK, C_WHITE_HOT));
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, 10f, 18f, false), range(p, 0.3F, 0.8F, true), c(0.075F), startColor, 0f, new FxVec3(0f, SIGIL_Y, 0f));
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(2.2F), Optional.empty(), 140, 0, 160, true);
        // colorOverLifetime is disabled in the resource (legacy: enable=0 default white gradient;
        // modern: omitted leaving only _enable=0). The identity white gradient is the exact no-op
        // equivalent accepted by the kernel (which always multiplies the lifetime colour).
        FxColorSource identity = whiteOpaqueGradient();
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(sizeShrinkCurve()), identity, c(0f));
        FxVector linear = new FxVector(c(0f), c(0.25F), c(0f));
        FxOrbital orbital = orbital(p, 0f, ZERO_VEC);
        FxMotion motion = new FxMotion(linear, Optional.of(orbital), Optional.empty(),
                FxSimulationSpace.LOCAL, forceMode(p), false, Optional.empty(), Optional.empty());
        FxMaterial particleMat = particleMaterial();
        FxBloomBinding bind = layerBloom(p, RUNE_SPARK);
        // trails: ratio .6, lifetime const .5, time 6, minVertexDistance .05, taper(.02,.002).
        FxTrailSpec trail = trail(p, 0.6F, 0.5F, 6, 0.05F, taperCurve(0.02F, 0.002F), whiteOpaqueGradient(), bind);
        FxParticleEmitter emitter = new FxParticleEmitter("rune_spark", true, FxSimulationSpace.WORLD,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.of(trail), particleMat, bind);
        Map<String, FxNumber> params = commonParams();
        params.put("authored.radiusFactor", c(1.0F));
        params.put("authored.sigilRingR", c(SIGIL_RING_R));
        return new FxEffectDefinition(id(RUNE_SPARK), SEED_RUNE_SPARK, bloom, List.of(emitter), List.of(), freeze(params));
    }

    // ------------------------------------------------------------------ veil (world, long trailing curtain)

    private static FxEffectDefinition veil(FxKernelProfile p, FxBloomProfile bloom) {
        float radius = SIGIL_RING_R * 1.02F;
        FxSpawnShapeSpec shape = new FxSpawnShapeSpec(FxSpawnShape.CIRCLE, radius, 0f, AXIS_Y,
                FxRadialDistribution.VERSION_PROFILE, 0.04F);
        // copyGradient(color0, C_GOLD, C_PINK); copyGradient(color1, C_VIOLET, C_PINK).
        FxColorSource startColor = randomBetween(gradient(C_GOLD, C_PINK), gradient(C_VIOLET, C_PINK));
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, 40f, 70f, false), c(0f), c(0.05F), startColor, 0f, new FxVec3(0f, SIGIL_Y, 0f));
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(5.0F), Optional.empty(), 200, 0, 200, true);
        FxColorSource fade = whiteFade(
                alpha(0f, 1f), alpha(0f, 0f), alpha(0.15F, 0.75F), alpha(0.6F, 0.45F), alpha(1f, 0f), alpha(1f, 1f));
        FxParticleOverLifetime over = new FxParticleOverLifetime(c(1f), fade, c(0f));
        FxVector linear = new FxVector(c(0f), c(-0.9F), c(0f));
        FxOrbital orbital = orbital(p, 0.12F, ZERO_VEC);
        FxMotion motion = new FxMotion(linear, Optional.of(orbital), Optional.empty(),
                FxSimulationSpace.LOCAL, forceMode(p), false, Optional.empty(), Optional.empty());
        FxMaterial particleMat = particleMaterial();
        FxBloomBinding bind = layerBloom(p, VEIL);
        // trails: ratio 1.0, lifetime const .7, time 14, minVertexDistance .08, taper(.03,.003),
        // colorOverTrail tailFade = default Gradient + addAlpha(0,0) + addAlpha(1,1) (raw duplicates kept).
        FxColorSource tailFade = whiteFade(alpha(0f, 1f), alpha(0f, 0f), alpha(1f, 1f), alpha(1f, 1f));
        FxTrailSpec trail = trail(p, 1.0F, 0.7F, 14, 0.08F, taperCurve(0.03F, 0.003F), tailFade, bind);
        FxParticleEmitter emitter = new FxParticleEmitter("veil", true, FxSimulationSpace.WORLD,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.of(trail), particleMat, bind);
        Map<String, FxNumber> params = commonParams();
        params.put("authored.radiusFactor", c(1.02F));
        params.put("authored.sigilRingR", c(SIGIL_RING_R));
        return new FxEffectDefinition(id(VEIL), SEED_VEIL, bloom, List.of(emitter), List.of(), freeze(params));
    }

    // ------------------------------------------------------------------ edge overflow (world, rising short trail)

    private static FxEffectDefinition edgeOverflow(FxKernelProfile p, FxBloomProfile bloom) {
        FxSpawnShapeSpec shape = new FxSpawnShapeSpec(FxSpawnShape.CIRCLE, SIGIL_RING_R, 0f, AXIS_Y,
                FxRadialDistribution.VERSION_PROFILE, 0.10F);
        // copyGradient(color0, C_GOLD, C_PINK); copyGradient(color1, C_PINK, C_VIOLET).
        FxColorSource startColor = randomBetween(gradient(C_GOLD, C_PINK), gradient(C_PINK, C_VIOLET));
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(p, 16f, 26f, false), range(p, 0.4F, 0.9F, true), c(0.08F), startColor, 0f, new FxVec3(0f, SIGIL_Y, 0f));
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(3.5F), Optional.empty(), 160, 0, 180, true);
        FxColorSource fade = whiteFade(
                alpha(0f, 1f), alpha(0f, 0f), alpha(0.2F, 0.8F), alpha(1f, 0f), alpha(1f, 1f));
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(sizeShrinkCurve()), fade, c(0f));
        FxVector linear = new FxVector(c(0f), c(0.7F), c(0f));
        FxOrbital orbital = orbital(p, 0f, ZERO_VEC);
        // The generated resource disables physics (gravity/friction/collision) and force on both
        // lines; only velocityOverLifetime is enabled, so no fabricated gravity/force is added here.
        FxMotion motion = new FxMotion(linear, Optional.of(orbital), Optional.empty(),
                FxSimulationSpace.LOCAL, forceMode(p), false, Optional.empty(), Optional.empty());
        FxMaterial particleMat = particleMaterial();
        FxBloomBinding bind = layerBloom(p, EDGE_OVERFLOW);
        // trails: ratio .7, lifetime const .5, time 7, minVertexDistance .05, taper(.25,.03).
        FxTrailSpec trail = trail(p, 0.7F, 0.5F, 7, 0.05F, taperCurve(0.25F, 0.03F), whiteOpaqueGradient(), bind);
        FxParticleEmitter emitter = new FxParticleEmitter("edge_overflow", true, FxSimulationSpace.WORLD,
                Optional.empty(), identityTransform(), emission, birth, over, motion, Optional.of(trail), particleMat, bind);
        Map<String, FxNumber> params = commonParams();
        params.put("authored.radiusFactor", c(1.0F));
        params.put("authored.sigilRingR", c(SIGIL_RING_R));
        return new FxEffectDefinition(id(EDGE_OVERFLOW), SEED_EDGE_OVERFLOW, bloom, List.of(emitter), List.of(), freeze(params));
    }

    // ------------------------------------------------------------------ shared builders (authored values only)

    /** colorOverLifetime gradient: default white RGB stops + the authored addAlpha stop list verbatim. */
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

    private static FxOrbital orbital(FxKernelProfile p, float orbitalY, FxVector centerOffset) {
        // 1.20.1 resource format has neither radial nor authored velocity space field: empty.
        // 1.21.1 serializes radial constant 0 and space "Local" on every enabled module: carried verbatim.
        Optional<FxNumber> radial = p.isLegacy() ? Optional.empty() : Optional.of(c(0f));
        Optional<FxSimulationSpace> space = p.isLegacy() ? Optional.empty() : Optional.of(FxSimulationSpace.LOCAL);
        return new FxOrbital(FxOrbitalMode.ANGULAR_VELOCITY,
                new FxVector(c(0f), c(orbitalY), c(0f)), centerOffset, c(1f), radial, space);
    }

    /** Modern force block carries mode Acceleration (even disabled); legacy format has no such field. */
    private static Optional<FxForceMode> forceMode(FxKernelProfile p) {
        return p.isLegacy() ? Optional.empty() : Optional.of(FxForceMode.ACCELERATION);
    }

    /**
     * FxMaterial transcription of the authored layer: TextureMaterial(glow.png), additive
     * SRC_ALPHA/ONE, depthTest true, depthMask false, cull true, billboard/camera-facing,
     * emissive/unlit. Own runtime asset mapping and unrepresented fields are documented on the class.
     */
    private static FxMaterial particleMaterial() {
        return new FxMaterial(OWN_PARTICLE_SPRITE, FxTextureFilter.NEAREST, FxBlendMode.ADDITIVE,
                true, false, true, false, FxDisplayPlane.CAMERA_FACING, Optional.of(OWN_SHADER), "");
    }

    /**
     * Per-layer Bloom binding for the version's single shared profile. Legacy (PER_EMITTER): both
     * lines author renderer.bloomEffect=1 with tint #E7C0FF on every ambient particle and trail
     * layer. Modern (GLOBAL_POST): no per-layer switch exists; neutral tint feeds the one shared
     * channel. Channel ids only label the layer; no second post-process is created here.
     */
    private static FxBloomBinding layerBloom(FxKernelProfile p, String effectPath) {
        if (p.isLegacy()) {
            return new FxBloomBinding(true, color(BLOOM_TINT), "xlvb_" + effectPath);
        }
        return new FxBloomBinding(true, new FxColor(1f, 1f, 1f, 1f), SHARED_MODERN_CHANNEL_ID);
    }

    /**
     * Attached-trail transcription. Every enabled ambient trail authors: ratio, lifetime constant
     * fraction of particle life (0.7/0.5/1.0/0.5), time, minVertexDistance, taper widthOverTrail,
     * Stretch UV, sizeAffectsWidth=1, dieWithParticles=0, inheritParticleColor=1, smooth=false,
     * parallelRendering=false, white colorOverLifetime; only veil overrides colorOverTrail alpha.
     * residualFade=true is our residual semantics choice for normal stops (hard discard still purges).
     */
    private static FxTrailSpec trail(FxKernelProfile p, float ratio, float lifeFraction, int configuredTime,
                                     float minVertexDistance, FxCurve widthCurve, FxColorSource colorOverTrail,
                                     FxBloomBinding bloom) {
        return new FxTrailSpec(ratio,
                new FxTrailLifetime.FractionOfParticleLife(c(lifeFraction), true), c(configuredTime),
                new FxNumber.CurveValue(widthCurve), FxTrailWidthBasis.WORLD_HALF_WIDTH,
                true, false, true, colorOverTrail, whiteOpaqueGradient(), particleMaterial(), bloom,
                false, minVertexDistance, FxTrailUvMode.STRETCH, new FxVec2(1f, 1f), false, true);
    }

    private static FxTransform identityTransform() {
        return new FxTransform(new FxVec3(0f, 0f, 0f), FxQuat.IDENTITY, ONE);
    }

    private static Map<String, FxNumber> commonParams() {
        Map<String, FxNumber> m = new LinkedHashMap<>();
        m.put("authored.sigilHalf", c(SIGIL_HALF));
        m.put("authored.sigilY", c(SIGIL_Y));
        // Authored in the resource material/renderer modules but not representable in FxMaterial:
        m.put("authored.discardThreshold", c(DISCARD_THRESHOLD));
        m.put("authored.lightsBlockLight", c((float) LIGHTS_BLOCK));
        m.put("authored.lightsSkyLight", c((float) LIGHTS_SKY));
        m.put("authored.rendererShade", c(1f));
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

    /**
     * AltarFxAssets.taperCurve(head, tail): Curve(0, head, 0, head, head, "trail position", "width")
     * with ECBCurves(0, tail/head, 0.3, tail/head+0.1, 0.7, 0.6, 1, 1). Float arithmetic order
     * matches the generator so the serialized coefficients round-trip bit for bit.
     */
    private static FxCurve taperCurve(float head, float tail) {
        float ty = tail / head;
        return ecb(0f, head, 0f, ty, 0.3F, ty + 0.1F, 0.7F, 0.6F, 1f, 1f);
    }

    /** sizeOverLifetime shrink: Curve(0, 1, 0, 1, 1) + ECBCurves(0, 1, 0.3, 0.7, 0.7, 0.3, 1, 0), lower 0 upper 1. */
    private static FxCurve sizeShrinkCurve() {
        return ecb(0f, 1f, 0f, 1f, 0.3F, 0.7F, 0.7F, 0.3F, 1f, 0f);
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
