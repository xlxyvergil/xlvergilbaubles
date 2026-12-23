package com.xlxyvergil.xlvergilbaubles.altar;

/**
 * Shared, pure-Java facts about the twelve ritual positions and their lighting beat.
 *
 * <p>These are the same twelve clock positions the former {@code altar_rune_beams} used as its
 * source/destination geometry, now kept as plain data for the client-side straight vertical light columns.
 * Coordinates are relative to the altar host origin at the centre of the bottom face
 * ({@code (hx + 0.5, hy, hz + 0.5)}). Every rune k sits on the radius-6 ring at
 * {@code (localX[k], 1.0, localZ[k])} and its column target is straight above at
 * {@code (localX[k], 16.0, localZ[k])}: source height 1.0, destination height 16.0,
 * vertical travel 15.0 blocks.</p>
 *
 * <p>The lighting beat mirrors {@code AltarStructureBlockEntity.RUNE_START / RUNE_STEP /
 * RUNE_COUNT}: rune k starts at tick {@code 40 + 40 * k}. This class has no Minecraft, GL or TCCLib
 * dependency, so the geometry stays directly testable on a plain JVM.</p>
 */
public final class AltarRuneGeometry {

    /** Number of ritual rune positions around the altar (same as the pedestal ring). */
    public static final int RUNE_COUNT = 12;
    /** First rune beat in ritual ticks (mirrors AltarStructureBlockEntity.RUNE_START). */
    public static final int RUNE_START_TICK = 40;
    /** Ticks between consecutive rune beats (mirrors AltarStructureBlockEntity.RUNE_STEP). */
    public static final int RUNE_STEP_TICKS = 40;
    /** Height (blocks above the altar host bottom) of every rune column source. */
    public static final float SOURCE_HEIGHT = 1.0F;
    /** Height (blocks above the altar host bottom) of every rune column destination. */
    public static final float DESTINATION_HEIGHT = 16.0F;

    /** Local X offsets of runes 0..11, starting at the north ({@code -Z}) position and going clockwise. */
    private static final float[] LOCAL_X = {0.0F, 3.0F, 5.0F, 6.0F, 5.0F, 3.0F, 0.0F, -3.0F, -5.0F, -6.0F, -5.0F, -3.0F};
    /** Local Z offsets of runes 0..11, paired with {@link #LOCAL_X}. */
    private static final float[] LOCAL_Z = {-6.0F, -5.0F, -3.0F, 0.0F, 3.0F, 5.0F, 6.0F, 5.0F, 3.0F, 0.0F, -3.0F, -5.0F};

    private AltarRuneGeometry() {
    }

    private static void check(int runeIndex) {
        if (runeIndex < 0 || runeIndex >= RUNE_COUNT) {
            throw new IllegalArgumentException("rune index out of range 0.." + (RUNE_COUNT - 1) + ": " + runeIndex);
        }
    }

    /** Local X of rune {@code runeIndex}'s source (and destination) relative to the altar host origin. */
    public static float sourceX(int runeIndex) {
        check(runeIndex);
        return LOCAL_X[runeIndex];
    }

    /** Local Z of rune {@code runeIndex}'s source (and destination) relative to the altar host origin. */
    public static float sourceZ(int runeIndex) {
        check(runeIndex);
        return LOCAL_Z[runeIndex];
    }

    /** Height of rune {@code runeIndex}'s source above the altar host bottom. */
    public static float sourceY(int runeIndex) {
        check(runeIndex);
        return SOURCE_HEIGHT;
    }

    /** Height of rune {@code runeIndex}'s destination above the altar host bottom. */
    public static float destinationY(int runeIndex) {
        check(runeIndex);
        return DESTINATION_HEIGHT;
    }

    /** Ritual tick at which rune {@code runeIndex} is first lit: {@code RUNE_START_TICK + RUNE_STEP_TICKS * runeIndex}. */
    public static long lightTick(int runeIndex) {
        check(runeIndex);
        return RUNE_START_TICK + (long) RUNE_STEP_TICKS * runeIndex;
    }
}
