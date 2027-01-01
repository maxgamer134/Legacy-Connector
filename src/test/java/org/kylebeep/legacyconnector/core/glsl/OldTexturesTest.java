package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.client.PixelTransfer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** What reaches the driver for a texture the core profile does not have. */
class OldTexturesTest {
    private static final int TEX = 0x0DE1, RED = 0x1903, GREEN = 0x1904, BLUE = 0x1905, ALPHA = 0x1906, RGBA = 0x1908, LUMINANCE = 0x1909, LUMINANCE_ALPHA = 0x190A, BYTES = 0x1401, FLOATS = 0x1406;
    private static final int DEPTH = 0x1902, DEPTH_MODE = 0x884B, MIPMAPS = 0x8191, INTENSITY = 0x8049;

    private static final class Calls implements OldTextures.Gl {
        final List<String> all = new ArrayList<>();
        int bound = 7;
        PixelTransfer.Store store = new PixelTransfer.Store(1, 0, 0, 0, false, false);
        ByteBuffer pixels;

        @Override
        public int bound(int binding) {
            return bound;
        }

        @Override
        public void bind(int target, int texture) {
            bound = texture;
            all.add("bind " + texture);
        }

        @Override
        public void swizzle(int target, int[] rgba) {
            all.add(bound + " reads " + Arrays.toString(rgba));
        }

        @Override
        public void mipmaps(int target) {
            all.add("mipmaps");
        }

        @Override
        public PixelTransfer.Store store() {
            return store;
        }

        @Override
        public ByteBuffer pixels(long address, long length) {
            all.add("read " + length + " at " + address);
            return null;
        }

        @Override
        public void image(int dimensions, int target, int level, int internal, int width, int height, int depth, int format, int type, ByteBuffer pixels) {
            this.pixels = pixels;
            all.add("image " + Integer.toHexString(internal) + " " + width + "x" + height + " " + Integer.toHexString(format) + " " + Integer.toHexString(type));
        }

        @Override
        public void part(int dimensions, int target, int level, int x, int y, int z, int width, int height, int depth, int format, int type, ByteBuffer pixels) {
            this.pixels = pixels;
            all.add("part " + x + "," + y + " " + width + "x" + height + " " + Integer.toHexString(format) + " " + Integer.toHexString(type));
        }

        @Override
        public ByteBuffer frame(int x, int y, int width, int height) {
            all.add("frame " + x + "," + y + " " + width + "x" + height);
            return floats(0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f);
        }

        ByteBuffer kept;
        int redType = 0x8C17, depthBits; // GL_UNSIGNED_NORMALIZED

        @Override
        public int level(int target, int level, int name) {
            return switch (name) {
                case 0x1000, 0x1001, 0x8071 -> name == 0x1000 ? 2 : 1;
                case 0x8C10 -> redType;
                case 0x884A -> depthBits;
                default -> throw new AssertionError(Integer.toHexString(name));
            };
        }

        @Override
        public ByteBuffer whole(int target, int level, int pixels) {
            all.add("whole " + pixels);
            return kept;
        }

        @Override
        public void temporary(int target, int width, int height, int depth, ByteBuffer pixels, Runnable read) {
            this.pixels = pixels;
            all.add("temporary " + Integer.toHexString(target) + " " + width + "x" + height);
            read.run();
        }
    }

    private static ByteBuffer floats(float... values) {
        ByteBuffer b = ByteBuffer.allocateDirect(values.length * 4).order(ByteOrder.nativeOrder());
        for (float v : values) b.putFloat(v);
        return b.flip();
    }

    private final Calls calls = new Calls();
    private OldTextures.Gl before;

    @BeforeEach
    void record() {
        before = OldTextures.gl;
        OldTextures.gl = calls;
        OldTextures.forget();
    }

    @AfterEach
    void back() {
        OldTextures.gl = before;
        OldTextures.forget();
    }

    private static ByteBuffer bytes(int... values) {
        ByteBuffer b = ByteBuffer.allocateDirect(values.length).order(ByteOrder.nativeOrder());
        for (int v : values) b.put((byte) v);
        return b.flip();
    }

    private byte[] uploaded() {
        byte[] out = new byte[calls.pixels.remaining()];
        calls.pixels.duplicate().get(out);
        return out;
    }

    private static String reads(int... from) {
        return Arrays.toString(from);
    }

