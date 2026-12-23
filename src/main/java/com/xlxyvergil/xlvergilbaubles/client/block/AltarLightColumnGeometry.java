package com.xlxyvergil.xlvergilbaubles.client.block;

import com.xlxyvergil.xlvergilbaubles.altar.AltarRuneGeometry;

/**
 * Pure-Java math for the altar's straight vertical light columns. No Minecraft, GL or TCCLib
 * type is referenced here, so every axis position, width, colour, alpha wave and emitted vertex
 * can be exercised on a plain JVM.
 *
 * <p><b>One continuous straight ribbon per column.</b> Each column is parameterised once by
 * {@code u in [0, 1]} from its fixed source ({@code u = 0}) to its fixed target ({@code u = 1})
 * along the straight vertical axis {@code P(u) = lerp(source, target, u)}. There is no radial
 * offset, winding count or angular sweep. The central column rises on the altar axis from the old target
 * source height {@code y+1.0} to the sigil plane {@code y+16.0}, passing through the golden-core
 * height {@code y+4.5}; each outer column rises straight from its own {@link AltarRuneGeometry}
 * rune source at {@code y+1.0} to its destination at {@code y+16.0}. The {@code segments} value is
 * only the number of adjacent samples along this single straight ribbon used to resolve the
 * analytic alpha/colour wave smoothly on the GPU: consecutive samples share their edge position,
 * UV and RGBA, and there is no per-height emitter, glow node, fade node, texture restart or seam.</p>
 *
 * <p><b>Full widths.</b> The band is intentionally broad: the central ribbon has half-width
 * {@code 0.35} blocks (full {@code 0.70}) and every outer ribbon has half-width {@code 0.16}
 * blocks (full {@code 0.32}), constant from source to target. Only the vertex alpha fades at the
 * extreme tips.</p>
 *
 * <p><b>Camera-facing ribbon.</b> The axis tangent is the normalised source-to-target vector
 * (straight up for all altar columns). At sample {@code u} the ribbon width direction is
 * {@code normalize(cross(tangent, toCamera))}, with a stable fallback when the camera lies on the
 * axis line. The two edge vertices of a sample share the same RGBA and longitudinal UV; only
 * their cross-wise UV differs (0 at one soft edge, 1 at the other). The caller maps that
 * cross-section onto the horizontal centre line of the existing soft radial glow texture, so the
 * texture supplies a smooth bell edge across the ribbon and is never restarted along its length.</p>
 *
 * <p><b>Analytic energy flow.</b> Every point of the continuous straight trail keeps a low base
 * brightness for the whole source-to-target span. On top of that, one or more soft bright windows
 * travel upward: for pulse {@code j} of {@code count}, with
 * {@code r = frac(timeTicks / periodTicks + phaseOffset + j / count)}, its centre in parameter
 * space is {@code -width + r * (1 + 2*width)}. A pulse therefore enters at the bottom tip, climbs
 * the full column and leaves above the top tip before the next cycle; {@code r} is a sawtooth, not
 * a billboard-wide blink, so only the local part of the ribbon near the pulse centre brightens.
 * The pulse profile is {@code smoothstep(1 - |u - centre| / width)} clamped to zero outside, and it
 * modulates both vertex alpha and a gentle warm colour shift. No particle, emitter, random draw,
 * GPU state or direct GL call is involved.</p>
 */
public final class AltarLightColumnGeometry {

    // ------------------------------------------------------------------ shared timing (mirrors AltarStructureBlockEntity)

    /** Ritual fade-in and fade-out length in ticks (same as the golden core fade). */
    public static final int FADE_TICKS = 60;
    /** End of the existing ritual window: the server clears the timer at this beat. */
    public static final int TOTAL_TICKS = 677;
    /** First absorb tick, where the old lower target cue began. */
    public static final int ABSORB_START = 520;
    /** End of the absorb window (exclusive); the gentle cue has returned to zero here. */
    public static final int ABSORB_END = 617;
    /** Extra soft fade-in of each outer column after its own rune beat. */
    public static final float BEAT_FADE_TICKS = 32.0F;

    // ------------------------------------------------------------------ central column

