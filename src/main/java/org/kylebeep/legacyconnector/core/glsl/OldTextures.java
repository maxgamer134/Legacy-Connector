package org.kylebeep.legacyconnector.core.glsl;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.kylebeep.legacyconnector.v1_7_10.client.PixelTransfer;

/**
 * Textures as GL had them before the core profile: the formats with luminance, intensity or alpha alone, 1 to 4 as format, a border, the depth mode and
 * {@code GL_GENERATE_MIPMAP}. The core profile refuses each of them. An image of such a format is kept as red to alpha here, its pixels spread over the
 * four as GL did it, and the texture's swizzle gives back what a lookup read: luminance (L,L,L,1), luminance and alpha (L,L,L,A), intensity (I,I,I,I),
 * a depth (D,D,D,1) unless the mod chose another mode. An alpha texture read (0,0,0,A) in a shader, while drawing without one left the colour alone,
 * which for the game's shaders is (1,1,1,A): {@link #forProgram}. Render thread only.
 */
public final class OldTextures {
    private OldTextures() {}

    private static final int ALPHA = 0x1906, LUMINANCE = 0x1909, LUMINANCE_ALPHA = 0x190A, INTENSITY = 0x8049;
    private static final int RGB = 0x1907, RGBA = 0x1908, DEPTH = 0x1902, DEPTH_STENCIL = 0x84F9;
    private static final int UNSIGNED_BYTE = 0x1401, FLOAT = 0x1406;
    private static final int RGB8 = 0x8051, RGBA8 = 0x8058, RGBA16 = 0x805B, RGBA32F = 0x8814, RGBA16F = 0x881A, SRGB8_ALPHA8 = 0x8C43;
    private static final int RED_OUT = 0x1903, GREEN_OUT = 0x1904, BLUE_OUT = 0x1905, ALPHA_OUT = 0x1906, ZERO = 0, ONE = 1;
    private static final int WRAP_S = 0x2802, WRAP_T = 0x2803, WRAP_R = 0x8072, CLAMP = 0x2900, CLAMP_TO_EDGE = 0x812F;
    private static final int SWIZZLE = 0x8E46, GENERATE_MIPMAP = 0x8191, DEPTH_MODE = 0x884B, PRIORITY = 0x8066;

    /** The calls that reach the driver. */
    interface Gl {
        int bound(int binding);

        void bind(int target, int texture);

        void swizzle(int target, int[] rgba);

        void mipmaps(int target);

        /** How rows lie in the memory of an upload, as the driver has it now. */
        PixelTransfer.Store store();

        /** {@code length} bytes at an address, or at an offset of the buffer uploads come from; null for an image without pixels. */
        ByteBuffer pixels(long address, long length);

        /** {@code pixels} red to alpha or depth with rows one after another, or null for none. */
        void image(int dimensions, int target, int level, int internal, int width, int height, int depth, int format, int type, ByteBuffer pixels);

        void part(int dimensions, int target, int level, int x, int y, int z, int width, int height, int depth, int format, int type, ByteBuffer pixels);
    }

    static Gl gl = new OldTextureCalls();

    /** What the core profile keeps an internal format as, and the old base format it stood for. */
    record Kept(int internal, int base) {}

    /** What is known of a texture whose reading differs from the core profile's, or that wants its smaller images made. */
    private static final class State {
        int base = RGBA, depthMode = LUMINANCE;
        boolean mipmaps, inProgram;

        boolean alphaAlone() {
            return base == ALPHA || base == DEPTH && depthMode == ALPHA;
        }

        /** Takes a new base format and depth mode; {@link #alphas} follows. */
        void set(int base, int depthMode) {
            if (alphaAlone()) alphas--;
            this.base = base;
            this.depthMode = depthMode;
            if (alphaAlone()) alphas++;
            inProgram = false;
        }
    }

    private static final Int2ObjectOpenHashMap<State> STATES = new Int2ObjectOpenHashMap<>();
    /** How many textures of alpha alone there are: none, and no draw has to look. */
    private static int alphas;

