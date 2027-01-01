package org.kylebeep.legacyconnector.v1_7_10.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * GL 1.x's way of pixels from memory (GL 2.1 section 3.6): reads any format and type the calls took, the ones the core profile lost too (luminance,
 * colour index, one bit per pixel), and applies {@code glPixelTransfer} and {@code glPixelMap}. Everything comes out as four floats a pixel, red to
 * alpha; a depth or stencil value in the first.
 */
public final class PixelTransfer {
    /** The scale and bias of red, green, blue, alpha and depth. */
    private static final float[] SCALE = {1, 1, 1, 1, 1}, BIAS = new float[5];
    private static int indexShift, indexOffset;
    private static boolean mapColour, mapStencil;
    /** GL_PIXEL_MAP_I_TO_I ... GL_PIXEL_MAP_A_TO_A; each one value, 0, to begin with. */
    private static final float[][] MAPS = new float[10][1];

    private PixelTransfer() {}

    /** Whether pixels change on their way at all: false until a mod asks for it, then the driver can read them itself. */
    public static boolean active() {
        if (mapColour) return true;
        for (int i = 0; i < 4; i++) if (SCALE[i] != 1 || BIAS[i] != 0) return true;
        return false;
    }

    public static void set(int pname, float value) {
        switch (pname) {
            case GL11.GL_MAP_COLOR -> mapColour = value != 0;
            case GL11.GL_MAP_STENCIL -> mapStencil = value != 0;
            case GL11.GL_INDEX_SHIFT -> indexShift = Math.round(value);
            case GL11.GL_INDEX_OFFSET -> indexOffset = Math.round(value);
            case GL11.GL_RED_SCALE -> SCALE[0] = value;
            case GL11.GL_RED_BIAS -> BIAS[0] = value;
            case GL11.GL_GREEN_SCALE -> SCALE[1] = value;
            case GL11.GL_GREEN_BIAS -> BIAS[1] = value;
            case GL11.GL_BLUE_SCALE -> SCALE[2] = value;
            case GL11.GL_BLUE_BIAS -> BIAS[2] = value;
            case GL11.GL_ALPHA_SCALE -> SCALE[3] = value;
            case GL11.GL_ALPHA_BIAS -> BIAS[3] = value;
            case GL11.GL_DEPTH_SCALE -> SCALE[4] = value;
            case GL11.GL_DEPTH_BIAS -> BIAS[4] = value;
            default -> {
            }
        }
    }

    /** The value a query gives, or NaN for a name that is not pixel transfer. */
    public static float get(int pname) {
        return switch (pname) {
            case GL11.GL_MAP_COLOR -> mapColour ? 1 : 0;
            case GL11.GL_MAP_STENCIL -> mapStencil ? 1 : 0;
            case GL11.GL_INDEX_SHIFT -> indexShift;
            case GL11.GL_INDEX_OFFSET -> indexOffset;
            case GL11.GL_RED_SCALE -> SCALE[0];
            case GL11.GL_RED_BIAS -> BIAS[0];
            case GL11.GL_GREEN_SCALE -> SCALE[1];
            case GL11.GL_GREEN_BIAS -> BIAS[1];
            case GL11.GL_BLUE_SCALE -> SCALE[2];
            case GL11.GL_BLUE_BIAS -> BIAS[2];
            case GL11.GL_ALPHA_SCALE -> SCALE[3];
            case GL11.GL_ALPHA_BIAS -> BIAS[3];
            case GL11.GL_DEPTH_SCALE -> SCALE[4];
            case GL11.GL_DEPTH_BIAS -> BIAS[4];
            case GL11.GL_UNPACK_ALIGNMENT, GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL11.GL_UNPACK_SWAP_BYTES,
                    GL11.GL_UNPACK_LSB_FIRST -> UNPACK[unpack(pname)];
            default -> pname >= GL11.GL_PIXEL_MAP_I_TO_I_SIZE && pname < GL11.GL_PIXEL_MAP_I_TO_I_SIZE + 10 ? MAPS[pname - GL11.GL_PIXEL_MAP_I_TO_I_SIZE].length : Float.NaN;
        };
    }