    /** Height of the central ribbon source above the altar host bottom (the old target source height). */
    public static final float CENTRAL_SOURCE_Y = 1.0F;
    /** Height of the central ribbon target above the altar host bottom (the sigil plane). */
    public static final float CENTRAL_TARGET_Y = 16.0F;
    /** Half width of the central straight ribbon: full width 0.70 blocks. */
    public static final float CENTRAL_HALF_WIDTH = 0.35F;
    /** Fixed number of adjacent wave samples along the one continuous central ribbon. */
    public static final int CENTRAL_SEGMENTS = 96;

    // ------------------------------------------------------------------ outer columns

    /** Half width of every outer straight ribbon: full width 0.32 blocks, narrower than the centre. */
    public static final float OUTER_HALF_WIDTH = 0.16F;
    /** Fixed number of adjacent wave samples along each continuous outer ribbon. */
    public static final int OUTER_SEGMENTS = 64;

    /** Fraction of u over which vertex alpha softly fades in from the source and out into the target. */
    public static final float TIP_FADE_FRACTION = 0.085F;

    // ------------------------------------------------------------------ analytic flow / brightness

    /** Number of upward-travelling soft bright windows on the central ribbon. */
    public static final int CENTRAL_PULSE_COUNT = 2;
    /** Ticks for one central bright window to travel the full ribbon (its repetition period). */
    public static final float CENTRAL_PULSE_PERIOD_TICKS = 48.0F;
    /** Half width of a central pulse in parameter space u. */
    public static final float CENTRAL_PULSE_WIDTH = 0.105F;
    /** Persistent base alpha of the central trail at full ritual visibility. */
    public static final float CENTRAL_BASE_ALPHA = 0.18F;
    /** Additional vertex alpha at the centre of a central bright window. */
    public static final float CENTRAL_PULSE_ALPHA = 0.52F;

    /** Each outer ribbon carries one slow soft window so the twelve columns never blink in unison. */
    public static final int OUTER_PULSE_COUNT = 1;
    /** Ticks for one outer bright window to travel its full ribbon (slower/softer than the centre). */
    public static final float OUTER_PULSE_PERIOD_TICKS = 56.0F;
    /** Half width of an outer pulse in parameter space u. */
    public static final float OUTER_PULSE_WIDTH = 0.145F;
    /** Persistent base alpha of an outer trail once its beat has faded in. */
    public static final float OUTER_BASE_ALPHA = 0.12F;
    /** Additional vertex alpha at the centre of an outer bright window. */
    public static final float OUTER_PULSE_ALPHA = 0.36F;
    /** Small phase difference between neighbouring outer columns (fraction of one period per rune index). */
    public static final float OUTER_PHASE_STEP = 0.06F;

    /** Peak fractional alpha boost of the central lower ribbon during the absorb window. */
    public static final float ABSORB_BOOST = 0.45F;
    /** Blend of a bright pulse's RGB toward a lighter blue. */
    public static final float HIGHLIGHT_MIX = 0.28F;

    /** Position of azure in the global sky-blue -> azure -> deep-blue ramp. */
    public static final float MID_BLUE_STOP = 0.56F;

    // ------------------------------------------------------------------ vertex layout

    /** Floats per emitted vertex: x, y, z, u, v, r, g, b, a. */
    public static final int FLOATS_PER_VERTEX = 9;
    /** Vertices per ribbon quad (two adjacent samples on the straight ribbon). */
    public static final int VERTICES_PER_QUAD = 4;
    /** Floats per ribbon quad. */
    public static final int FLOATS_PER_QUAD = FLOATS_PER_VERTEX * VERTICES_PER_QUAD;
    /** Longitudinal texture coordinate of every ribbon vertex: the soft glow texture's horizontal centre line. */
    public static final float LONGITUDINAL_V = 0.5F;

    private static final float[] EMPTY_VERTICES = new float[0];

    // Authored altar palette, as normalised RGB.
    private static final float[] C_SKY_BLUE = rgb(0x7FC4FF);
    private static final float[] C_AZURE = rgb(0x398BFF);
    private static final float[] C_DEEP_BLUE = rgb(0x365EFF);
    private static final float[] C_LIGHT_BLUE = rgb(0xA4D6FF);

    private static final Column CENTRAL = new Column(-1, 0.0F, CENTRAL_SOURCE_Y, 0.0F, 0.0F, CENTRAL_TARGET_Y, 0.0F,
            CENTRAL_HALF_WIDTH, CENTRAL_SEGMENTS);

    private AltarLightColumnGeometry() {
    }