    static Kept kept(int internal) {
        return switch (internal) {
            case 1, LUMINANCE, 0x803F, 0x8040, 0x84EA -> new Kept(RGBA8, LUMINANCE); // L4, L8, compressed
            case 0x8041, 0x8042 -> new Kept(RGBA16, LUMINANCE); // L12, L16
            case 0x8818 -> new Kept(RGBA32F, LUMINANCE);
            case 0x881E -> new Kept(RGBA16F, LUMINANCE);
            case 0x8C46, 0x8C47, 0x8C4A -> new Kept(SRGB8_ALPHA8, LUMINANCE);
            case 2, LUMINANCE_ALPHA, 0x8043, 0x8044, 0x8045, 0x84EB -> new Kept(RGBA8, LUMINANCE_ALPHA); // L4A4, L6A2, L8A8, compressed
            case 0x8046, 0x8047, 0x8048 -> new Kept(RGBA16, LUMINANCE_ALPHA); // L12A4, L12A12, L16A16
            case 0x8819 -> new Kept(RGBA32F, LUMINANCE_ALPHA);
            case 0x881F -> new Kept(RGBA16F, LUMINANCE_ALPHA);
            case 0x8C44, 0x8C45, 0x8C4B -> new Kept(SRGB8_ALPHA8, LUMINANCE_ALPHA);
            case ALPHA, 0x803B, 0x803C, 0x84E9 -> new Kept(RGBA8, ALPHA); // A4, A8, compressed
            case 0x803D, 0x803E -> new Kept(RGBA16, ALPHA); // A12, A16
            case 0x8816 -> new Kept(RGBA32F, ALPHA);
            case 0x881C -> new Kept(RGBA16F, ALPHA);
            case INTENSITY, 0x804A, 0x804B, 0x84EC -> new Kept(RGBA8, INTENSITY); // I4, I8, compressed
            case 0x804C, 0x804D -> new Kept(RGBA16, INTENSITY); // I12, I16
            case 0x8817 -> new Kept(RGBA32F, INTENSITY);
            case 0x881D -> new Kept(RGBA16F, INTENSITY);
            case 3 -> new Kept(RGB8, RGB);
            case 4, 0x80E1 -> new Kept(RGBA8, RGBA); // BGRA is no internal format, but drivers took it as this one
            case DEPTH, 0x81A5, 0x81A6, 0x81A7, 0x8CAC, DEPTH_STENCIL, 0x88F0, 0x8CAD -> new Kept(internal, DEPTH);
            default -> new Kept(internal, RGBA);
        };
    }

    /** Whether pixels of this format have to be spread over red to alpha first. */
    private static boolean oldFormat(int format) {
        return format == ALPHA || format == LUMINANCE || format == LUMINANCE_ALPHA;
    }

    /** What red to alpha of a lookup come from. */
    static int[] reads(int base, int depthMode, boolean program) {
        return switch (base == DEPTH ? depthMode : base) {
            case LUMINANCE -> new int[] {RED_OUT, RED_OUT, RED_OUT, ONE};
            case LUMINANCE_ALPHA -> new int[] {RED_OUT, RED_OUT, RED_OUT, ALPHA_OUT};
            case INTENSITY -> new int[] {RED_OUT, RED_OUT, RED_OUT, RED_OUT};
            case ALPHA -> {
                int c = program ? ZERO : ONE;
                yield new int[] {c, c, c, base == DEPTH ? RED_OUT : ALPHA_OUT};
            }
            default -> new int[] {RED_OUT, GREEN_OUT, BLUE_OUT, ALPHA_OUT};
        };
    }

    /** The query for the texture bound to a target, 0 for a target that holds none (a proxy). */
    private static int binding(int target) {
        return switch (target) {
            case 0x0DE0 -> 0x8068;
            case 0x0DE1 -> 0x8069;
            case 0x806F -> 0x806A;
            case 0x8513, 0x8515, 0x8516, 0x8517, 0x8518, 0x8519, 0x851A -> 0x8514;
            case 0x84F5 -> 0x84F6;
            case 0x8C18 -> 0x8C1C;
            case 0x8C1A -> 0x8C1D;
            default -> 0;
        };
    }

    /** A cube's side stands for the cube in every call but an upload. */
    private static int whole(int target) {
        return target >= 0x8515 && target <= 0x851A ? 0x8513 : target;
    }

    private static int texture(int target) {
        int binding = binding(target);
        return binding == 0 ? 0 : gl.bound(binding);
    }

    private static State state(int texture) {
        State s = STATES.get(texture);
        if (s == null) STATES.put(texture, s = new State());
        return s;
    }