    /** The scales, biases, index shift and offset and the two map switches: what GL_PIXEL_MODE_BIT saves besides the zoom. The maps themselves are never saved. */
    record Modes(float[] scale, float[] bias, int shift, int offset, boolean colour, boolean stencil) {}

    private static final Modes START = new Modes(SCALE.clone(), BIAS.clone(), 0, 0, false, false);

    /** For {@code glPushAttrib}; one shared object while nothing is set. */
    static Modes modes() {
        boolean start = !mapColour && !mapStencil && indexShift == 0 && indexOffset == 0;
        for (int i = 0; start && i < 5; i++) start = SCALE[i] == 1 && BIAS[i] == 0;
        return start ? START : new Modes(SCALE.clone(), BIAS.clone(), indexShift, indexOffset, mapColour, mapStencil);
    }

    static void restore(Modes was) {
        System.arraycopy(was.scale, 0, SCALE, 0, 5);
        System.arraycopy(was.bias, 0, BIAS, 0, 5);
        indexShift = was.shift;
        indexOffset = was.offset;
        mapColour = was.colour;
        mapStencil = was.stencil;
    }

    /** Whether a map holds indices (index to index, stencil to stencil), not values from 0 to 1. */
    public static boolean indices(int map) {
        return map == GL11.GL_PIXEL_MAP_I_TO_I || map == GL11.GL_PIXEL_MAP_S_TO_S;
    }

    public static void map(int map, float[] values) {
        int i = map - GL11.GL_PIXEL_MAP_I_TO_I;
        if (i < 0 || i > 9 || values.length < 1 || values.length > 65536) return;
        if (i < 6 && Integer.bitCount(values.length) != 1) return; // a map of indices has a power of two entries
        if (!indices(map)) for (int k = 0; k < values.length; k++) values[k] = clamp(values[k]);
        MAPS[i] = values;
    }

    public static float[] map(int map) {
        int i = map - GL11.GL_PIXEL_MAP_I_TO_I;
        return i < 0 || i > 9 ? new float[0] : MAPS[i];
    }

    /** Back to what GL starts with (a new world of tests; a mod sets it back itself). */
    static void reset() {
        java.util.Arrays.fill(SCALE, 1);
        java.util.Arrays.fill(BIAS, 0);
        indexShift = indexOffset = 0;
        mapColour = mapStencil = false;
        java.util.Arrays.setAll(MAPS, i -> new float[1]);
        System.arraycopy(UNPACK_START, 0, UNPACK, 0, UNPACK.length);
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    /** Four values red to alpha through the scale, the bias and, while it is on, the colour maps. */
    static void transfer(float[] c, int at) {
        for (int i = 0; i < 4; i++) {
            float v = c[at + i] * SCALE[i] + BIAS[i];
            if (mapColour) {
                float[] map = MAPS[6 + i];
                v = map[Math.round(clamp(v) * (map.length - 1))];
            }
            c[at + i] = clamp(v);
        }
    }

    private static int index(int v) {
        return (indexShift >= 0 ? v << indexShift : v >> -indexShift) + indexOffset;
    }

    /** How the rows lie in memory ({@code glPixelStorei}, the unpack half). */
    public record Store(int alignment, int rowLength, int skipRows, int skipPixels, boolean swap, boolean lsbFirst) {
        public static final Store DEFAULT = new Store(4, 0, 0, 0, false, false);

        /** As the legacy code set it (see {@link #store}). */
        public static Store current() {
            return new Store(UNPACK[0], UNPACK[1], UNPACK[2], UNPACK[3], UNPACK[4] != 0, UNPACK[5] != 0);
        }
    }

    private static final int[] UNPACK_NAMES = {GL11.GL_UNPACK_ALIGNMENT, GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS,
        GL11.GL_UNPACK_SWAP_BYTES, GL11.GL_UNPACK_LSB_FIRST};
    private static final int[] UNPACK_START = {4, 0, 0, 0, 0, 0};
    private static final int[] UNPACK = UNPACK_START.clone();

    private static int unpack(int pname) {
        for (int i = 0; i < UNPACK_NAMES.length; i++) if (UNPACK_NAMES[i] == pname) return i;
        return -1;
    }

    /**
     * {@code glPixelStore}, the unpack half. Kept here because the driver's values are not the legacy code's: the modern game sets the row length and
     * what to skip for each sprite it uploads and leaves them set. A value GL does not take changes nothing.
     */
    public static void store(int pname, int value) {
        int i = unpack(pname);
        if (i < 0 || (i == 0 ? value != 1 && value != 2 && value != 4 && value != 8 : i < 4 && value < 0)) return;
        UNPACK[i] = i < 4 ? value : value != 0 ? 1 : 0;
    }

    /** The unpack half for {@code glPushClientAttrib}. */
    static int[] stored() {
        return UNPACK.clone();
    }

    /** Back to {@link #stored}, in the driver too. */
    static void restoreStore(int[] was) {
        for (int i = 0; i < UNPACK.length; i++) {
            if (UNPACK[i] == was[i]) continue;
            UNPACK[i] = was[i];
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) GL11.glPixelStorei(UNPACK_NAMES[i], was[i]);
        }
    }