    /**
     * One complete straight vertical ribbon in altar-local world coordinates (origin at the centre
     * of the host block's bottom face). {@code runeIndex < 0} marks the central column; {@code 0..11}
     * are the outer columns. {@code segments} only sets the number of adjacent wave samples of this
     * one continuous straight ribbon.
     */
    public record Column(int runeIndex, float sourceX, float sourceY, float sourceZ,
                         float targetX, float targetY, float targetZ,
                         float halfWidth, int segments) {
        public Column {
            if (segments <= 0) throw new IllegalArgumentException("segments must be positive");
            if (!(halfWidth > 0.0F) || !Float.isFinite(halfWidth)) throw new IllegalArgumentException("halfWidth must be positive and finite");
            if (!Float.isFinite(sourceX) || !Float.isFinite(sourceY) || !Float.isFinite(sourceZ)
                    || !Float.isFinite(targetX) || !Float.isFinite(targetY) || !Float.isFinite(targetZ)) {
                throw new IllegalArgumentException("source and target must be finite");
            }
            if (sourceX == targetX && sourceY == targetY && sourceZ == targetZ) {
                throw new IllegalArgumentException("source and target must differ");
            }
        }

        /** True only for the central column (rune index -1). */
        public boolean isCentral() {
            return runeIndex < 0;
        }
    }

    /** The single continuous central straight ribbon: axis source (0, 1, 0) to target (0, 16, 0), full width 0.70. */
    public static Column centralColumn() {
        return CENTRAL;
    }

    /**
     * Outer straight ribbon {@code runeIndex} (0..11): its own fixed rune source at radius 6 on
     * height 1.0 straight up to its destination at height 16.0, full width 0.32.
     */
    public static Column outerColumn(int runeIndex) {
        float x = AltarRuneGeometry.sourceX(runeIndex);
        float z = AltarRuneGeometry.sourceZ(runeIndex);
        float y0 = AltarRuneGeometry.sourceY(runeIndex);
        float y1 = AltarRuneGeometry.destinationY(runeIndex);
        return new Column(runeIndex, x, y0, z, x, y1, z, OUTER_HALF_WIDTH, OUTER_SEGMENTS);
    }

    /** Floats required by the largest single ribbon, for sizing a caller-owned reusable output array. */
    public static int maxRibbonFloats() {
        return Math.max(CENTRAL_SEGMENTS, OUTER_SEGMENTS) * FLOATS_PER_QUAD;
    }

    // ------------------------------------------------------------------ master visibility from synced ritual state

    /**
     * Master alpha of one column from the BE-synced ritual timer and partial tick, with no stored
     * client state. Returns zero when the timer is negative (not running/aborted), outside
     * {@code [0, TOTAL_TICKS)}, before an outer column's own beat, or once the final fade reaches
     * zero. The central column fades in from ritual tick 0; outer column k additionally soft-fades
     * in over {@link #BEAT_FADE_TICKS} after {@link AltarRuneGeometry#lightTick(int)}. Everything
     * fades out over the last {@link #FADE_TICKS} of the ritual window. Because this is a pure
     * function of synced state, a spectator joining mid-ritual immediately sees every column whose
     * beat has passed, and an unloaded/aborted/reset altar leaves nothing behind.
     */
    public static float masterAlpha(Column column, int timer, float partialTick) {
        if (column == null || timer < 0) return 0.0F;
        float t = timer + partialTick;
        if (t <= 0.0F || t >= TOTAL_TICKS) return 0.0F;
        float fadeIn = smooth01(clamp01(t / FADE_TICKS));
        float fadeOut = smooth01(clamp01((TOTAL_TICKS - t) / FADE_TICKS));
        float global = Math.min(fadeIn, fadeOut);
        if (global <= 0.0F) return 0.0F;
        if (column.isCentral()) return global;
        float beat = AltarRuneGeometry.lightTick(column.runeIndex());
        float local = smooth01(clamp01((t - beat) / BEAT_FADE_TICKS));
        return global * local;
    }

    // ------------------------------------------------------------------ analytic waves / palette

    /**
     * Soft alpha fade along the straight ribbon: zero at the very source and target tips, rising
     * to one by {@link #TIP_FADE_FRACTION} and falling back to zero over the final fraction. It
     * affects vertex alpha only; the ribbon's geometric half-width stays constant.
     */
    public static float endpointFade(float u) {
        float c = clamp01(u);
        float rise = smooth01(clamp01(c / TIP_FADE_FRACTION));
        float fall = smooth01(clamp01((1.0F - c) / TIP_FADE_FRACTION));
        return rise * fall;
    }

