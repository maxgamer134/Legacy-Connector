package org.kylebeep.legacyconnector.core;

/**
 * A mod's own array with an entry for each of the sixteen sections a chunk had (heights 0 to 255), read and written at {@code y >> 4}: the loader's
 * {@code SectionSlots} sends such reads and writes here. An array the mod keeps to itself is made with more room ({@link #room}): behind its sixteen entries
 * lie those of the sections above, then those below 0. Of any other array of sixteen nothing is outside.
 */
public final class SectionSlots {
    private static final int SECTIONS = 16;
    /** Sections 16 to 47 (up to height 767), then -32 to -1 (from height -512). */
    private static final int ABOVE = 32, BELOW = 32, ROOM = SECTIONS + ABOVE + BELOW;

    private SectionSlots() {}

    /** The size such an array is made with. */
    public static int room(int size) {
        return size == SECTIONS ? ROOM : size;
    }

    /** The length the mod knows. */
    public static int length(Object array) {
        int length = java.lang.reflect.Array.getLength(array);
        return length == ROOM ? SECTIONS : length;
    }

    /** {@code y >>> 4} of a height below 0 is a large number. */
    private static int signed(int index) {
        return index >= 0x0FFF0000 && index <= 0x0FFFFFFF ? index | 0xF0000000 : index;
    }

    /** The place of a section in an array with room, -1 outside of it. */
    private static int place(int index) {
        index = signed(index);
        if (index >= 0) return index < SECTIONS + ABOVE ? index : -1;
        return index >= -BELOW ? ROOM + index : -1;
    }

    /** Whether the index lies outside an array of sixteen; in any other array a wrong index stays the mod's own fault. */
    private static boolean outside(int length, int index) {
        return length == SECTIONS && (index < 0 || index >= SECTIONS);
    }

    public static Object get(Object[] array, int index) {
        int at = place(index);
        return at < 0 ? null : array[at];
    }

    public static void set(Object[] array, int index, Object value) {
        int at = place(index);
        if (at >= 0) array[at] = value;
    }

    public static Object getOrNothing(Object[] array, int index) {
        return outside(array.length, index) ? null : array[index];
    }

    public static void setOrNothing(Object[] array, int index, Object value) {
        if (!outside(array.length, index)) array[index] = value;
    }

    public static byte get(byte[] array, int index) {
        int at = place(index);
        return at < 0 ? 0 : array[at];
    }

    public static void set(byte[] array, int index, byte value) {
        int at = place(index);
        if (at >= 0) array[at] = value;
    }

    public static byte getOrNothing(byte[] array, int index) {
        return outside(array.length, index) ? 0 : array[index];
    }

    public static void setOrNothing(byte[] array, int index, byte value) {
        if (!outside(array.length, index)) array[index] = value;
    }

    public static boolean get(boolean[] array, int index) {
        int at = place(index);
        return at < 0 ? false : array[at];
    }

    public static void set(boolean[] array, int index, boolean value) {
        int at = place(index);
        if (at >= 0) array[at] = value;
    }

    public static boolean getOrNothing(boolean[] array, int index) {
        return outside(array.length, index) ? false : array[index];
    }

    public static void setOrNothing(boolean[] array, int index, boolean value) {
        if (!outside(array.length, index)) array[index] = value;
    }

    public static char get(char[] array, int index) {
        int at = place(index);
        return at < 0 ? 0 : array[at];
    }

    public static void set(char[] array, int index, char value) {
        int at = place(index);
        if (at >= 0) array[at] = value;
    }

    public static char getOrNothing(char[] array, int index) {
        return outside(array.length, index) ? 0 : array[index];
    }

    public static void setOrNothing(char[] array, int index, char value) {
        if (!outside(array.length, index)) array[index] = value;
    }

    public static short get(short[] array, int index) {
        int at = place(index);
        return at < 0 ? 0 : array[at];
    }

    public static void set(short[] array, int index, short value) {
        int at = place(index);
        if (at >= 0) array[at] = value;
    }

    public static short getOrNothing(short[] array, int index) {
        return outside(array.length, index) ? 0 : array[index];
    }

    public static void setOrNothing(short[] array, int index, short value) {
        if (!outside(array.length, index)) array[index] = value;
    }

    public static int get(int[] array, int index) {
        int at = place(index);
        return at < 0 ? 0 : array[at];
    }

    public static void set(int[] array, int index, int value) {
        int at = place(index);
        if (at >= 0) array[at] = value;
    }

    public static int getOrNothing(int[] array, int index) {
        return outside(array.length, index) ? 0 : array[index];
    }

    public static void setOrNothing(int[] array, int index, int value) {
        if (!outside(array.length, index)) array[index] = value;
    }

    public static long get(long[] array, int index) {
        int at = place(index);
        return at < 0 ? 0 : array[at];
    }

    public static void set(long[] array, int index, long value) {
        int at = place(index);
        if (at >= 0) array[at] = value;
    }

    public static long getOrNothing(long[] array, int index) {
        return outside(array.length, index) ? 0 : array[index];
    }

    public static void setOrNothing(long[] array, int index, long value) {
        if (!outside(array.length, index)) array[index] = value;
    }

    public static float get(float[] array, int index) {
        int at = place(index);
        return at < 0 ? 0 : array[at];
    }

    public static void set(float[] array, int index, float value) {
        int at = place(index);
        if (at >= 0) array[at] = value;
    }

    public static float getOrNothing(float[] array, int index) {
        return outside(array.length, index) ? 0 : array[index];
    }

    public static void setOrNothing(float[] array, int index, float value) {
        if (!outside(array.length, index)) array[index] = value;
    }

    public static double get(double[] array, int index) {
        int at = place(index);
        return at < 0 ? 0 : array[at];
    }

    public static void set(double[] array, int index, double value) {
        int at = place(index);
        if (at >= 0) array[at] = value;
    }

    public static double getOrNothing(double[] array, int index) {
        return outside(array.length, index) ? 0 : array[index];
    }

    public static void setOrNothing(double[] array, int index, double value) {
        if (!outside(array.length, index)) array[index] = value;
    }
}