    private static final int GL_BITMAP = 0x1A00, GL_HALF_FLOAT = 0x140B;

    /** The widths of a packed type's fields from the highest bit down, or null for a type with one value to a component. */
    private static int[] packed(int type) {
        return switch (type) {
            case GL12.GL_UNSIGNED_BYTE_3_3_2 -> new int[] {3, 3, 2};
            case GL12.GL_UNSIGNED_BYTE_2_3_3_REV -> new int[] {2, 3, 3};
            case GL12.GL_UNSIGNED_SHORT_5_6_5, GL12.GL_UNSIGNED_SHORT_5_6_5_REV -> new int[] {5, 6, 5};
            case GL12.GL_UNSIGNED_SHORT_4_4_4_4, GL12.GL_UNSIGNED_SHORT_4_4_4_4_REV -> new int[] {4, 4, 4, 4};
            case GL12.GL_UNSIGNED_SHORT_5_5_5_1 -> new int[] {5, 5, 5, 1};
            case GL12.GL_UNSIGNED_SHORT_1_5_5_5_REV -> new int[] {1, 5, 5, 5};
            case GL12.GL_UNSIGNED_INT_8_8_8_8, GL12.GL_UNSIGNED_INT_8_8_8_8_REV -> new int[] {8, 8, 8, 8};
            case GL12.GL_UNSIGNED_INT_10_10_10_2 -> new int[] {10, 10, 10, 2};
            case GL12.GL_UNSIGNED_INT_2_10_10_10_REV -> new int[] {2, 10, 10, 10};
            default -> null;
        };
    }

    /** Whether the first component lies in the lowest bits. */
    private static boolean reversed(int type) {
        return type == GL12.GL_UNSIGNED_BYTE_2_3_3_REV || type == GL12.GL_UNSIGNED_SHORT_5_6_5_REV || type == GL12.GL_UNSIGNED_SHORT_4_4_4_4_REV
                || type == GL12.GL_UNSIGNED_SHORT_1_5_5_5_REV || type == GL12.GL_UNSIGNED_INT_8_8_8_8_REV || type == GL12.GL_UNSIGNED_INT_2_10_10_10_REV;
    }

    private static int size(int type) {
        return switch (type) {
            case GL11.GL_UNSIGNED_BYTE, GL11.GL_BYTE, GL12.GL_UNSIGNED_BYTE_3_3_2, GL12.GL_UNSIGNED_BYTE_2_3_3_REV -> 1;
            case GL11.GL_UNSIGNED_SHORT, GL11.GL_SHORT, GL_HALF_FLOAT, GL12.GL_UNSIGNED_SHORT_5_6_5, GL12.GL_UNSIGNED_SHORT_5_6_5_REV, GL12.GL_UNSIGNED_SHORT_4_4_4_4,
                    GL12.GL_UNSIGNED_SHORT_4_4_4_4_REV, GL12.GL_UNSIGNED_SHORT_5_5_5_1, GL12.GL_UNSIGNED_SHORT_1_5_5_5_REV -> 2;
            case GL11.GL_UNSIGNED_INT, GL11.GL_INT, GL11.GL_FLOAT, GL12.GL_UNSIGNED_INT_8_8_8_8, GL12.GL_UNSIGNED_INT_8_8_8_8_REV,
                    GL12.GL_UNSIGNED_INT_10_10_10_2, GL12.GL_UNSIGNED_INT_2_10_10_10_REV -> 4;
            default -> 0;
        };
    }