    /**
     * Sum of upward-travelling pulse profiles at parameter {@code u}. Each pulse has compact
     * support in u, so the trail outside the soft windows stays at its persistent base level.
     */
    public static float pulseWave(Column column, float u, float timeTicks) {
        boolean central = column.isCentral();
        int count = central ? CENTRAL_PULSE_COUNT : OUTER_PULSE_COUNT;
        float period = central ? CENTRAL_PULSE_PERIOD_TICKS : OUTER_PULSE_PERIOD_TICKS;
        float width = central ? CENTRAL_PULSE_WIDTH : OUTER_PULSE_WIDTH;
        float phase = central ? 0.0F : outerPhaseOffset(column.runeIndex());
        float sum = 0.0F;
        for (int j = 0; j < count; j++) {
            float travel = timeTicks / period + phase + (float) j / (float) count;
            float r = travel - (float) Math.floor(travel);
            float center = -width + r * (1.0F + 2.0F * width);
            float x = 1.0F - Math.abs(u - center) / width;
            if (x > 0.0F) {
                float xi = Math.min(1.0F, x);
                sum += xi * xi * (3.0F - 2.0F * xi);
            }
        }
        return sum;
    }

    /**
     * Flow phase offset of outer rune k. The first term cancels its beat delay so its first pulse
     * enters from the bottom at the moment the column lights; the second is a small per-rune phase
     * difference so the twelve outer ribbons stay softly staggered while all are active.
     */
    public static float outerPhaseOffset(int runeIndex) {
        float beat = AltarRuneGeometry.lightTick(runeIndex);
        return -beat / OUTER_PULSE_PERIOD_TICKS + runeIndex * OUTER_PHASE_STEP;
    }

    /** Raised-sine absorb cue over [ABSORB_START, ABSORB_END]; zero outside. */
    public static float absorbBump(float timeTicks) {
        if (!(timeTicks > ABSORB_START) || !(timeTicks < ABSORB_END)) return 0.0F;
        float p = (timeTicks - ABSORB_START) / (float) (ABSORB_END - ABSORB_START);
        return (float) Math.sin(Math.PI * p);
    }

    /** Spatial weight of the absorb cue: strong on the lower central ribbon (old target span), fading above the core. */
    public static float lowerCueWeight(float u) {
        return 1.0F - smoothRange(0.18F, 0.55F, u);
    }

    /**
     * Global blue palette sampled at {@code u}; writes normalised RGB into
     * {@code out[0..2]}. The same colour is used for the persistent trail and as the base of the
     * lighter blue pulse colour.
     */
    public static void gradientColor(float u, float[] out) {
        float c = clamp01(u);
        if (c <= MID_BLUE_STOP) {
            mix(C_SKY_BLUE, C_AZURE, c / MID_BLUE_STOP, out);
        } else {
            mix(C_AZURE, C_DEEP_BLUE, (c - MID_BLUE_STOP) / (1.0F - MID_BLUE_STOP), out);
        }
    }

    /**
     * Analytic vertex colour/alpha at parameter {@code u}: persistent base trail plus any soft
     * pulse passing this point, multiplied by the endpoint alpha fade and the supplied master
     * alpha. Writes r, g, b, a into {@code out[0..3]}.
     */
    public static void style(Column column, float u, float timeTicks, float masterAlpha, float[] out) {
        style(column, u, timeTicks, masterAlpha, out, new float[3]);
    }

    private static void style(Column column, float u, float timeTicks, float masterAlpha, float[] out, float[] palette) {
        float fade = endpointFade(u);
        gradientColor(u, palette);
        float wave = pulseWave(column, u, timeTicks);
        float pulse = clamp01(wave);
        float highlight = HIGHLIGHT_MIX * pulse;
        for (int i = 0; i < 3; i++) {
            out[i] = palette[i] + (C_LIGHT_BLUE[i] - palette[i]) * highlight;
        }
        boolean central = column.isCentral();
        float baseAlpha = central ? CENTRAL_BASE_ALPHA : OUTER_BASE_ALPHA;
        float pulseAlpha = central ? CENTRAL_PULSE_ALPHA : OUTER_PULSE_ALPHA;
        float boost = 1.0F;
        if (central) {
            float bump = absorbBump(timeTicks);
            if (bump > 0.0F) boost += ABSORB_BOOST * bump * lowerCueWeight(u);
        }
        out[3] = clamp01(masterAlpha * fade * (baseAlpha + pulseAlpha * pulse) * boost);
    }