    /**
     * The internal format for the driver when an image of {@code internal} is made, and the texture's reading set to match. A plain format costs nothing
     * until a mod makes one that is not; then a texture that changes back reads plainly again.
     */
    public static int internal(int target, int level, int internal) {
        Kept k = kept(internal);
        if (level != 0 || k.base == RGBA && STATES.isEmpty()) return k.internal;
        int texture = texture(target);
        if (texture == 0) return k.internal;
        State s = STATES.get(texture);
        int base = k.base == RGB ? RGBA : k.base;
        if (s == null && base == RGBA) return k.internal;
        if (s == null) s = state(texture);
        else if (s.base == base) return k.internal;
        s.set(base, s.depthMode);
        gl.swizzle(whole(target), reads(base, s.depthMode, false));
        return k.internal;
    }

    /**
     * Uploads an image the driver cannot take as it is (a format of luminance or alpha, a border); false for every other, which the caller uploads itself
     * with {@link #internal}'s format. {@code pixels}: as the mod gave them, or null.
     */
    public static boolean image(int dimensions, int target, int level, int internal, int width, int height, int depth, int border, int format, int type, Buffer pixels) {
        return (border != 0 || oldFormat(format)) && makeImage(dimensions, target, level, internal, width, height, depth, border, format, type, given(pixels, width, height * depth, format, type));
    }

    public static boolean image(int dimensions, int target, int level, int internal, int width, int height, int depth, int border, int format, int type, long pixels) {
        return (border != 0 || oldFormat(format)) && makeImage(dimensions, target, level, internal, width, height, depth, border, format, type, at(pixels, width, height * depth, format, type));
    }

    private static boolean makeImage(int dimensions, int target, int level, int internal, int width, int height, int depth, int border, int format, int type, ByteBuffer pixels) {
        int core = internal(target, level, internal);
        int w = width - 2 * border, h = dimensions > 1 ? height - 2 * border : height, d = dimensions > 2 ? depth - 2 * border : depth;
        boolean depths = format == DEPTH;
        boolean fine = fine(type);
        ByteBuffer data = spread(pixels, width, height, depth, w, h, d, dimensions > 1 ? border : 0, border, dimensions > 2 ? border : 0, format, type);
        gl.image(dimensions, target, level, core, w, h, d, depths ? DEPTH : RGBA, depths || fine ? FLOAT : UNSIGNED_BYTE, data);
        uploaded(target, level);
        return true;
    }

    /** The same for a part of an image. */
    public static boolean part(int dimensions, int target, int level, int x, int y, int z, int width, int height, int depth, int format, int type, Buffer pixels) {
        return oldFormat(format) && makePart(dimensions, target, level, x, y, z, width, height, depth, format, type, given(pixels, width, height * depth, format, type));
    }

    public static boolean part(int dimensions, int target, int level, int x, int y, int z, int width, int height, int depth, int format, int type, long pixels) {
        return oldFormat(format) && makePart(dimensions, target, level, x, y, z, width, height, depth, format, type, at(pixels, width, height * depth, format, type));
    }

    /** The mod's pixels as bytes. Without a buffer GL reads where its own buffer for uploads says, if one is bound. */
    private static ByteBuffer given(Buffer pixels, int width, int height, int format, int type) {
        return pixels != null ? bytes(pixels) : at(0, width, height, format, type);
    }

    private static ByteBuffer at(long address, int width, int height, int format, int type) {
        return gl.pixels(address, PixelTransfer.length(width, height, format, type, gl.store()));
    }

    private static boolean makePart(int dimensions, int target, int level, int x, int y, int z, int width, int height, int depth, int format, int type, ByteBuffer pixels) {
        if (pixels != null) {
            ByteBuffer data = spread(pixels, width, height, depth, width, height, depth, 0, 0, 0, format, type);
            gl.part(dimensions, target, level, x, y, z, width, height, depth, RGBA, fine(type) ? FLOAT : UNSIGNED_BYTE, data);
            uploaded(target, level);
        }
        return true;
    }

    /** Whether a type holds what eight bits without a sign do not. */
    private static boolean fine(int type) {
        return type != UNSIGNED_BYTE;
    }