    /** Where each component of a format goes: 0 red to 3 alpha, 4 red, green and blue at once (luminance); null for an unknown format. */
    private static int[] components(int format) {
        return switch (format) {
            case GL11.GL_RED, GL11.GL_COLOR_INDEX, GL11.GL_STENCIL_INDEX, GL11.GL_DEPTH_COMPONENT -> new int[] {0};
            case GL11.GL_GREEN -> new int[] {1};
            case GL11.GL_BLUE -> new int[] {2};
            case GL11.GL_ALPHA -> new int[] {3};
            case GL11.GL_RGB -> new int[] {0, 1, 2};
            case GL11.GL_RGBA -> new int[] {0, 1, 2, 3};
            case GL12.GL_BGR -> new int[] {2, 1, 0};
            case GL12.GL_BGRA -> new int[] {2, 1, 0, 3};
            case GL11.GL_LUMINANCE -> new int[] {4};
            case GL11.GL_LUMINANCE_ALPHA -> new int[] {4, 3};
            default -> null;
        };
    }

    /** How many bytes of memory an image takes, from the first row skipped to its last pixel; 0 for a combination GL does not have. */
    public static long length(int width, int height, int format, int type, Store store) {
        int[] to = components(format);
        int size = size(type);
        if (to == null || size == 0 || width <= 0 || height <= 0) return 0;
        long pixel = packed(type) != null ? size : (long) size * to.length;
        long row = (store.rowLength > 0 ? store.rowLength : width) * pixel;
        row = (row + store.alignment - 1) / store.alignment * store.alignment;
        return (store.skipRows + height - 1) * row + (store.skipPixels + width) * pixel;
    }

    /**
     * The pixels from the bottom row up as four floats each, after the transfer; null for a combination GL does not have or a buffer that is too short.
     * {@code data} is read from its position in the machine's byte order.
     */
    public static float[] read(ByteBuffer data, int width, int height, int format, int type, Store store) {
        return read(data, width, height, format, type, store, true);
    }

    /** With {@code clamped} false the values stay as they are while no transfer is set: a float texture keeps what lies outside 0 to 1. */
    public static float[] read(ByteBuffer data, int width, int height, int format, int type, Store store, boolean clamped) {
        return read(data, width, height, format, type, store, clamped, true);
    }

    /** The pixels as they are, without a transfer. */
    public static float[] plain(ByteBuffer data, int width, int height, int format, int type, Store store) {
        return read(data, width, height, format, type, store, false, false);
    }

    private static float[] read(ByteBuffer data, int width, int height, int format, int type, Store store, boolean clamped, boolean transfer) {
        int[] to = components(format);
        boolean bits = type == GL_BITMAP, index = format == GL11.GL_COLOR_INDEX || format == GL11.GL_STENCIL_INDEX;
        int size = bits ? 1 : size(type);
        int[] fields = packed(type);
        if (to == null || size == 0 || width <= 0 || height <= 0 || bits && !index || fields != null && fields.length != to.length) return null;
        int perRow = store.rowLength > 0 ? store.rowLength : width;
        int pixel = fields != null ? size : size * to.length;
        int row = bits ? (perRow + 7) / 8 : perRow * pixel;
        row = (row + store.alignment - 1) / store.alignment * store.alignment;
        long last = bits ? (store.skipPixels + width + 7) / 8 : (long) (store.skipPixels + width) * pixel;
        if ((long) (store.skipRows + height - 1) * row + last > data.remaining()) return null;
        ByteBuffer in = data.duplicate().order(store.swap ? ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN
                : ByteOrder.nativeOrder());
        float[] out = new float[width * height * 4];
        for (int y = 0; y < height; y++) {
            int start = in.position() + (store.skipRows + y) * row;
            for (int x = 0; x < width; x++) {
                int o = (y * width + x) * 4;
                out[o + 3] = 1;
                if (bits) {
                    int n = store.skipPixels + x, b = in.get(start + n / 8);
                    out[o] = b >> (store.lsbFirst ? n % 8 : 7 - n % 8) & 1;
                } else {
                    int at = start + (store.skipPixels + x) * pixel;
                    long whole = fields == null ? 0 : integer(in, at, size, false);
                    int shift = fields == null || reversed(type) ? 0 : size * 8;
                    for (int c = 0; c < to.length; c++) {
                        float v;
                        if (fields != null) {
                            int width1 = fields[reversed(type) ? to.length - 1 - c : c];
                            if (!reversed(type)) shift -= width1;
                            long max = (1L << width1) - 1;
                            v = (whole >> shift & max) / (float) max;
                            if (reversed(type)) shift += width1;
                        } else {
                            v = component(in, at + c * size, type, index);
                        }
                        if (to[c] == 4) out[o] = out[o + 1] = out[o + 2] = v;
                        else out[o + to[c]] = v;
                    }
                }
                if (transfer && (clamped || index || format == GL11.GL_DEPTH_COMPONENT || active())) finish(out, o, format);
            }
        }
        return out;
    }