    // ------------------------------------------------------------------ mesh: one continuous camera-facing straight ribbon

    /**
     * Convenience allocating wrapper around {@link #writeRibbon}; returns a new array holding the
     * complete ribbon vertices. Layout is {@code x, y, z, u, v, r, g, b, a}
     * ({@link #FLOATS_PER_VERTEX}); every group of {@link #FLOATS_PER_QUAD} floats is one quad
     * between adjacent samples on the straight axis, ordered lower-left, lower-right, upper-right,
     * upper-left. Adjacent quads reuse the same edge position, UV and RGBA.
     */
    public static float[] ribbonVertices(Column column, float timeTicks,
                                         float camX, float camY, float camZ, float masterAlpha) {
        if (column == null) throw new NullPointerException("column");
        if (!(masterAlpha > 0.0F)) return EMPTY_VERTICES;
        float[] out = new float[column.segments() * FLOATS_PER_QUAD];
        writeRibbon(column, timeTicks, camX, camY, camZ, masterAlpha, out);
        return out;
    }

    /**
     * Writes the complete ribbon of one column into a caller-owned array with no mesh allocation
     * per frame. The caller must provide at least {@code column.segments() * FLOATS_PER_QUAD}
     * floats (see {@link #maxRibbonFloats()}); the same scratch array can be reused for every
     * column because each call overwrites exactly its own prefix.
     *
     * @return number of floats written: {@code segments * FLOATS_PER_QUAD}, or zero when master alpha is not positive
     */
    public static int writeRibbon(Column column, float timeTicks,
                                  float camX, float camY, float camZ, float masterAlpha, float[] out) {
        if (column == null) throw new NullPointerException("column");
        int segments = column.segments();
        int needed = segments * FLOATS_PER_QUAD;
        if (out == null || out.length < needed) {
            throw new IllegalArgumentException("output scratch needs at least " + needed + " floats");
        }
        if (!(masterAlpha > 0.0F)) return 0;
        float[] previousSide = new float[3];
        boolean[] hasPreviousSide = {false};
        float[] lower = new float[10];
        float[] upper = new float[10];
        float[] point = new float[3];
        float[] tangent = new float[3];
        float[] rgba = new float[4];
        float[] palette = new float[3];
        fillSample(column, 0.0F, timeTicks, masterAlpha, camX, camY, camZ,
                previousSide, hasPreviousSide, point, tangent, rgba, palette, lower);
        int o = 0;
        for (int i = 1; i <= segments; i++) {
            float u = (float) i / (float) segments;
            fillSample(column, u, timeTicks, masterAlpha, camX, camY, camZ,
                    previousSide, hasPreviousSide, point, tangent, rgba, palette, upper);
            // lower-left, lower-right, upper-right, upper-left: the two samples share edge positions, UV and RGBA.
            o = putVertex(out, o, lower[0], lower[1], lower[2], 0.0F, LONGITUDINAL_V, lower[6], lower[7], lower[8], lower[9]);
            o = putVertex(out, o, lower[3], lower[4], lower[5], 1.0F, LONGITUDINAL_V, lower[6], lower[7], lower[8], lower[9]);
            o = putVertex(out, o, upper[3], upper[4], upper[5], 1.0F, LONGITUDINAL_V, upper[6], upper[7], upper[8], upper[9]);
            o = putVertex(out, o, upper[0], upper[1], upper[2], 0.0F, LONGITUDINAL_V, upper[6], upper[7], upper[8], upper[9]);
            System.arraycopy(upper, 0, lower, 0, lower.length);
        }
        return needed;
    }

    // ------------------------------------------------------------------ internals

    /** Straight axis point at u, written into out[0..2]: exact source at u=0 and exact target at u=1. */
    private static void axisPoint(Column column, float u, float[] out) {
        float c = clamp01(u);
        out[0] = lerp(column.sourceX(), column.targetX(), c);
        out[1] = lerp(column.sourceY(), column.targetY(), c);
        out[2] = lerp(column.sourceZ(), column.targetZ(), c);
    }