    /** The pixels inside the border, spread over red to alpha (a depth alone), each row behind the other. */
    private static ByteBuffer spread(ByteBuffer from, int width, int height, int depth, int w, int h, int d, int top, int left, int front, int format, int type) {
        if (from == null || w <= 0 || h <= 0 || d <= 0) return null;
        PixelTransfer.Store store = gl.store();
        float[] all = PixelTransfer.read(from, width, height * depth, format, type, store, false);
        if (all == null) { // fewer pixels than the image has: the rest is 0, as for every other upload
            long need = PixelTransfer.length(width, height * depth, format, type, store);
            if (need <= from.remaining() || need > Integer.MAX_VALUE) return null;
            ByteBuffer longer = ByteBuffer.allocateDirect((int) need).order(ByteOrder.nativeOrder());
            longer.put(from.duplicate()).clear();
            all = PixelTransfer.read(longer, width, height * depth, format, type, store, false);
            if (all == null) return null;
        }
        int step = format == DEPTH ? 1 : 4;
        boolean floats = format == DEPTH || fine(type);
        ByteBuffer out = ByteBuffer.allocateDirect(w * h * d * step * (floats ? 4 : 1)).order(ByteOrder.nativeOrder());
        for (int z = 0; z < d; z++)
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    int at = (((z + front) * height + y + top) * width + x + left) * 4;
                    for (int c = 0; c < step; c++) {
                        if (floats) out.putFloat(all[at + c]);
                        else out.put((byte) Math.round(Math.clamp(all[at + c], 0f, 1f) * 255));
                    }
                }
        return out.flip();
    }

    /** Any buffer's rest as bytes in the machine's order. */
    static ByteBuffer bytes(Buffer b) {
        if (b instanceof ByteBuffer bytes) return bytes.slice().order(ByteOrder.nativeOrder());
        int size = b instanceof java.nio.ShortBuffer ? 2 : b instanceof java.nio.LongBuffer || b instanceof java.nio.DoubleBuffer ? 8 : 4;
        ByteBuffer out = ByteBuffer.allocateDirect(b.remaining() * size).order(ByteOrder.nativeOrder());
        switch (b) {
            case java.nio.IntBuffer i -> out.asIntBuffer().put(i.duplicate());
            case java.nio.FloatBuffer f -> out.asFloatBuffer().put(f.duplicate());
            case java.nio.ShortBuffer s -> out.asShortBuffer().put(s.duplicate());
            case java.nio.DoubleBuffer v -> out.asDoubleBuffer().put(v.duplicate());
            default -> throw new IllegalArgumentException(b.getClass().getName());
        }
        return out;
    }

    /** After a change of an image: the smaller ones are made again when the mod asked for that. */
    public static void uploaded(int target, int level) {
        if (level != 0 || STATES.isEmpty()) return;
        State s = STATES.get(texture(target));
        if (s != null && s.mipmaps) gl.mipmaps(whole(target));
    }

    /**
     * A texture parameter the core profile does not have: kept, or its effect made; false for one the driver takes ({@link #value}).
     */
    public static boolean parameter(int target, int name, int value) {
        switch (name) {
            case PRIORITY -> {
                return true; // where the driver keeps the texture, no effect on the picture
            }
            case GENERATE_MIPMAP -> {
                int texture = texture(target);
                if (texture != 0 && (value != 0 || STATES.containsKey(texture))) state(texture).mipmaps = value != 0;
                return true;
            }
            case DEPTH_MODE -> {
                int texture = texture(target);
                if (texture == 0) return true;
                State s = state(texture);
                s.set(s.base, value);
                if (s.base == DEPTH) gl.swizzle(whole(target), reads(DEPTH, value, false));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** {@code GL_CLAMP} is the edge's colour here; it mixed in half the border's, which only shows with linear filtering at the very edge. */
    public static int value(int name, int value) {
        return value == CLAMP && (name == WRAP_S || name == WRAP_T || name == WRAP_R) ? CLAMP_TO_EDGE : value;
    }

    /** A 2D texture of alpha alone is about to be read by a mod's program ({@code program}), or by the game's shaders again. */
    public static void forProgram(int texture, boolean program) {
        if (alphas == 0) return;
        State s = STATES.get(texture);
        if (s == null || !s.alphaAlone() || s.inProgram == program) return;
        s.inProgram = program;
        int was = gl.bound(0x8069);
        if (was != texture) gl.bind(0x0DE1, texture);
        gl.swizzle(0x0DE1, reads(s.base, s.depthMode, program));
        if (was != texture) gl.bind(0x0DE1, was);
    }

    /** A deleted texture's name may come back as another's. */
    public static void deleted(int texture) {
        if (STATES.isEmpty()) return;
        State s = STATES.remove(texture);
        if (s != null && s.alphaAlone()) alphas--;
    }

    static void forget() {
        STATES.clear();
        alphas = 0;
    }
}