    /** The bits of a bitmap as they are, one in the first of a pixel's four values, before any transfer. */
    public static float[] bits(ByteBuffer data, int width, int height, Store store) {
        int row = ((store.rowLength > 0 ? store.rowLength : width) + 7) / 8;
        row = (row + store.alignment - 1) / store.alignment * store.alignment;
        if ((long) (store.skipRows + height - 1) * row + (store.skipPixels + width + 7) / 8 > data.remaining()) return null;
        float[] out = new float[width * height * 4];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int n = store.skipPixels + x, b = data.get(data.position() + (store.skipRows + y) * row + n / 8);
                out[(y * width + x) * 4] = b >> (store.lsbFirst ? n % 8 : 7 - n % 8) & 1;
            }
        }
        return out;
    }

    private static long integer(ByteBuffer in, int at, int size, boolean signed) {
        return switch (size) {
            case 1 -> signed ? in.get(at) : in.get(at) & 0xFF;
            case 2 -> signed ? in.getShort(at) : in.getShort(at) & 0xFFFF;
            default -> signed ? in.getInt(at) : in.getInt(at) & 0xFFFFFFFFL;
        };
    }

    private static float component(ByteBuffer in, int at, int type, boolean index) {
        if (type == GL11.GL_FLOAT) return in.getFloat(at);
        if (type == GL_HALF_FLOAT) return Float.float16ToFloat(in.getShort(at));
        boolean signed = type == GL11.GL_BYTE || type == GL11.GL_SHORT || type == GL11.GL_INT;
        int size = size(type);
        long v = integer(in, at, size, signed);
        if (index) return v;
        double max = (1L << size * 8) - 1;
        return (float) (signed ? (2.0 * v + 1) / max : v / max);
    }

    private static void finish(float[] out, int o, int format) {
        switch (format) {
            case GL11.GL_STENCIL_INDEX -> {
                int i = index((int) out[o]);
                float[] map = MAPS[1];
                out[o] = mapStencil ? map[i & map.length - 1] : i;
            }
            case GL11.GL_DEPTH_COMPONENT -> out[o] = clamp(out[o] * SCALE[4] + BIAS[4]);
            case GL11.GL_COLOR_INDEX -> {
                int i = index((int) out[o]);
                for (int c = 0; c < 4; c++) out[o + c] = MAPS[2 + c][i & MAPS[2 + c].length - 1];
            }
            default -> transfer(out, o);
        }
    }

    /** Pixels for the driver, their rows one after another. */
    public record Upload(int format, int type, ByteBuffer pixels) {}

    /**
     * The pixels of a texture upload the driver cannot read itself: a transfer or a map is set, or they are indices into the maps; null for all others. A depth
     * stays a depth and knows only its own scale and bias.
     */
    public static Upload upload(ByteBuffer data, int width, int height, int format, int type) {
        boolean depth = format == GL11.GL_DEPTH_COMPONENT;
        if (depth ? SCALE[4] == 1 && BIAS[4] == 0 : format != GL11.GL_COLOR_INDEX && !active()) return null;
        float[] read = read(data, width, height, format, type, Store.current());
        if (read == null) return null;
        if (!depth) return new Upload(GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, bytes(read));
        ByteBuffer out = ByteBuffer.allocateDirect(read.length).order(ByteOrder.nativeOrder());
        for (int i = 0; i < read.length; i += 4) out.putFloat(i, read[i]);
        return new Upload(GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, out);
    }

    /** Colours or depths of the framebuffer (four floats a pixel, a depth in the first) on their way into a texture. */
    static Upload copied(float[] read, boolean depth) {
        int step = depth ? 4 : 1;
        ByteBuffer out = ByteBuffer.allocateDirect(read.length / step * 4).order(ByteOrder.nativeOrder());
        for (int i = 0; i < read.length; i += 4) finish(read, i, depth ? GL11.GL_DEPTH_COMPONENT : GL11.GL_RGBA);
        for (int i = 0; i < read.length; i += step) out.putFloat(i / step * 4, read[i]);
        return new Upload(depth ? GL11.GL_DEPTH_COMPONENT : GL11.GL_RGBA, GL11.GL_FLOAT, out);
    }

    /** {@link #read} as bytes red to alpha in a buffer the driver takes as GL_RGBA and GL_UNSIGNED_BYTE with rows one after another. */
    public static ByteBuffer bytes(float[] rgba) {
        ByteBuffer out = ByteBuffer.allocateDirect(rgba.length).order(ByteOrder.nativeOrder());
        for (int i = 0; i < rgba.length; i++) out.put(i, (byte) Math.round(rgba[i] * 255));
        return out;
    }

    /** Whether a read of the framebuffer comes out changed: a depth knows only its scale and bias, a stencil value only the index shift, offset and map. */
    public static boolean changes(int format) {
        return switch (format) {
            case GL11.GL_DEPTH_COMPONENT -> SCALE[4] != 1 || BIAS[4] != 0;
            case GL11.GL_STENCIL_INDEX -> indexShift != 0 || indexOffset != 0 || mapStencil;
            default -> active();
        };
    }

    /**
     * Pixels the driver read back as four floats each (a depth or a stencil value in the first), through the transfer and in the form the caller asked for;
     * false when that form is a packed or a signed one, which the driver then writes itself.
     */
    public static boolean write(float[] rgba, int format, int type, int width, int height, Store store, ByteBuffer pixels) {
        int[] from = components(format);
        int size = type == GL11.GL_UNSIGNED_BYTE ? 1 : type == GL11.GL_UNSIGNED_SHORT ? 2 : type == GL11.GL_UNSIGNED_INT || type == GL11.GL_FLOAT ? 4 : 0;
        if (from == null || size == 0 || format == GL11.GL_COLOR_INDEX) return false;
        boolean index = format == GL11.GL_STENCIL_INDEX;
        int pixel = from.length * size;
        int row = ((store.rowLength > 0 ? store.rowLength : width) * pixel + store.alignment - 1) / store.alignment * store.alignment;
        if ((long) (store.skipRows + height - 1) * row + (long) (store.skipPixels + width) * pixel > pixels.remaining()) return false;
        ByteBuffer out = pixels.duplicate().order(store.swap == (ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN) ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int o = (y * width + x) * 4;
                finish(rgba, o, format);
                for (int c = 0; c < from.length; c++) {
                    float v = from[c] == 4 ? clamp(rgba[o] + rgba[o + 1] + rgba[o + 2]) : rgba[o + from[c]]; // luminance is the sum
                    int at = out.position() + (store.skipRows + y) * row + (store.skipPixels + x) * pixel + c * size;
                    if (type == GL11.GL_FLOAT) out.putFloat(at, v);
                    else {
                        long whole = index ? (long) v : Math.round((double) v * ((1L << size * 8) - 1));
                        if (size == 1) out.put(at, (byte) whole);
                        else if (size == 2) out.putShort(at, (short) whole);
                        else out.putInt(at, (int) whole);
                    }
                }
            }
        }
        return true;
    }
}