    @Test
    void aLuminanceImageIsKeptAsRedAndReadAsGrey() {
        assertTrue(OldTextures.image(2, TEX, 0, LUMINANCE, 2, 1, 1, 0, LUMINANCE, BYTES, bytes(10, 200)));
        assertEquals(List.of("7 reads " + reads(RED, RED, RED, 1), "image 8229 2x1 1903 1401"), calls.all);
        assertArrayEquals(new byte[] {10, (byte) 200}, uploaded());
    }

    /** Alpha alone: the colour stays when nothing but the texture is there, a mod's program reads 0 for it. */
    @Test
    void anAlphaImageHasTwoReadings() {
        OldTextures.image(2, TEX, 0, ALPHA, 1, 1, 1, 0, ALPHA, BYTES, bytes(90));
        assertArrayEquals(new byte[] {90}, uploaded());
        assertEquals("7 reads " + reads(1, 1, 1, RED), calls.all.get(0));
        calls.all.clear();
        calls.bound = 3;
        OldTextures.forProgram(7, true);
        OldTextures.forProgram(7, true);
        OldTextures.forProgram(7, false);
        assertEquals(List.of("bind 7", "7 reads " + reads(0, 0, 0, RED), "bind 3", "bind 7", "7 reads " + reads(1, 1, 1, RED), "bind 3"), calls.all);
        OldTextures.deleted(7);
        calls.all.clear();
        OldTextures.forProgram(7, true);
        assertEquals(List.of(), calls.all, "the name may be another texture's now");
    }

    @Test
    void aPartOfAnAlphaImageGoesTheSameWay() {
        OldTextures.internal(TEX, 0, ALPHA);
        calls.all.clear();
        calls.store = new PixelTransfer.Store(1, 3, 1, 1, false, false);
        assertTrue(OldTextures.part(2, TEX, 0, 4, 5, 0, 2, 1, 1, ALPHA, BYTES, bytes(1, 2, 3, 4, 5, 6)));
        assertEquals(List.of("part 4,5 2x1 1903 1401"), calls.all);
        assertArrayEquals(new byte[] {5, 6}, uploaded(), "with the mod's row length and skips");
    }

    @Test
    void plainImagesAreTheCallersAndCostNothing() {
        assertFalse(OldTextures.image(2, TEX, 0, 0x8058, 2, 2, 1, 0, RGBA, BYTES, bytes(new int[16])));
        assertFalse(OldTextures.part(2, TEX, 0, 0, 0, 0, 2, 2, 1, RGBA, BYTES, bytes(new int[16])));
        assertEquals(0x8058, OldTextures.internal(TEX, 0, 0x8058));
        OldTextures.uploaded(TEX, 0);
        assertEquals(List.of(), calls.all);
    }

    @Test
    void oldInternalFormatsAndTheWayBack() {
        assertEquals(0x8058, OldTextures.internal(TEX, 0, 4));
        assertEquals(0x8051, OldTextures.internal(TEX, 0, 3));
        assertEquals(List.of(), calls.all);
        assertEquals(0x8229, OldTextures.internal(TEX, 0, INTENSITY));
        assertEquals(0x822A, OldTextures.internal(TEX, 1, 0x8042), "a smaller image of it changes no reading");
        assertEquals(0x822B, OldTextures.internal(TEX, 0, 0x8045));
        assertEquals(0x8058, OldTextures.internal(TEX, 0, 0x8058));
        assertEquals(List.of("7 reads " + reads(RED, RED, RED, RED), "7 reads " + reads(RED, RED, RED, GREEN), "7 reads " + reads(RED, GREEN, BLUE, ALPHA)), calls.all);
    }

    @Test
    void aDepthReadsGreyOrAsTheModSays() {
        assertEquals(DEPTH, OldTextures.internal(TEX, 0, DEPTH));
        assertTrue(OldTextures.parameter(TEX, DEPTH_MODE, INTENSITY));
        assertEquals(List.of("7 reads " + reads(RED, RED, RED, 1), "7 reads " + reads(RED, RED, RED, RED)), calls.all);
    }

    @Test
    void theModeMayComeBeforeTheDepthImage() {
        OldTextures.parameter(TEX, DEPTH_MODE, ALPHA);
        OldTextures.internal(TEX, 0, 0x81A6);
        OldTextures.forProgram(7, true);
        assertEquals(List.of("7 reads " + reads(1, 1, 1, RED), "7 reads " + reads(0, 0, 0, RED)), calls.all);
    }