    /** Unit tangent of the straight ribbon axis, written into out[0..2]. */
    private static void axisTangent(Column column, float[] out) {
        float tx = column.targetX() - column.sourceX();
        float ty = column.targetY() - column.sourceY();
        float tz = column.targetZ() - column.sourceZ();
        float len = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        out[0] = tx / len;
        out[1] = ty / len;
        out[2] = tz / len;
    }

    /**
     * Samples one point along the straight ribbon: left/right edge positions at constant half-width
     * plus shared RGBA. Output layout: left xyz (0..2), right xyz (3..5), r,g,b,a (6..9).
     */
    private static void fillSample(Column column, float u, float timeTicks, float masterAlpha,
                                   float camX, float camY, float camZ,
                                   float[] previousSide, boolean[] hasPreviousSide,
                                   float[] point, float[] tangent, float[] rgba, float[] palette, float[] out) {
        axisPoint(column, u, point);
        axisTangent(column, tangent);

        float vx = camX - point[0];
        float vy = camY - point[1];
        float vz = camZ - point[2];
        float viewLength = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (viewLength > 1.0e-8F) {
            vx /= viewLength;
            vy /= viewLength;
            vz /= viewLength;
        } else {
            vx = 0.0F;
            vy = 0.0F;
            vz = 1.0F;
        }

        // Camera-facing width axis: perpendicular to both the straight axis tangent and the view ray.
        float sx = tangent[1] * vz - tangent[2] * vy;
        float sy = tangent[2] * vx - tangent[0] * vz;
        float sz = tangent[0] * vy - tangent[1] * vx;
        float sideLength = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sideLength < 1.0e-6F) {
            // Camera lies on the vertical axis: fall back to tangent x world-up, then tangent x world-X.
            sx = -tangent[2];
            sy = 0.0F;
            sz = tangent[0];
            sideLength = (float) Math.sqrt(sx * sx + sz * sz);
            if (sideLength < 1.0e-6F) {
                sx = 0.0F;
                sy = tangent[2];
                sz = -tangent[1];
                sideLength = (float) Math.sqrt(sy * sy + sz * sz);
            }
        }
        sx /= sideLength;
        sy /= sideLength;
        sz /= sideLength;
        if (hasPreviousSide[0]) {
            float dot = sx * previousSide[0] + sy * previousSide[1] + sz * previousSide[2];
            if (dot < 0.0F) {
                sx = -sx;
                sy = -sy;
                sz = -sz;
            }
        }
        previousSide[0] = sx;
        previousSide[1] = sy;
        previousSide[2] = sz;
        hasPreviousSide[0] = true;

        float half = column.halfWidth();
        out[0] = point[0] - sx * half;
        out[1] = point[1] - sy * half;
        out[2] = point[2] - sz * half;
        out[3] = point[0] + sx * half;
        out[4] = point[1] + sy * half;
        out[5] = point[2] + sz * half;
        style(column, u, timeTicks, masterAlpha, rgba, palette);
        out[6] = rgba[0];
        out[7] = rgba[1];
        out[8] = rgba[2];
        out[9] = rgba[3];
    }

    private static int putVertex(float[] out, int offset, float x, float y, float z, float u, float v,
                                 float r, float g, float b, float a) {
        out[offset] = x;
        out[offset + 1] = y;
        out[offset + 2] = z;
        out[offset + 3] = u;
        out[offset + 4] = v;
        out[offset + 5] = r;
        out[offset + 6] = g;
        out[offset + 7] = b;
        out[offset + 8] = a;
        return offset + FLOATS_PER_VERTEX;
    }

    private static void mix(float[] a, float[] b, float t, float[] out) {
        for (int i = 0; i < 3; i++) {
            out[i] = a[i] + (b[i] - a[i]) * t;
        }
    }

    private static float[] rgb(int argb) {
        return new float[]{((argb >> 16) & 0xFF) / 255.0F, ((argb >> 8) & 0xFF) / 255.0F, (argb & 0xFF) / 255.0F};
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float v) {
        return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
    }

    private static float smooth01(float x) {
        float c = clamp01(x);
        return c * c * (3.0F - 2.0F * c);
    }

    private static float smoothRange(float edge0, float edge1, float x) {
        return smooth01((x - edge0) / (edge1 - edge0));
    }
}