    @Test
    void theSmallerImagesFollowEveryUpload() {
        assertTrue(OldTextures.parameter(TEX, MIPMAPS, 1));
        OldTextures.uploaded(TEX, 0);
        OldTextures.uploaded(TEX, 1);
        OldTextures.image(2, TEX, 0, LUMINANCE, 1, 1, 1, 0, LUMINANCE, BYTES, bytes(1));
        assertEquals(2, calls.all.stream().filter("mipmaps"::equals).count());
        OldTextures.parameter(TEX, MIPMAPS, 0);
        OldTextures.uploaded(TEX, 0);
        assertEquals(2, calls.all.stream().filter("mipmaps"::equals).count());
    }

    @Test
    void aBorderIsLeftOut() {
        assertTrue(OldTextures.image(2, TEX, 0, LUMINANCE, 3, 3, 1, 1, LUMINANCE, BYTES, bytes(1, 2, 3, 4, 5, 6, 7, 8, 9)));
        assertEquals("image 8229 1x1 1903 1401", calls.all.get(1));
        assertArrayEquals(new byte[] {5}, uploaded());
    }

    @Test
    void finerPixelsStayFloats() {
        ByteBuffer b = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).putFloat(0, -2.5f);
        OldTextures.image(2, TEX, 0, 0x8818, 1, 1, 1, 0, LUMINANCE, FLOATS, b);
        assertEquals("image 822e 1x1 1903 1406", calls.all.get(1));
        assertEquals(-2.5f, calls.pixels.getFloat(0));
    }

    @Test
    void anImageWithoutABufferAsksWhereGlReads() {
        OldTextures.image(2, TEX, 0, ALPHA, 4, 2, 1, 0, ALPHA, BYTES, 16L);
        OldTextures.image(2, TEX, 0, ALPHA, 4, 2, 1, 0, ALPHA, BYTES, (ByteBuffer) null);
        assertEquals(List.of("read 8 at 16", "read 8 at 0"), calls.all.stream().filter(c -> c.startsWith("read")).toList());
    }

    /** Font caches fill an alpha texture with coloured pixels: GL takes their alpha, the driver alone would take their red. */
    @Test
    void colouredPixelsInAnAlphaImageGiveTheirAlpha() {
        ByteBuffer pixel = bytes(1, 2, 3, 40);
        assertTrue(OldTextures.image(2, TEX, 0, 0x803C, 1, 1, 1, 0, RGBA, BYTES, pixel));
        assertEquals("image 8229 1x1 1903 1401", calls.all.get(1));
        assertArrayEquals(new byte[] {40}, uploaded());
        assertTrue(OldTextures.part(2, TEX, 0, 3, 4, 0, 1, 1, 1, 0x80E1, BYTES, pixel));
        assertEquals("part 3,4 1x1 1903 1401", calls.all.get(2));
        assertArrayEquals(new byte[] {40}, uploaded());
        OldTextures.image(2, TEX, 0, LUMINANCE_ALPHA, 1, 1, 1, 0, RGBA, BYTES, pixel);
        assertArrayEquals(new byte[] {1, 40}, uploaded(), "luminance is the red");
        assertFalse(OldTextures.image(2, TEX, 0, LUMINANCE, 1, 1, 1, 0, RGBA, BYTES, pixel), "the driver takes the red itself");
        OldTextures.internal(TEX, 0, LUMINANCE); // as OldGlTextures goes on then
        assertFalse(OldTextures.part(2, TEX, 0, 0, 0, 0, 1, 1, 1, RGBA, BYTES, pixel));
    }

    @Test
    void plainPixelsAreNotTransferredASecondTime() {
        OldTextures.internal(TEX, 0, ALPHA);
        PixelTransfer.set(0x0D1C, 0.5f); // GL_ALPHA_SCALE
        try {
            OldTextures.part(2, TEX, 0, 0, 0, 0, 1, 1, 1, RGBA, BYTES, bytes(0, 0, 0, 40));
            assertArrayEquals(new byte[] {40}, uploaded(), "the shim has applied it");
            OldTextures.part(2, TEX, 0, 0, 0, 0, 1, 1, 1, ALPHA, BYTES, bytes(40));
            assertArrayEquals(new byte[] {20}, uploaded());
        } finally {
            PixelTransfer.set(0x0D1C, 1);
        }
    }

    @Test
    void aCopyOfTheFrameGivesItsAlpha() {
        assertFalse(OldTextures.copyImage(2, TEX, 0, LUMINANCE, 1, 2, 2, 1));
        assertFalse(OldTextures.copyPart(2, TEX, 0, 3, 4, 0, 1, 2, 2, 1), "nothing keeps its alpha elsewhere");
        assertEquals(List.of(), calls.all);
        assertTrue(OldTextures.copyImage(2, TEX, 0, ALPHA, 1, 2, 2, 1));
        assertEquals(List.of("7 reads " + reads(1, 1, 1, RED), "image 8229 2x1 1903 1401", "frame 1,2 2x1", "part 0,0 2x1 1903 1406"), calls.all);
        assertEquals(0.4f, calls.pixels.getFloat(0));
        assertEquals(0.8f, calls.pixels.getFloat(4));
    }

    /** A name deleted past the layer comes back for a new texture, which reads red to alpha until it is told otherwise. */
    @Test
    void aNameGivenOutAgainIsSetUpAgain() {
        for (int internal : new int[] {ALPHA, DEPTH}) {
            OldTextures.forget();
            calls.all.clear();
            OldTextures.internal(TEX, 0, internal);
            OldTextures.forProgram(7, true);
            String reads = calls.all.get(0);
            calls.all.clear();
            OldTextures.internal(TEX, 0, internal);
            assertEquals(List.of(reads), calls.all);
        }
    }

    @Test
    void aDeletedNameIsForgotten() {
        OldTextures.internal(TEX, 0, ALPHA);
        OldTextures.deleted(0);
        assertTrue(OldTextures.part(2, TEX, 0, 0, 0, 0, 1, 1, 1, RGBA, BYTES, bytes(1, 2, 3, 4)));
        OldTextures.deleted(7);
        calls.all.clear();
        assertFalse(OldTextures.part(2, TEX, 0, 0, 0, 0, 1, 1, 1, RGBA, BYTES, bytes(1, 2, 3, 4)), "the game's texture now");
        assertEquals(0x8058, OldTextures.internal(TEX, 0, 0x8058));
        assertEquals(List.of(), calls.all);
    }

    /** Each of the four forms tells the record before the driver is asked. */
    @Test
    void everyDeletionIsSeen() throws Exception {
        ClassNode node = new ClassNode();
        try (var in = OldGlTextures.class.getResourceAsStream("OldGlTextures.class")) {
            new ClassReader(in).accept(node, 0);
        }
        int n = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.endsWith("glDeleteTextures")) continue;
            List<String> order = new ArrayList<>();
            for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c && (c.name.equals("deleted") || c.name.startsWith("gl") || c.name.startsWith("ngl"))) order.add(c.name);
            assertEquals(List.of("deleted", m.name), order, m.desc);
            n++;
        }
        assertEquals(4, n);
    }

    /** Reads the bound texture, whose two pixels the driver keeps as {@code kept}, back as {@code format}; the pixels the driver writes out instead, or null for its own. */
    private float[] got(int format, float... kept) {
        calls.all.clear();
        calls.kept = floats(kept);
        calls.pixels = null;
        OldTextures.get(TEX, 0, format, (target, level, as) -> calls.all.add("read " + Integer.toHexString(target) + " " + level + " as " + Integer.toHexString(as)));
        if (calls.pixels == null) return null;
        float[] out = new float[8];
        calls.pixels.asFloatBuffer().get(out);
        return out;
    }

    /** GL 2.1, table 6.1: alpha alone is (0,0,0,A), luminance (L,0,0,1), luminance and alpha (L,0,0,A). The driver has them in red, or red and green. */
    @Test
    void anOldImageIsReadBackAsItWas() {
        OldTextures.internal(TEX, 0, ALPHA);
        assertArrayEquals(new float[] {0, 0, 0, 0.2f, 0, 0, 0, 0.8f}, got(RGBA, 0.2f, 0, 0, 1, 0.8f, 0, 0, 1));
        assertEquals(List.of("whole 2", "temporary de1 2x1", "read de1 0 as 1908"), calls.all);
        assertArrayEquals(new float[] {0.2f, 0, 0, 0.2f, 0.8f, 0, 0, 0.8f}, got(ALPHA, 0.2f, 0, 0, 1, 0.8f, 0, 0, 1));
        assertEquals("read de1 0 as 1903", calls.all.getLast());
        OldTextures.internal(TEX, 0, LUMINANCE_ALPHA);
        assertArrayEquals(new float[] {0.1f, 0, 0, 0.7f, 0.3f, 0, 0, 0.4f}, got(0x80E1, 0.1f, 0.7f, 0, 1, 0.3f, 0.4f, 0, 1));
        assertEquals("read de1 0 as 80e1", calls.all.getLast());
        got(LUMINANCE_ALPHA, 0.1f, 0.7f, 0, 1, 0.3f, 0.4f, 0, 1);
        assertEquals(0.7f, calls.pixels.getFloat(4));
        assertEquals("read de1 0 as 8227", calls.all.getLast());
        OldTextures.internal(TEX, 0, LUMINANCE);
        assertEquals(null, got(RGBA), "the driver gives (L,0,0,1) itself");
        assertEquals(List.of("read de1 0 as 1908"), calls.all);
    }

    /** Red, green and blue together, at most 1 unless the image holds floats. */
    @Test
    void aLuminanceOfTodaysImageIsTheSum() {
        float[] out = got(LUMINANCE, 0.25f, 0.125f, 0.5f, 0.3f, 0.5f, 0.5f, 0.5f, 1);
        assertEquals(0.875f, out[0]);
        assertEquals(1f, out[4]);
        calls.redType = FLOATS;
        assertEquals(1.5f, got(LUMINANCE, 0.25f, 0.125f, 0.5f, 0.3f, 0.5f, 0.5f, 0.5f, 1)[4]);
        assertEquals(null, got(RGBA));
        assertEquals(List.of("read de1 0 as 1908"), calls.all);
    }

    /** A depth has no colour to give: the driver is asked as before and refuses. */
    @Test
    void aDepthIsLeftToTheDriver() {
        calls.depthBits = 24;
        assertEquals(null, got(LUMINANCE));
        calls.depthBits = 0;
        OldTextures.internal(TEX, 0, DEPTH);
        assertEquals(null, got(DEPTH));
    }

    @Test
    void wrapModes() {
        assertEquals(0x812F, OldTextures.value(0x2802, 0x2900));
        assertEquals(0x2901, OldTextures.value(0x2803, 0x2901));
        assertEquals(0x2900, OldTextures.value(0x2801, 0x2900));
        assertTrue(OldTextures.parameter(TEX, 0x8066, 1));
        assertFalse(OldTextures.parameter(TEX, 0x2801, 0x2600));
    }

    private static boolean texture(String name) {
        return name.matches("gl((Copy)?Tex(Sub)?Image[123]D|GetTexImage|TexParameter(i|f|iv|fv)|DeleteTextures)");
    }

    /** The loader only changes the class of a 1.16.5 mod's call: each of LWJGL's has to be there. */
    @Test
    void everySignatureOfLwjglIsThere() throws Exception {
        int n = 0;
        for (Class<?> gl : new Class<?>[] {org.lwjgl.opengl.GL11.class, org.lwjgl.opengl.GL12.class}) {
            for (Method m : gl.getMethods()) {
                if (!Modifier.isStatic(m.getModifiers()) || !texture(m.getName())) continue;
                assertNotNull(OldGlTextures.class.getMethod(m.getName(), m.getParameterTypes()));
                n++;
            }
        }
        assertTrue(n >= 84, "found " + n);
    }

    /** The shim's calls end there as well, none at the driver. */
    @Test
    void theShimsTextureCallsGoThere() throws Exception {
        for (String c : new String[] {"GL11Guard", "GL12"}) {
            ClassNode node = new ClassNode();
            try (var in = OldTexturesTest.class.getResourceAsStream("/legacyconnector/v1_7_10/org/lwjgl/opengl/" + c + ".class")) {
                new ClassReader(in).accept(node, 0);
            }
            int there = 0;
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode i : m.instructions) {
                    if (!(i instanceof MethodInsnNode call) || !texture(call.name)) continue;
                    assertEquals("org/kylebeep/legacyconnector/core/glsl/OldGlTextures", call.owner, c + "." + m.name + m.desc);
                    there++;
                }
            }
            assertEquals(c.equals("GL12") ? 21 : 63, there, c);
        }
    }
}
