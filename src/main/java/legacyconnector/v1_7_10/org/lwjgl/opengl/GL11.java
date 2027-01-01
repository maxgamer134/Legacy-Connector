package legacyconnector.v1_7_10.org.lwjgl.opengl;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.FloatBuffer;
import org.kylebeep.legacyconnector.core.glsl.LegacyPrograms;
import org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists;
import org.kylebeep.legacyconnector.v1_7_10.client.DrawStats;
import org.kylebeep.legacyconnector.v1_7_10.client.GlNotes;
import org.kylebeep.legacyconnector.core.glsl.RenderModes;
import org.kylebeep.legacyconnector.v1_7_10.client.Evaluators;
import org.kylebeep.legacyconnector.v1_7_10.client.PixelDraws;
import org.kylebeep.legacyconnector.v1_7_10.client.PixelTransfer;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.slf4j.LoggerFactory;

/**
 * Legacy {@code org.lwjgl.opengl.GL11}. Extends LWJGL 3's GL11, so every constant and every core-profile function
 * resolves to the real one; the fixed-function calls that no longer exist on Minecraft 1.21's core profile (matrix
 * stack, current color, lighting, alpha test, immediate mode) are re-implemented here on top of
 * {@link RenderContext} instead of crashing the game.
 */
public class GL11 extends GL11Guard {

    protected GL11() {
    }

    private static volatile java.util.Map<Integer, String> driverStrings = java.util.Map.of();

    public static void mcc$captureDriverStrings() {
        var values = new java.util.HashMap<Integer, String>();
        for (int key : new int[] {GL_VENDOR, GL_RENDERER, GL_VERSION, org.lwjgl.opengl.GL20.GL_SHADING_LANGUAGE_VERSION}) {
            String value = org.lwjgl.opengl.GL11.glGetString(key);
            if (value != null) values.put(key, value);
        }
        driverStrings = java.util.Map.copyOf(values);
    }

    public static String glGetString(int key) {
        return RenderSystem.isOnRenderThread() ? org.lwjgl.opengl.GL11.glGetString(key) : driverStrings.get(key);
    }

    // ------------------------------------------------------------------ texture queries

    private static final int GL_TEXTURE_BINDING_2D = 0x8069;
    private static final int GL_TEXTURE_WIDTH = 4096;
    private static final int GL_TEXTURE_HEIGHT = 4097;

    /**
     * Legacy bind calls only tell the render context which texture is current, so the real GL binding is unrelated to it: width and
     * height of "the bound texture" (mods compute UVs from them, Custom Main Menu's images) are read from the texture the legacy code bound.
     */
    public static int glGetTexLevelParameteri(int target, int level, int pname) {
        boolean size = target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D && (pname == GL_TEXTURE_WIDTH || pname == GL_TEXTURE_HEIGHT);
        // a texture made on this loader thread is no file and has no GL texture yet
        if (size && (RenderSystem.isOnRenderThread() || org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.bound() == 0)) {
            int[] known = org.kylebeep.legacyconnector.v1_7_10.client.BoundTextureSize.sheetOf(RenderContext.sheet(), org.kylebeep.legacyconnector.util.LegacyCallers::callerWrittenFor);
            // mods load on a thread without a GL context, where GL cannot be asked
            if (known == null && !RenderSystem.isOnRenderThread()) known = org.kylebeep.legacyconnector.v1_7_10.client.BoundTextureSize.ofFile(RenderContext.texture(), RenderContext.sheet());
            if (known != null) return Math.max(1, (pname == GL_TEXTURE_WIDTH ? known[0] : known[1]) >> level);
        }
        if (size && RenderSystem.isOnRenderThread()) {
            var rl = RenderContext.texture();
            if (rl != null && RenderContext.mcc$boundById() < 0) {
                try {
                    int id = net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(rl).getId();
                    int previous = org.lwjgl.opengl.GL11.glGetInteger(GL_TEXTURE_BINDING_2D);
                    GlStateManager._bindTexture(id);
                    int value = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(target, level, pname);
                    GlStateManager._bindTexture(previous);
                    return value;
                } catch (RuntimeException | LinkageError e) {
                    // fall back to whatever is bound
                }
            }
        }
        return GL11Guard.glGetTexLevelParameteri(target, level, pname);
    }

    /** LWJGL 2's {@code glGetTexLevelParameter(target, level, pname, buffer)} (the old name of glGetTexLevelParameteriv): the value at the buffer's position. */
    public static void glGetTexLevelParameter(int target, int level, int pname, java.nio.IntBuffer params) {
        params.put(params.position(), glGetTexLevelParameteri(target, level, pname));
    }

    // ------------------------------------------------------------------ texture uploads (see GlPixels)

    public static void glTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, java.nio.ByteBuffer pixels) {
        PixelTransfer.Upload changed = mcc$transferred(width, height, format, type, pixels);
        if (changed != null) {
            mcc$tight(() -> glTexImage2D(target, level, internalFormat, width, height, border, changed.format(), changed.type(), changed.pixels()));
            return;
        }
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexImage2D", target, level, internalFormat, width, height, border, format, type, pixels);
        if (!RenderSystem.isOnRenderThread()) {
            java.nio.ByteBuffer copy = org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.copy(pixels);
            org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.recordBound(real -> GL11Guard.glTexImage2D(target, level, internalFormat, width, height, border, format, type,
                    org.kylebeep.legacyconnector.v1_7_10.client.GlPixels.safe(copy, width, height, format, type)));
            return;
        }
        LegacyPrograms.stateAboutToChange(); // geometry waiting to be drawn was drawn with the old picture
        RenderContext.mcc$bindForGl(target);
        GL11Guard.glTexImage2D(target, level, internalFormat, width, height, border, format, type, org.kylebeep.legacyconnector.v1_7_10.client.GlPixels.safe(pixels, width, height, format, type));
    }

    public static void glTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, java.nio.IntBuffer pixels) {
        PixelTransfer.Upload changed = mcc$transferred(width, height, format, type, pixels);
        if (changed != null) {
            mcc$tight(() -> glTexImage2D(target, level, internalFormat, width, height, border, changed.format(), changed.type(), changed.pixels()));
            return;
        }
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexImage2D", target, level, internalFormat, width, height, border, format, type, pixels);
        if (!RenderSystem.isOnRenderThread()) {
            java.nio.IntBuffer copy = org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.copy(pixels);
            org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.recordBound(real -> GL11Guard.glTexImage2D(target, level, internalFormat, width, height, border, format, type,
                    org.kylebeep.legacyconnector.v1_7_10.client.GlPixels.safe(copy, width, height, format, type)));
            return;
        }
        LegacyPrograms.stateAboutToChange(); // geometry waiting to be drawn was drawn with the old picture
        RenderContext.mcc$bindForGl(target);
        GL11Guard.glTexImage2D(target, level, internalFormat, width, height, border, format, type, org.kylebeep.legacyconnector.v1_7_10.client.GlPixels.safe(pixels, width, height, format, type));
    }

    public static void glTexSubImage2D(int target, int level, int xOffset, int yOffset, int width, int height, int format, int type, java.nio.ByteBuffer pixels) {
        PixelTransfer.Upload changed = mcc$transferred(width, height, format, type, pixels);
        if (changed != null) {
            mcc$tight(() -> glTexSubImage2D(target, level, xOffset, yOffset, width, height, changed.format(), changed.type(), changed.pixels()));
            return;
        }
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexSubImage2D", target, level, xOffset, yOffset, width, height, format, type, pixels);
        if (!RenderSystem.isOnRenderThread()) {
            java.nio.ByteBuffer copy = org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.copy(pixels);
            org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.recordBound(real -> GL11Guard.glTexSubImage2D(target, level, xOffset, yOffset, width, height, format, type,
                    org.kylebeep.legacyconnector.v1_7_10.client.GlPixels.safe(copy, width, height, format, type)));
            return;
        }
        LegacyPrograms.stateAboutToChange();
        RenderContext.mcc$bindForGl(target);
        GL11Guard.glTexSubImage2D(target, level, xOffset, yOffset, width, height, format, type, org.kylebeep.legacyconnector.v1_7_10.client.GlPixels.safe(pixels, width, height, format, type));
        org.kylebeep.legacyconnector.v1_6_4.bridge.SheetWrites147.written(target, level, xOffset, yOffset, width, height, format, type, pixels);
    }

    public static void glTexSubImage2D(int target, int level, int xOffset, int yOffset, int width, int height, int format, int type, java.nio.IntBuffer pixels) {
        PixelTransfer.Upload changed = mcc$transferred(width, height, format, type, pixels);
        if (changed != null) {
            mcc$tight(() -> glTexSubImage2D(target, level, xOffset, yOffset, width, height, changed.format(), changed.type(), changed.pixels()));
            return;
        }
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexSubImage2D", target, level, xOffset, yOffset, width, height, format, type, pixels);
        if (!RenderSystem.isOnRenderThread()) {
            java.nio.IntBuffer copy = org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.copy(pixels);
            org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.recordBound(real -> GL11Guard.glTexSubImage2D(target, level, xOffset, yOffset, width, height, format, type,
                    org.kylebeep.legacyconnector.v1_7_10.client.GlPixels.safe(copy, width, height, format, type)));
            return;
        }
        LegacyPrograms.stateAboutToChange();
        RenderContext.mcc$bindForGl(target);
        GL11Guard.glTexSubImage2D(target, level, xOffset, yOffset, width, height, format, type, org.kylebeep.legacyconnector.v1_7_10.client.GlPixels.safe(pixels, width, height, format, type));
        org.kylebeep.legacyconnector.v1_6_4.bridge.SheetWrites147.written(target, level, xOffset, yOffset, width, height, format, type, pixels);
    }

    // ------------------------------------------------------------------ LWJGL 2 overloads without the "v" suffix

    private static final int GL_MODELVIEW_MATRIX = 0x0BA6;
    private static final int GL_PROJECTION_MATRIX = 0x0BA7;
    private static final int GL_CURRENT_COLOR = 0x0B00;
    private static final int GL_CURRENT_PROGRAM = 0x8B8D;

    /** Kept for {@code GL_COLOR_CLEAR_VALUE} (see {@code LegacyFog.keepClearColor}). */
    public static void glClearColor(float red, float green, float blue, float alpha) {
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.keepClearColor(red, green, blue, alpha);
        GL11Guard.glClearColor(red, green, blue, alpha);
    }

    /** The matrix stack is emulated, so the current model-view and projection matrices come from the render context. */
    public static void glGetFloat(int pname, FloatBuffer params) {
        if (pname == GL_MODELVIEW_MATRIX) {
            if (RenderContext.pose() != null) RenderContext.readModelView(params);
            else if (RenderSystem.isOnRenderThread()) org.kylebeep.legacyconnector.core.glsl.MatrixBuffers.put(RenderSystem.getModelViewMatrix(), params);
        } else if (pname == GL_PROJECTION_MATRIX) {
            RenderContext.readProjection(params);
        } else if (pname == GL_CURRENT_COLOR) {
            RenderContext.currentColor(params);
        } else if (pname == org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.GL_FOG_COLOR) {
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.currentColor(params);
        } else if (pname == org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.GL_COLOR_CLEAR_VALUE
                && org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.clearColor() != null) {
            float[] clear = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.clearColor();
            for (int i = 0; i < 4 && i < params.remaining(); i++) params.put(params.position() + i, clear[i]);
        } else if (pname == GL_CURRENT_RASTER_POSITION || pname == GL_CURRENT_RASTER_COLOR) {
            float[] raster = pname == GL_CURRENT_RASTER_POSITION ? PixelDraws.position() : PixelDraws.colour();
            for (int i = 0; i < 4 && i < params.remaining(); i++) params.put(params.position() + i, raster[i]);
        } else if (emulatedSwitch(pname)) {
            params.put(params.position(), glIsEnabled(pname) ? 1F : 0F);
        } else if (!Float.isNaN(RenderContext.tracked(pname))) {
            params.put(params.position(), RenderContext.tracked(pname));
        } else if (!legacyOnly(pname)) {
            GlNotes.realQuery("glGetFloat", pname);
            GL11Guard.glGetFloatv(pname, params);
        } else {
            GlNotes.zeroQuery("glGetFloat", pname);
        }
    }

    public static void glGetInteger(int pname, java.nio.IntBuffer params) {
        if (pname == GL_CURRENT_PROGRAM) {
            params.put(params.position(), org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.currentId());
        } else if (emulatedSwitch(pname)) {
            params.put(params.position(), glIsEnabled(pname) ? 1 : 0);
        } else if (!Float.isNaN(RenderContext.tracked(pname))) {
            params.put(params.position(), integer(pname, RenderContext.tracked(pname)));
        } else if (!legacyOnly(pname)) {
            GlNotes.realQuery("glGetInteger", pname);
            GL11Guard.glGetIntegerv(pname, params);
        } else {
            GlNotes.zeroQuery("glGetInteger", pname);
        }
    }

    public static void glGetBoolean(int pname, java.nio.ByteBuffer params) {
        if (emulatedSwitch(pname)) {
            params.put(params.position(), (byte) (glIsEnabled(pname) ? 1 : 0));
        } else if (!Float.isNaN(RenderContext.tracked(pname))) {
            params.put(params.position(), (byte) (RenderContext.tracked(pname) != 0 ? 1 : 0));
        } else if (!legacyOnly(pname)) {
            GlNotes.realQuery("glGetBoolean", pname);
            GL11Guard.glGetBooleanv(pname, params);
        } else {
            GlNotes.zeroQuery("glGetBoolean", pname);
        }
    }

    public static void glGetDouble(int pname, java.nio.DoubleBuffer params) {
        int floats = emulatedFloats(pname);
        if (floats > 0) {
            // what glGetFloat answers from the render context; an element it leaves alone keeps the caller's value
            FloatBuffer answer = org.lwjgl.BufferUtils.createFloatBuffer(floats);
            int n = Math.min(floats, params.remaining()), from = params.position();
            for (int i = 0; i < n; i++) answer.put(i, (float) params.get(from + i));
            glGetFloat(pname, answer);
            for (int i = 0; i < n; i++) params.put(from + i, answer.get(i));
        } else if (emulatedSwitch(pname)) {
            params.put(params.position(), glIsEnabled(pname) ? 1D : 0D);
        } else if (!Float.isNaN(RenderContext.tracked(pname))) {
            params.put(params.position(), RenderContext.tracked(pname));
        } else if (!legacyOnly(pname)) {
            GlNotes.realQuery("glGetDouble", pname);
            GL11Guard.glGetDoublev(pname, params);
        } else {
            GlNotes.zeroQuery("glGetDouble", pname);
        }
    }

    /** How many values the state has that {@link #glGetFloat(int, FloatBuffer)} answers from the render context, 0 for any other. */
    private static int emulatedFloats(int pname) {
        if (pname == GL_MODELVIEW_MATRIX || pname == GL_PROJECTION_MATRIX) return 16;
        return pname == GL_CURRENT_COLOR || pname == GL_CURRENT_RASTER_POSITION || pname == GL_CURRENT_RASTER_COLOR
                || pname == org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.GL_FOG_COLOR
                || pname == org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.GL_COLOR_CLEAR_VALUE ? 4 : 0;
    }

    /**
     * State that exists only in the fixed-function pipeline (current colour, lists, lighting, fog, matrix mode and stacks, alpha test,
     * ...): querying it in a core profile raises GL_INVALID_ENUM, which the debug callback logged on every frame (#35).
     */
    private static boolean legacyOnly(int pname) {
        return (pname >= 0x0B00 && pname <= 0x0B0F) || (pname >= 0x0B30 && pname <= 0x0B33) || (pname >= 0x0B50 && pname <= 0x0B6F)
                || pname == 0x0BA0 || (pname >= 0x0BA3 && pname <= 0x0BA5) || pname == 0x0BA8 || pname == 0x0BB0
                || (pname >= 0x0BC0 && pname <= 0x0BC3) || (pname >= 0x0C30 && pname <= 0x0C31) || (pname >= 0x0C40 && pname <= 0x0C41);
    }

    public static float glGetFloat(int pname) {
        if (pname == 2849) return RenderContext.lineWidth(); // GL_LINE_WIDTH: the layer's own, GL's stays 1 (see GL11Guard.glLineWidth)
        if (emulatedSwitch(pname)) return glIsEnabled(pname) ? 1F : 0F;
        if (pname == org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.GL_COLOR_CLEAR_VALUE) {
            float[] clear = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.clearColor();
            if (clear != null) return clear[0];
        }
        float tracked = RenderContext.tracked(pname);
        if (!Float.isNaN(tracked)) return tracked;
        if (legacyOnly(pname)) {
            GlNotes.zeroQuery("glGetFloat", pname);
            return 0F;
        }
        GlNotes.realQuery("glGetFloat", pname);
        return GL11Guard.glGetFloat(pname);
    }

    public static int glGetInteger(int pname) {
        if (emulatedSwitch(pname)) return glIsEnabled(pname) ? 1 : 0;
        float tracked = RenderContext.tracked(pname);
        if (!Float.isNaN(tracked)) return integer(pname, tracked);
        // legacy programs are the layer's own (GlCompat): code that saves the bound program and binds it back after its pass gets that one
        if (pname == GL_CURRENT_PROGRAM) return org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.currentId();
        if (pname == 3041) return RenderContext.blendSrc(); // GL_BLEND_SRC
        if (pname == 3040) return RenderContext.blendDst(); // GL_BLEND_DST
        if (pname == GL_TEXTURE_BINDING_2D && RenderSystem.isOnRenderThread() && RenderContext.onDefaultTextureUnit()) {
            // legacy code saves the bound texture and binds it back after an overlay pass (eyes, glow layers); the binding it drew with is the
            // emulated one, which the real GL binding does not follow
            int id = RenderContext.currentTextureGlId();
            if (id != 0) return id;
        }
        int bits = framebufferBits(pname);
        if (bits >= 0) return bits;
        if (legacyOnly(pname)) {
            GlNotes.zeroQuery("glGetInteger", pname);
            return 0;
        }
        GlNotes.realQuery("glGetInteger", pname);
        return GL11Guard.glGetInteger(pname);
    }

    /**
     * GL_RED_BITS ... GL_STENCIL_BITS of the default framebuffer: removed from the core profile (GL_INVALID_ENUM there), answered for the game's
     * main render target as the legacy context did (8 bits per color channel, 24 depth bits, 8 stencil bits when it has a stencil buffer).
     */
    private static int framebufferBits(int pname) {
        switch (pname) {
            case 0x0D52: case 0x0D53: case 0x0D54: case 0x0D55: return 8;
            case 0x0D56: return 24;
            case 0x0D57: {
                var target = net.minecraft.client.Minecraft.getInstance().getMainRenderTarget();
                return target != null && target.isStencilEnabled() ? 8 : 0;
            }
            default: return -1;
        }
    }

    public static double glGetDouble(int pname) {
        if (emulatedSwitch(pname)) return glIsEnabled(pname) ? 1D : 0D;
        float tracked = RenderContext.tracked(pname);
        if (!Float.isNaN(tracked)) return tracked;
        if (legacyOnly(pname)) {
            GlNotes.zeroQuery("glGetDouble", pname);
            return 0D;
        }
        GlNotes.realQuery("glGetDouble", pname);
        return GL11Guard.glGetDouble(pname);
    }

    public static boolean glGetBoolean(int pname) {
        // Fisk's Heroes tells its texture pass from its hurt-overlay pass by GL_TEXTURE_2D, and drew suits as the overlay pass
        if (emulatedSwitch(pname)) return glIsEnabled(pname);
        float tracked = RenderContext.tracked(pname);
        if (!Float.isNaN(tracked)) return tracked != 0F;
        if (legacyOnly(pname)) {
            GlNotes.zeroQuery("glGetBoolean", pname);
            return false;
        }
        GlNotes.realQuery("glGetBoolean", pname);
        return GL11Guard.glGetBoolean(pname);
    }

    /** A tracked value as an integer query gives it: the alpha reference, a value from 0 to 1, over the whole integer range, any other rounded. */
    private static int integer(int pname, float value) {
        return pname == 0x0BC2 ? (int) (value * (double) Integer.MAX_VALUE) : Math.round(value);
    }

    /**
     * A switch of the fixed-function pipeline ({@code glEnable}): every {@code glGet} answers it like {@code glIsEnabled}, as 1 or 0. The modern context
     * does not know them any more: a renderer that reads one for each part it draws cost an error and a log line every time, and the picture stood still.
     */
    private static boolean emulatedSwitch(int pname) {
        switch (pname) {
            case 3553: case 2896: case 3008: case 2912: case 2852: case 3058: case 2977: case 32826: case 2903: case 3552: case 3168: case 3169: case 3170: case 3171: case 0x8458: case GL_POLYGON_STIPPLE:
                return true;
            default:
                return (pname >= 0x4000 && pname <= 0x4007) || (pname >= 0x3000 && pname <= 0x3005) || (pname >= 0x8074 && pname <= 0x8079) || pname == 0x8457 || pname == 0x845E || Evaluators.owns(pname);
        }
    }

    /** Fixed-function capabilities (lighting, alpha test, fog, texturing, normalization...) are not GL capabilities any more: the tracked emulated state answers. */
    public static boolean glIsEnabled(int cap) {
        switch (cap) {
            case 3553: return org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.unitTexture2d();
            case 2896: case 3008: case 2912: return RenderContext.fixedFunctionEnabled(cap); // GL_LIGHTING, GL_ALPHA_TEST, GL_FOG
            case 32826: return RenderContext.rescaleNormal();
            case 2977: return RenderContext.normalizeNormals();
            case 2852: return RenderContext.lineStipple();
            case 0x8458: return RenderContext.mcc$colorSum(); // GL_COLOR_SUM
            case 2903: return org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.current().colorMaterial(); // GL_COLOR_MATERIAL
            case GL_POLYGON_STIPPLE: return RenderContext.mcc$polygonStipple();
            case 3058: return RenderContext.logic(); // a drawn type leaves the real one off
            case 3168: case 3169: case 3170: case 3171: return RenderContext.mcc$texGenEnabled(cap - 3168); // GL_TEXTURE_GEN_S..Q
            case 0x8074: case 0x8075: case 0x8076: case 0x8077: case 0x8078: case 0x8079: case 0x8457: case 0x845E: // GL_VERTEX_ARRAY .. GL_EDGE_FLAG_ARRAY, fog, secondary colour
                return org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.isEnabled(cap);
            case 3552:
                return false;
            default:
                if (cap >= 0x4000 && cap <= 0x4007) return false; // GL_LIGHT0..7
                if (cap >= 0x3000 && cap <= 0x3005) return RenderContext.mcc$clipEnabled(cap - 0x3000); // GL_CLIP_PLANE0..5
                if (Evaluators.owns(cap)) return Evaluators.enabled(cap);
                float tracked = RenderContext.tracked(cap);
                if (!Float.isNaN(tracked)) return tracked != 0F;
                GlNotes.realQuery("glIsEnabled", cap);
                return GL11Guard.glIsEnabled(cap);
        }
    }

    public static void glTexParameter(int target, int pname, FloatBuffer params) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexParameter", target, pname, params);
        GL11Guard.glTexParameterfv(target, pname, params);
    }

    public static void glTexParameter(int target, int pname, java.nio.IntBuffer params) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexParameter", target, pname, params);
        GL11Guard.glTexParameteriv(target, pname, params);
    }

    public static void glTexGen(int coord, int pname, FloatBuffer params) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexGen", coord, pname, params);
        if (params == null || params.remaining() < 4) return;
        if (DisplayLists.recording()) {
            FloatBuffer kept = mcc$copy(params);
            if (DisplayLists.record(() -> glTexGen(coord, pname, kept))) return;
        }
        int p = params.position();
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$texGenPlane(coord, pname, params.get(p), params.get(p + 1), params.get(p + 2), params.get(p + 3));
    }

    /** {@code glTexGeni(GL_S..GL_Q, GL_TEXTURE_GEN_MODE, mode)}: the emulated texgen's mode (object or eye linear), as glTexGen sets its planes. */
    public static void glTexGeni(int coord, int pname, int param) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexGeni", coord, pname, param);
        if (DisplayLists.recording() && DisplayLists.record(() -> glTexGeni(coord, pname, param))) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$texGeni(coord, pname, param);
    }

    public static void glTexGenf(int coord, int pname, float param) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexGenf", coord, pname, param);
        glTexGeni(coord, pname, (int) param);
    }

    /** The dash pattern of GL_LINE_STIPPLE: lines are cut into its dashes as they are drawn (LineStrip); the core-profile context does not know it. */
    public static void glLineStipple(int factor, short pattern) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glLineStipple", factor, pattern);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glLineStipple(factor, pattern))) return;
        RenderContext.setLineStipple(factor, pattern);
    }

    public static void glTexEnv(int target, int pname, FloatBuffer params) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexEnv", target, pname, params);
        org.kylebeep.legacyconnector.v1_7_10.client.ConstantMix.set(target, pname, params);
    }

    public static void glTexEnv(int target, int pname, java.nio.IntBuffer params) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexEnv", target, pname, params);
        if (params == null || !params.hasRemaining()) return;
        if (pname == GL_TEXTURE_ENV_COLOR) org.kylebeep.legacyconnector.v1_7_10.client.ConstantMix.set(target, pname, FloatBuffer.wrap(floats(params, true)));
        else org.kylebeep.legacyconnector.v1_7_10.client.ConstantMix.set(target, pname, params.get(params.position()));
    }

    // Lighting state: no fixed-function lighting exists, but a mod's own shader program reads it (gl_LightSource, gl_FrontMaterial).
    private static float[] floats(FloatBuffer b) {
        float[] a = new float[Math.min(4, b.remaining())];
        for (int i = 0; i < a.length; i++) a[i] = b.get(b.position() + i);
        return a;
    }

    private static float[] floats(java.nio.IntBuffer b, boolean color) {
        float[] a = new float[Math.min(4, b.remaining())];
        for (int i = 0; i < a.length; i++) {
            int v = b.get(b.position() + i);
            a[i] = color ? Math.max(-1f, v / 2147483647f) : v; // glLight/glMaterial integer colours map [-2^31, 2^31-1] to [-1, 1]
        }
        return a;
    }

    private static boolean colorName(int pname) {
        return pname == 0x1200 || pname == 0x1201 || pname == 0x1202 || pname == 0x1600 || pname == 0x1602 || pname == 0x0B53;
    }

    /** The values a call was made with, for a list being compiled: GL read the buffer at the call, the mod fills it again for the next one. */
    private static FloatBuffer mcc$copy(FloatBuffer params) {
        if (params == null) return null;
        FloatBuffer copy = FloatBuffer.allocate(params.remaining());
        copy.put(params.duplicate()).flip();
        return copy;
    }

    public static void glLight(int light, int pname, FloatBuffer params) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glLight", light, pname, params);
        if (DisplayLists.recording()) {
            FloatBuffer kept = mcc$copy(params);
            if (DisplayLists.record(() -> {
                RenderContext.mcc$changesUncompared();
                glLight(light, pname, kept);
            })) return;
        }
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glLight(light, pname, floats(params));
    }

    public static void glLight(int light, int pname, java.nio.IntBuffer params) {
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glLight(light, pname, floats(params, colorName(pname)));
    }

    /** Reads a light back (positions and directions in eye space, as GL keeps them) from the buffer's position on, which stays. */
    public static void glGetLight(int light, int pname, FloatBuffer params) {
        float[] value = org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.current().light(light, pname);
        for (int i = 0; i < value.length; i++) params.put(params.position() + i, value[i]);
    }

    public static void glLightf(int light, int pname, float v) {
        if (DisplayLists.recording() && DisplayLists.record(() -> {
            RenderContext.mcc$changesUncompared();
            glLightf(light, pname, v);
        })) return;
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glLight(light, pname, new float[] {v});
    }

    public static void glLighti(int light, int pname, int v) {
        if (DisplayLists.recording() && DisplayLists.record(() -> {
            RenderContext.mcc$changesUncompared();
            glLighti(light, pname, v);
        })) return;
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glLight(light, pname, new float[] {v});
    }

    public static void glMaterial(int face, int pname, FloatBuffer params) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glMaterial", face, pname, params);
        if (DisplayLists.recording()) {
            FloatBuffer kept = mcc$copy(params);
            if (DisplayLists.record(() -> {
                RenderContext.mcc$changesUncompared();
                glMaterial(face, pname, kept);
            })) return;
        }
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glMaterial(pname, floats(params));
    }

    public static void glMaterial(int face, int pname, java.nio.IntBuffer params) {
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glMaterial(pname, floats(params, colorName(pname)));
    }

    /** The material a mod's own shader reads follows the current colour while GL_COLOR_MATERIAL is on; everything else is lit with the vertices' colour anyway. */
    public static void glColorMaterial(int face, int mode) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColorMaterial", face, mode);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glColorMaterial(face, mode))) return;
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glColorMaterial(face, mode);
    }

    public static void glMaterialf(int face, int pname, float v) {
        if (DisplayLists.recording() && DisplayLists.record(() -> {
            RenderContext.mcc$changesUncompared();
            glMaterialf(face, pname, v);
        })) return;
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glMaterial(pname, new float[] {v});
    }

    public static void glMateriali(int face, int pname, int v) {
        if (DisplayLists.recording() && DisplayLists.record(() -> {
            RenderContext.mcc$changesUncompared();
            glMateriali(face, pname, v);
        })) return;
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glMaterial(pname, new float[] {v});
    }

    /** The fog colour: kept for the sky pass's fogged draws (see LegacyFog); other parameters have no modern counterpart. */
    public static void glFog(int pname, FloatBuffer params) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glFog", pname, params);
        if (DisplayLists.recording()) {
            FloatBuffer kept = mcc$copy(params);
            if (DisplayLists.record(() -> {
                RenderContext.mcc$changesUncompared();
                glFog(pname, kept);
            })) return;
        }
        if (pname == org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.GL_FOG_COLOR) {
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.color(pname, params);
            return;
        }
        if (params != null && params.hasRemaining()) glFogf(pname, params.get(params.position()));
    }

    /** Fog start, end, density and mode: applied to the frame's fog when set by a legacy fog event handler (see LegacyFog). */
    public static void glFogf(int pname, float param) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glFogf", pname, param);
        if (DisplayLists.recording() && DisplayLists.record(() -> {
            RenderContext.mcc$changesUncompared();
            glFogf(pname, param);
        })) return;
        if (pname == 0x8450) RenderContext.mcc$fogSource((int) param); // GL_FOG_COORDINATE_SOURCE
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.fog(pname, param);
    }

    public static void glFogi(int pname, int param) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glFogi", pname, param);
        if (DisplayLists.recording() && DisplayLists.record(() -> {
            RenderContext.mcc$changesUncompared();
            glFogi(pname, param);
        })) return;
        if (pname == 0x8450) RenderContext.mcc$fogSource((int) param); // GL_FOG_COORDINATE_SOURCE
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.fog(pname, param);
    }

    public static void glLoadMatrix(FloatBuffer m) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glLoadMatrix", m);
        if (m == null || m.remaining() < 16) return;
        org.joml.Matrix4f matrix = org.kylebeep.legacyconnector.core.glsl.MatrixBuffers.read(m);
        if (DisplayLists.recording() && DisplayLists.record(() -> RenderContext.loadModelViewMatrix(matrix))) return;
        RenderContext.loadModelViewMatrix(matrix);
    }

    public static void glLoadMatrix(java.nio.DoubleBuffer m) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glLoadMatrix", m);
        if (m == null || m.remaining() < 16) return;
        org.joml.Matrix4f matrix = org.kylebeep.legacyconnector.core.glsl.MatrixBuffers.read(m);
        if (DisplayLists.recording() && DisplayLists.record(() -> RenderContext.loadModelViewMatrix(matrix))) return;
        RenderContext.loadModelViewMatrix(matrix);
    }

    public static void glOrtho(double left, double right, double bottom, double top, double zNear, double zFar) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glOrtho", left, right, bottom, top, zNear, zFar);
        mcc$multMatrix(new org.joml.Matrix4f().setOrtho((float) left, (float) right, (float) bottom, (float) top, (float) zNear, (float) zFar));
    }

    public static void glFrustum(double left, double right, double bottom, double top, double zNear, double zFar) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glFrustum", left, right, bottom, top, zNear, zFar);
        mcc$multMatrix(new org.joml.Matrix4f().setFrustum((float) left, (float) right, (float) bottom, (float) top, (float) zNear, (float) zFar));
    }

    /**
     * Kept as emulated state, not sent to GL: the layer draws GL_POINTS as squares this many window pixels wide (core-profile points
     * have no fixed-function size path the modern shaders use).
     */
    public static void glPointSize(float size) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glPointSize", size);
        if (DisplayLists.recording() && DisplayLists.record(() -> glPointSize(size))) return;
        RenderContext.setPointSize(size);
    }

    public static void glClipPlane(int plane, java.nio.DoubleBuffer equation) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glClipPlane", plane, equation);
        if (equation == null || equation.remaining() < 4 || plane < 0x3000 || plane > 0x3005) return;
        int p = equation.position();
        double a = equation.get(p), b = equation.get(p + 1), c = equation.get(p + 2), d = equation.get(p + 3);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> RenderContext.mcc$clipPlane(plane - 0x3000, a, b, c, d))) return;
        RenderContext.mcc$clipPlane(plane - 0x3000, a, b, c, d);
    }

    /** Copies the framebuffer into the texture the mod bound (bindings live in the render context, not in GL: see RenderContext.bindCurrentTextureToGl). */
    public static void glCopyTexSubImage2D(int target, int level, int xoffset, int yoffset, int x, int y, int width, int height) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glCopyTexSubImage2D", target, level, xoffset, yoffset, x, y, width, height);
        if (DisplayLists.recording() && DisplayLists.record(() -> glCopyTexSubImage2D(target, level, xoffset, yoffset, x, y, width, height))) return;
        if (!RenderSystem.isOnRenderThread()) return;
        // a copy reads what was drawn: draw the batched geometry first (the guard does it too; the texture bind below must not hide it)
        RenderContext.mcc$beforeTargetChange();
        if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D) RenderContext.bindCurrentTextureToGl();
        GL11Guard.glCopyTexSubImage2D(target, level, xoffset, yoffset, x, y, width, height);
    }

    /**
     * Texture parameters (the filter of a panorama's blur texture) go to the texture the mod bound, not to whatever GL has bound.
     * The modern renderer resets a texture's filter to nearest whenever it draws with it (TextureStateShard), so a mod texture
     * remembers a linear magnification filter the legacy code asked for and keeps it through those resets.
     */
    public static void glTexParameteri(int target, int pname, int legacyParam) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexParameteri", target, pname, legacyParam);
        if (DisplayLists.recording() && DisplayLists.record(() -> glTexParameteri(target, pname, legacyParam))) return;
        if (!RenderSystem.isOnRenderThread()) {
            if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D) org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.recordBound(real -> rawTexParameteri(target, pname, legacyParam));
            return;
        }
        if (!coreTexParameter(pname)) return;
        if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D && mcc$gameTextureOnUnit()) return;
        int param = coreTexParameterValue(pname, legacyParam);
        if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D) {
            var tex = RenderContext.bindCurrentTextureToGl();
            mcc$beforeTexParameter(target, pname, param);
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyTextureFilters.record(tex, pname, param);
            if (pname == org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER && tex instanceof legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture.Modern m) {
                m.mcc$linear = param == org.lwjgl.opengl.GL11.GL_LINEAR;
            }
        }
        GL11Guard.glTexParameteri(target, pname, param);
    }

    public static void glTexParameterf(int target, int pname, float param) {
        if (pname == org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER || pname == org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER) {
            glTexParameteri(target, pname, (int) param); // the same call to GL; that one remembers the filter, which a draw resets
            return;
        }
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexParameterf", target, pname, param);
        if (DisplayLists.recording() && DisplayLists.record(() -> glTexParameterf(target, pname, param))) return;
        if (!RenderSystem.isOnRenderThread()) {
            if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D) org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.recordBound(real -> rawTexParameterf(target, pname, param));
            return;
        }
        if (!coreTexParameter(pname)) return;
        if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D && mcc$gameTextureOnUnit()) return;
        if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D) {
            RenderContext.bindCurrentTextureToGl();
            if (mcc$askTexParameter() && org.lwjgl.opengl.GL11.glGetTexParameterf(target, pname) != param) {
                RenderContext.mcc$beforeTargetChange();
                RenderContext.bindCurrentTextureToGl(); // drawing the batch bound other textures
            }
        }
        rawTexParameterf(target, pname, param);
    }

    /**
     * Legacy draws are batched and drawn later, while a texture parameter applies to the texture object at once: the geometry drawn before
     * a change (wrap mode, filter) is drawn first, under the value it was drawn with. Otherwise every quad of the batch took the last value
     * (a texture drawn clamped and then repeated drew repeated everywhere). Only on a real change: mods set the same filter every frame.
     */
    private static void mcc$beforeTexParameter(int target, int pname, int param) {
        if (!mcc$askTexParameter() || org.lwjgl.opengl.GL11.glGetTexParameteri(target, pname) == param) return;
        RenderContext.mcc$beforeTargetChange();
        RenderContext.bindCurrentTextureToGl(); // drawing the batch bound other textures: the parameter is the legacy texture's
    }

    /**
     * Whether the active unit is another than the main one and holds no texture of a mod: the game's lightmap, whose filter the game sets itself. The real GL
     * unit stays 0, so a parameter meant for the lightmap (enableLightmap's linear filter) would change the texture bound there, the block atlas for one.
     */
    private static boolean mcc$gameTextureOnUnit() {
        return !RenderContext.onDefaultTextureUnit() && RenderContext.unitTexture(RenderContext.activeUnit()) == 0;
    }

    /** Whether the parameter in force matters: only a batch waiting to be drawn has to come before the change, and the query can wait for the driver. */
    private static boolean mcc$askTexParameter() {
        if (RenderContext.mcc$nothingBatched()) return false;
        if (DrawStats.ON) DrawStats.queried("a texture parameter before a change", 1);
        return true;
    }

    /** A texture parameter for the texture bound in GL now (a deferred call replayed into its texture, see PendingTextures). */
    private static void rawTexParameteri(int target, int pname, int legacyParam) {
        if (coreTexParameter(pname)) GL11Guard.glTexParameteri(target, pname, coreTexParameterValue(pname, legacyParam));
    }

    private static void rawTexParameterf(int target, int pname, float param) {
        if (!coreTexParameter(pname)) return;
        if (isWrapParameter(pname) && param == GL_CLAMP_LEGACY) GL11Guard.glTexParameteri(target, pname, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        else GL11Guard.glTexParameterf(target, pname, param);
    }

    /**
     * Texture names: on a loader thread (no GL context; mods' init had one in 1.12) a pending handle the render thread turns into a
     * texture on first use (PendingTextures); a pending handle that is deleted is dropped with what was recorded for it.
     */
    public static int glGenTextures() {
        return RenderSystem.isOnRenderThread() ? org.kylebeep.legacyconnector.v1_7_10.client.TextureNames.next() : org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.generate();
    }

    public static void glGenTextures(java.nio.IntBuffer textures) {
        if (RenderSystem.isOnRenderThread()) {
            org.kylebeep.legacyconnector.v1_7_10.client.TextureNames.fill(textures);
            return;
        }
        for (int i = textures.position(); i < textures.limit(); i++) textures.put(i, org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.generate());
    }

    public static void glDeleteTextures(int texture) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.isPending(texture)) {
            org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.delete(texture);
            return;
        }
        if (RenderSystem.isOnRenderThread()) org.kylebeep.legacyconnector.v1_7_10.client.TextureNames.delete(texture);
    }

    public static void glDeleteTextures(java.nio.IntBuffer textures) {
        for (int i = textures.position(); i < textures.limit(); i++) glDeleteTextures(textures.get(i));
    }

    /** GL_CLAMP (0x2900): a wrap mode the core profile removed (GL_INVALID_ENUM there); GL_CLAMP_TO_EDGE is what it looks like without a border. */
    private static final int GL_CLAMP_LEGACY = 0x2900;

    private static boolean isWrapParameter(int pname) {
        return pname == org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S || pname == org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T
            || pname == org.lwjgl.opengl.GL12.GL_TEXTURE_WRAP_R;
    }

    /** Legacy texture parameters the core profile no longer has (each one a GL_INVALID_ENUM per call): GL_GENERATE_MIPMAP, GL_DEPTH_TEXTURE_MODE, GL_TEXTURE_PRIORITY. */
    private static boolean coreTexParameter(int pname) {
        return pname != 0x8191 && pname != 0x884B && pname != 0x8066;
    }

    private static int coreTexParameterValue(int pname, int param) {
        return isWrapParameter(pname) && param == GL_CLAMP_LEGACY ? org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE : param;
    }

    /**
     * glHint: only the targets the core profile still has reach GL. The fixed-function hints (GL_PERSPECTIVE_CORRECTION_HINT, GL_POINT_SMOOTH_HINT,
     * GL_FOG_HINT, GL_GENERATE_MIPMAP_HINT) are GL_INVALID_ENUM there, and renderers that set one every frame flood the GL debug log.
     */
    public static void glHint(int target, int mode) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glHint", target, mode);
        if (DisplayLists.recording() && DisplayLists.record(() -> glHint(target, mode))) return;
        switch (target) {
            case 0x0C52, 0x0C53, 0x84EF, 0x8B8B -> GL11Guard.glHint(target, mode); // line/polygon smooth, texture compression, derivative
            default -> { }
        }
    }

    public static void glCopyTexImage2D(int target, int level, int internalFormat, int x, int y, int width, int height, int border) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glCopyTexImage2D", target, level, internalFormat, x, y, width, height, border);
        if (DisplayLists.recording() && DisplayLists.record(() -> glCopyTexImage2D(target, level, internalFormat, x, y, width, height, border))) return;
        if (!RenderSystem.isOnRenderThread()) return;
        // a copy reads what was drawn: draw the batched geometry first (the guard does it too; the texture bind below must not hide it)
        RenderContext.mcc$beforeTargetChange();
        if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D) RenderContext.bindCurrentTextureToGl();
        GL11Guard.glCopyTexImage2D(target, level, internalFormat, x, y, width, height, border);
    }

    /** Binds a GL texture the mod created itself, and makes the emulated renderer draw with it. */
    public static void glBindTexture(int target, int texture) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glBindTexture", target, texture);
        if (DisplayLists.recording() && DisplayLists.recordBind(null, false, () -> glBindTexture(target, texture))) return;
        if (!RenderSystem.isOnRenderThread()) {
            // a loader thread (mods' init ran with the GL context in 1.12): calls that follow target this texture (PendingTextures)
            if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D) {
                org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.noteBind(texture);
                // the id getTexture(path) gave out on this thread: the texture a size query that follows asks about (chunk threads keep their own bind)
                if (!RenderContext.capturing()) legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.mcc$bindHandle(texture);
            }
            return;
        }
        if (target == org.lwjgl.opengl.GL11.GL_TEXTURE_2D) {
            // an animated tile that binds its sheet with raw GL (its id came from getTexture(path)): Animations147 learns the sheet from the path
            legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.mcc$noteBinding(texture);
            // a bind on another unit (the lightmap's) is not the texture legacy geometry draws with; the modern renderer binds
            // its own lightmap. A legacy program's samplers read it there: its draw binds it (LegacyProgramShader)
            if (!RenderContext.onDefaultTextureUnit()) {
                int unitTex = texture == 0 ? 0 : legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.mcc$resolve(texture);
                RenderContext.noteUnitTexture(unitTex);
                // bound for real too (on the unit GL has active), so uploads that follow (glTexImage2D) reach this texture, as on unit 0
                if (unitTex != 0) GlStateManager._bindTexture(unitTex);
                return;
            }
            int tex =legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.mcc$resolve(texture);
            // the block or item sheet of 1.4.7 by its id: its quads are tiles of the sheet, not places in the atlas (the liquid in Thaumcraft's crucible)
            if (legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.mcc$bindSheet(tex)) {
                if (tex < 0x40000000) {
                    GlStateManager._bindTexture(tex);
                    RenderContext.mcc$boundById(tex);
                }
                return;
            }
            // an id RenderEngine.getTexture(path) returned for a texture the game had not loaded yet: bind it by its location
            var named = legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.mcc$handleLocation(tex);
            if (named != null) {
                legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.bindTexture(named);
                legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.mcc$bindReal(named);
                return;
            }
            GlStateManager._bindTexture(tex);
            if (tex != 0) RenderContext.bindRawTexture(tex);
            else RenderContext.mcc$boundById(0);
        } else {
            GL11Guard.glBindTexture(target, texture);
        }
    }

    // ------------------------------------------------------------------ matrix stack

    public static void glPushMatrix() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glPushMatrix");
        if (DisplayLists.recording() && DisplayLists.record(() -> glPushMatrix())) return;
        RenderContext.push();
    }

    public static void glPopMatrix() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glPopMatrix");
        if (DisplayLists.recording() && DisplayLists.record(() -> glPopMatrix())) return;
        RenderContext.pop();
    }

    public static void glTranslatef(float x, float y, float z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTranslatef", x, y, z);
        if (DisplayLists.recording() && DisplayLists.record(() -> glTranslatef(x, y, z))) return;
        RenderContext.translate(x, y, z);
    }

    public static void glTranslated(double x, double y, double z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTranslated", x, y, z);
        if (DisplayLists.recording() && DisplayLists.record(() -> glTranslated(x, y, z))) return;
        RenderContext.translate(x, y, z);
    }

    public static void glRotatef(float angle, float x, float y, float z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glRotatef", angle, x, y, z);
        if (DisplayLists.recording() && DisplayLists.record(() -> glRotatef(angle, x, y, z))) return;
        RenderContext.rotate(angle, x, y, z);
    }

    public static void glRotated(double angle, double x, double y, double z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glRotated", angle, x, y, z);
        if (DisplayLists.recording() && DisplayLists.record(() -> glRotated(angle, x, y, z))) return;
        RenderContext.rotate((float) angle, (float) x, (float) y, (float) z);
    }

    public static void glScalef(float x, float y, float z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glScalef", x, y, z);
        if (DisplayLists.recording() && DisplayLists.record(() -> glScalef(x, y, z))) return;
        RenderContext.scale(x, y, z);
    }

    public static void glScaled(double x, double y, double z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glScaled", x, y, z);
        if (DisplayLists.recording() && DisplayLists.record(() -> glScaled(x, y, z))) return;
        RenderContext.scale((float) x, (float) y, (float) z);
    }

    public static void glLoadIdentity() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glLoadIdentity");
        if (DisplayLists.recording() && DisplayLists.record(() -> glLoadIdentity())) return;
        RenderContext.loadIdentity();
    }

    public static void glMatrixMode(int mode) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glMatrixMode", mode);
        if (DisplayLists.recording() && DisplayLists.record(() -> glMatrixMode(mode))) return;
        RenderContext.matrixMode(mode);
    }

    /** Multiplies the emulated model-view matrix by a column-major 4x4 matrix (the buffer's next 16 values). */
    public static void glMultMatrix(FloatBuffer m) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glMultMatrix", m);
        if (m == null || m.remaining() < 16) return;
        org.joml.Matrix4f matrix = org.kylebeep.legacyconnector.core.glsl.MatrixBuffers.read(m);
        mcc$multMatrix(matrix);
    }

    public static void glMultMatrix(java.nio.DoubleBuffer m) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glMultMatrix", m);
        if (m == null || m.remaining() < 16) return;
        org.joml.Matrix4f matrix = org.kylebeep.legacyconnector.core.glsl.MatrixBuffers.read(m);
        mcc$multMatrix(matrix);
    }

    private static void mcc$multMatrix(org.joml.Matrix4f matrix) {
        if (DisplayLists.recording() && DisplayLists.record(() -> mcc$multMatrix(matrix))) return;
        if (RenderContext.multMatrix(matrix)) return; // the texture or projection matrix
        var pose = RenderContext.pose();
        if (pose == null) return;
        var last = pose.last();
        last.pose().mul(matrix);
        org.joml.Matrix3f normal = new org.joml.Matrix3f(matrix);
        if (Math.abs(normal.determinant()) > 1.0E-12F) last.normal().mul(normal.invert().transpose());
    }

    // ------------------------------------------------------------------ color

    /**
     * The current colour; between glBegin and glEnd it is also the following vertices' own colour, as in GL (the colour
     * array of a glDrawElements: CustomOreGen's wireframes took the last vertex's colour for a whole batch and came out banded).
     */
    private static void mcc$color(float r, float g, float b, float a) {
        var immediate = RenderContext.immediate();
        if (immediate.isDrawing()) immediate.keepColors(); // glVertex took the colour current then, not the one of glEnd
        // what is batched was drawn with the material of the colour before
        else if (org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.current().colorMaterial())
            org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.stateAboutToChange();
        RenderContext.color(r, g, b, a);
        if (immediate.isDrawing()) immediate.color(r, g, b, a);
    }

    public static void glColor4f(float r, float g, float b, float a) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColor4f", r, g, b, a);
        if (DisplayLists.recording() && DisplayLists.record(() -> glColor4f(r, g, b, a))) return;
        mcc$color(r, g, b, a);
    }

    public static void glColor3f(float r, float g, float b) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColor3f", r, g, b);
        if (DisplayLists.recording() && DisplayLists.record(() -> glColor3f(r, g, b))) return;
        mcc$color(r, g, b, 1.0F);
    }

    public static void glColor4d(double r, double g, double b, double a) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColor4d", r, g, b, a);
        if (DisplayLists.recording() && DisplayLists.record(() -> glColor4d(r, g, b, a))) return;
        mcc$color((float) r, (float) g, (float) b, (float) a);
    }

    public static void glColor3d(double r, double g, double b) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColor3d", r, g, b);
        if (DisplayLists.recording() && DisplayLists.record(() -> glColor3d(r, g, b))) return;
        mcc$color((float) r, (float) g, (float) b, 1.0F);
    }

    public static void glColor4ub(byte r, byte g, byte b, byte a) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColor4ub", r, g, b, a);
        if (DisplayLists.recording() && DisplayLists.record(() -> glColor4ub(r, g, b, a))) return;
        mcc$color((r & 255) / 255F, (g & 255) / 255F, (b & 255) / 255F, (a & 255) / 255F);
    }

    public static void glColor3ub(byte r, byte g, byte b) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColor3ub", r, g, b);
        if (DisplayLists.recording() && DisplayLists.record(() -> glColor3ub(r, g, b))) return;
        mcc$color((r & 255) / 255F, (g & 255) / 255F, (b & 255) / 255F, 1.0F);
    }

    // ------------------------------------------------------------------ capabilities

    public static void glEnable(int cap) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glEnable", cap);
        if (!RenderSystem.isOnRenderThread()) return; // a block renderer running on a chunk-building thread: nothing to draw into
        if (DisplayLists.recording() && DisplayLists.record(() -> glEnable(cap))) return;
        if (cap == GL_STENCIL_TEST) RenderContext.beforeClear();
        mcc$track(cap, true);
        if (DrawStats.ON) DrawStats.capability(cap, true);
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeGlChange(cap);
        switch (cap) {
            case GL_BLEND -> RenderSystem.enableBlend();
            case GL_DEPTH_TEST -> RenderSystem.enableDepthTest();
            case GL_CULL_FACE -> RenderSystem.enableCull();
            case GL_SCISSOR_TEST -> GlStateManager._enableScissorTest();
            case GL_STENCIL_TEST -> org.lwjgl.opengl.GL11.glEnable(cap);
            case GL_POLYGON_OFFSET_FILL -> RenderSystem.enablePolygonOffset();
            case GL_COLOR_LOGIC_OP -> RenderSystem.enableColorLogicOp();
            default -> {
                // GL_LIGHTING, GL_ALPHA_TEST, GL_TEXTURE_2D, GL_RESCALE_NORMAL, GL_COLOR_MATERIAL, GL_FOG, light sources:
                // fixed-function state with no core-profile equivalent; modern shaders handle these.
            }
        }
    }

    private static void mcc$track(int cap, boolean on) {
        switch (cap) {
            case 3553 -> org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setUnitTexture2d(on); // GL_TEXTURE_2D of the active unit
            case 3042 -> org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setBlend(on); // GL_BLEND
            case 3008 -> RenderContext.setAlphaTest(on); // GL_ALPHA_TEST
            case 2929 -> org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setDepthTest(on); // GL_DEPTH_TEST
            case 2884 -> org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setCull(on); // GL_CULL_FACE
            case 2896 -> org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setLighting(on); // GL_LIGHTING
            case 2912 -> org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setFog(on); // GL_FOG
            case 32826 -> RenderContext.setRescaleNormal(on); // GL_RESCALE_NORMAL
            case 2977 -> RenderContext.setNormalizeNormals(on); // GL_NORMALIZE
            case 2852 -> RenderContext.setLineStipple(on); // GL_LINE_STIPPLE
            case 3058 -> RenderContext.setLogic(on); // GL_COLOR_LOGIC_OP
            case 0x8458 -> RenderContext.mcc$colorSum(on); // GL_COLOR_SUM
            case 2903 -> org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glColorMaterial(on); // GL_COLOR_MATERIAL
            case GL_POLYGON_STIPPLE -> RenderContext.mcc$polygonStipple(on);
            case 0x0C60, 0x0C61, 0x0C62, 0x0C63 -> org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$texGenEnable(cap - 0x0C60, on); // GL_TEXTURE_GEN_S..Q
            case 0x3000, 0x3001, 0x3002, 0x3003, 0x3004, 0x3005 -> RenderContext.mcc$clipEnable(cap - 0x3000, on); // GL_CLIP_PLANE0..5
            default -> {
                if (Evaluators.owns(cap)) Evaluators.enable(cap, on);
            }
        }
    }

    public static void glDisable(int cap) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glDisable", cap);
        if (!RenderSystem.isOnRenderThread()) return; // a block renderer running on a chunk-building thread: nothing to draw into
        if (DisplayLists.recording() && DisplayLists.record(() -> glDisable(cap))) return;
        if (cap == GL_STENCIL_TEST) RenderContext.beforeClear();
        mcc$track(cap, false);
        if (DrawStats.ON) DrawStats.capability(cap, false);
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeDisable(cap);
        switch (cap) {
            case GL_BLEND -> RenderSystem.disableBlend();
            case GL_DEPTH_TEST -> RenderSystem.disableDepthTest();
            case GL_CULL_FACE -> RenderSystem.disableCull();
            case GL_SCISSOR_TEST -> GlStateManager._disableScissorTest();
            case GL_STENCIL_TEST -> org.lwjgl.opengl.GL11.glDisable(cap);
            case GL_POLYGON_OFFSET_FILL -> RenderSystem.disablePolygonOffset();
            case GL_COLOR_LOGIC_OP -> RenderSystem.disableColorLogicOp();
            default -> {
            }
        }
    }

    /** Flush queued legacy GUI geometry before changing the stencil state it was drawn under. */
    private static void beforeStencil() {
        RenderContext.beforeClear();
        RenderContext.mcc$beforeGlChange(GL_STENCIL_TEST);
    }

    public static void glStencilFunc(int func, int ref, int mask) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glStencilFunc", func, ref, mask);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glStencilFunc(func, ref, mask))) return;
        beforeStencil();
        RenderContext.mcc$stencilFunc(func, ref, mask);
    }

    public static void glStencilMask(int mask) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glStencilMask", mask);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glStencilMask(mask))) return;
        beforeStencil();
        GlStateManager._stencilMask(mask);
        org.lwjgl.opengl.GL11.glStencilMask(mask);
    }

    public static void glStencilOp(int fail, int depthFail, int depthPass) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glStencilOp", fail, depthFail, depthPass);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glStencilOp(fail, depthFail, depthPass))) return;
        beforeStencil();
        if (validStencilOp(fail) && validStencilOp(depthFail) && validStencilOp(depthPass))
            GlStateManager._stencilOp(fail, depthFail, depthPass);
        org.lwjgl.opengl.GL11.glStencilOp(fail, depthFail, depthPass);
    }

    private static boolean validStencilOp(int op) {
        return op == GL_ZERO || op == GL_KEEP || op == GL_REPLACE || op == GL_INCR || op == GL_DECR
                || op == GL_INVERT || op == org.lwjgl.opengl.GL14.GL_INCR_WRAP || op == org.lwjgl.opengl.GL14.GL_DECR_WRAP;
    }

    public static void glClearStencil(int value) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glClearStencil", value);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glClearStencil(value))) return;
        beforeStencil();
        org.lwjgl.opengl.GL11.glClearStencil(value);
    }

    public static void glBlendFunc(int src, int dst) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glBlendFunc", src, dst);
        if (!RenderSystem.isOnRenderThread()) return; // a block renderer running on a chunk-building thread: nothing to draw into
        if (DisplayLists.recording() && DisplayLists.record(() -> glBlendFunc(src, dst))) return;
        // emulated state first: a screen flushes what it batched under the previous function, which puts that one back
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setBlendFunc(src, dst);
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeGlChange(0x0BE1); // GL_BLEND_SRC
        // packed separate factors (glBlendFuncSeparate, a pushed attribute restored) set both functions
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.applyBlend(src, dst);
    }

    public static void glDepthMask(boolean flag) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glDepthMask", flag);
        if (!RenderSystem.isOnRenderThread()) return; // a block renderer running on a chunk-building thread: nothing to draw into
        if (DisplayLists.recording() && DisplayLists.record(() -> glDepthMask(flag))) return;
        RenderContext.setDepthWrite(flag);
        if (DrawStats.ON) DrawStats.depthMask(flag);
        RenderContext.mcc$beforeDepthMask(flag);
        RenderSystem.depthMask(flag);
    }

    public static void glDepthFunc(int func) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glDepthFunc", func);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glDepthFunc(func))) return;
        RenderContext.setDepthFunc(func);
        RenderContext.mcc$beforeGlChange(0x0B74); // GL_DEPTH_FUNC
        RenderSystem.depthFunc(func);
    }

    public static void glColorMask(boolean r, boolean g, boolean b, boolean a) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColorMask", r, g, b, a);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glColorMask(r, g, b, a))) return;
        RenderContext.setColorWrite(r, g, b, a);
        if (DrawStats.ON) DrawStats.colorMask(r, g, b, a);
        RenderContext.mcc$beforeColorMask(r, g, b, a);
        RenderSystem.colorMask(r, g, b, a);
    }

    public static void glClear(int mask) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glClear", mask);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glClear(mask))) return;
        // what was batched (a screen's or the world's) was drawn before the clear, into the buffer bound now
        RenderContext.mcc$beforeTargetChange();
        org.kylebeep.legacyconnector.client.WorldLastDepth.using();
        org.lwjgl.opengl.GL11.glClear(mask);
    }

    public static void glAlphaFunc(int func, float ref) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glAlphaFunc", func, ref);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glAlphaFunc(func, ref))) return;
        if (func < 512 || func > 519) return;
        RenderContext.setAlphaFunc(func, ref); // drawn by LegacyFixedFunction where the modern shader cuts elsewhere
    }

    public static void glShadeModel(int mode) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glShadeModel", mode);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glShadeModel(mode))) return;
        RenderContext.setShadeModel(mode); // GL_FLAT: applied as legacy geometry is emitted
    }

    public static void glNormal3f(float x, float y, float z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glNormal3f", x, y, z);
        if (DisplayLists.recording() && DisplayLists.record(() -> glNormal3f(x, y, z))) return;
        RenderContext.immediate().normal(x, y, z);
        RenderContext.currentNormal(x, y, z);
    }

    public static void glLightModel(int pname, FloatBuffer params) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glLightModel", pname, params);
        if (DisplayLists.recording()) {
            FloatBuffer kept = mcc$copy(params);
            if (DisplayLists.record(() -> {
                RenderContext.mcc$changesUncompared();
                glLightModel(pname, kept);
            })) return;
        }
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glLightModel(pname, floats(params));
    }

    public static void glLightModel(int pname, java.nio.IntBuffer params) {
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glLightModel(pname, floats(params, colorName(pname)));
    }

    public static void glLightModelf(int pname, float v) {
        if (DisplayLists.recording() && DisplayLists.record(() -> {
            RenderContext.mcc$changesUncompared();
            glLightModelf(pname, v);
        })) return;
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glLightModel(pname, new float[] {v});
    }

    public static void glLightModeli(int pname, int v) {
        if (DisplayLists.recording() && DisplayLists.record(() -> {
            RenderContext.mcc$changesUncompared();
            glLightModeli(pname, v);
        })) return;
        org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glLightModel(pname, new float[] {v});
    }

    /** Saves the emulated state (blending, depth, enables, colour) that the legacy code changes until glPopAttrib. */
    public static void glPushAttrib(int mask) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glPushAttrib", mask);
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> glPushAttrib(mask))) return;
        RenderContext.pushAttrib(mask);
    }

    public static void glPopAttrib() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glPopAttrib");
        if (!RenderSystem.isOnRenderThread()) return;
        if (DisplayLists.recording() && DisplayLists.record(GL11::glPopAttrib)) return;
        RenderContext.popAttrib();
    }

    public static void glCallList(int list) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glCallList", list);
        if (DisplayLists.recording() && DisplayLists.record(() -> glCallList(list))) return;
        DisplayLists.call(list);
    }

    private static int mcc$listBase;

    /** Legacy geometry is drawn in batches later, so the real polygon mode would not apply to it: it is emulated. */
    public static void glPolygonMode(int face, int mode) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glPolygonMode", face, mode);
        if (DisplayLists.recording() && DisplayLists.record(() -> glPolygonMode(face, mode))) return;
        RenderContext.mcc$polygonMode(face, mode);
    }

    /** Offset added to every id {@code glCallLists} calls. */
    public static void glListBase(int base) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glListBase", base);
        if (DisplayLists.recording() && DisplayLists.record(() -> glListBase(base))) return;
        mcc$listBase = base;
    }

    // Several emulated display lists at once (CustomOreGen's wireframes): the real call knows nothing of the emulated ids.
    public static void glCallLists(java.nio.IntBuffer lists) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glCallLists", lists);
        for (int i = lists.position(); i < lists.limit(); i++) glCallList(mcc$listBase + lists.get(i));
    }

    public static void glCallLists(java.nio.ShortBuffer lists) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glCallLists", lists);
        for (int i = lists.position(); i < lists.limit(); i++) glCallList(mcc$listBase + (lists.get(i) & 0xFFFF));
    }

    public static void glCallLists(java.nio.ByteBuffer lists) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glCallLists", lists);
        for (int i = lists.position(); i < lists.limit(); i++) glCallList(mcc$listBase + (lists.get(i) & 0xFF));
    }

    public static int glGenLists(int range) {
        return DisplayLists.generate(range);
    }

    public static void glNewList(int list, int mode) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glNewList", list, mode);
        DisplayLists.begin(list, mode);
    }

    /**
     * Whether the id names a compiled list. Traincraft's TMT models call their cached list only while this is true and drop their
     * geometry once it is compiled, so with an always-false answer every model drawn through ModelBase.render() vanished after one frame.
     */
    public static boolean glIsList(int list) {
        return DisplayLists.exists(list);
    }

    public static void glEndList() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glEndList");
        DisplayLists.end();
    }

    public static void glDeleteLists(int list, int range) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glDeleteLists", list, range);
        DisplayLists.delete(list, range);
    }

    // ------------------------------------------------------------------ immediate mode

    // glBegin/glEnd vertices are per thread: RenderContext.immediate()

    public static void glBegin(int mode) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glBegin", mode);
        if (DisplayLists.recording() && DisplayLists.record(() -> glBegin(mode))) return;
        RenderContext.immediate().begin(mode);
    }

    public static void glEnd() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glEnd");
        if (DisplayLists.recording() && DisplayLists.record(() -> glEnd())) return;
        if (RenderContext.immediate().isDrawing()) RenderContext.immediate().end();
    }

    public static void glVertex3f(float x, float y, float z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex3f", x, y, z);
        if (DisplayLists.recording() && DisplayLists.record(() -> glVertex3f(x, y, z))) return;
        RenderContext.immediate().vertex(x, y, z);
    }

    public static void glVertex3d(double x, double y, double z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex3d", x, y, z);
        if (DisplayLists.recording() && DisplayLists.record(() -> glVertex3d(x, y, z))) return;
        RenderContext.immediate().vertex(x, y, z);
    }

    public static void glVertex2f(float x, float y) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex2f", x, y);
        if (DisplayLists.recording() && DisplayLists.record(() -> glVertex2f(x, y))) return;
        RenderContext.immediate().vertex(x, y, 0);
    }

    public static void glVertex2i(int x, int y) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex2i", x, y);
        if (DisplayLists.recording() && DisplayLists.record(() -> glVertex2i(x, y))) return;
        RenderContext.immediate().vertex(x, y, 0);
    }

    // the other immediate-mode argument types (DragonAPI's lines and frames call glVertex2d): the same calls with other number types

    public static void glVertex2d(double x, double y) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex2d", x, y);
        glVertex3d(x, y, 0);
    }

    public static void glVertex2s(short x, short y) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex2s", x, y);
        glVertex3f(x, y, 0);
    }

    public static void glVertex3i(int x, int y, int z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex3i", x, y, z);
        glVertex3f(x, y, z);
    }

    public static void glVertex3s(short x, short y, short z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex3s", x, y, z);
        glVertex3f(x, y, z);
    }

    /** Homogeneous: the point at (x/w, y/w, z/w). */
    public static void glVertex4f(float x, float y, float z, float w) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex4f", x, y, z, w);
        if (w == 0.0F || w == 1.0F) glVertex3f(x, y, z);
        else glVertex3f(x / w, y / w, z / w);
    }

    public static void glVertex4d(double x, double y, double z, double w) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glVertex4d", x, y, z, w);
        if (w == 0.0 || w == 1.0) glVertex3d(x, y, z);
        else glVertex3d(x / w, y / w, z / w);
    }

    public static void glTexCoord2i(int u, int v) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord2i", u, v);
        glTexCoord2f(u, v);
    }

    public static void glTexCoord2s(short u, short v) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord2s", u, v);
        glTexCoord2f(u, v);
    }

    public static void glNormal3d(double x, double y, double z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glNormal3d", x, y, z);
        glNormal3f((float) x, (float) y, (float) z);
    }

    /** Signed bytes map -128..127 onto -1..1. */
    public static void glNormal3b(byte x, byte y, byte z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glNormal3b", x, y, z);
        glNormal3f((2 * x + 1) / 255.0F, (2 * y + 1) / 255.0F, (2 * z + 1) / 255.0F);
    }

    public static void glNormal3i(int x, int y, int z) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glNormal3i", x, y, z);
        glNormal3f((float) ((2.0 * x + 1) / 4294967295.0), (float) ((2.0 * y + 1) / 4294967295.0), (float) ((2.0 * z + 1) / 4294967295.0));
    }

    public static void glColor3b(byte r, byte g, byte b) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColor3b", r, g, b);
        glColor4f(Math.max(0, r) / 127.0F, Math.max(0, g) / 127.0F, Math.max(0, b) / 127.0F, 1.0F);
    }

    public static void glColor4b(byte r, byte g, byte b, byte a) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glColor4b", r, g, b, a);
        glColor4f(Math.max(0, r) / 127.0F, Math.max(0, g) / 127.0F, Math.max(0, b) / 127.0F, Math.max(0, a) / 127.0F);
    }

    public static void glTexCoord2f(float u, float v) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord2f", u, v);
        if (DisplayLists.recording() && DisplayLists.record(() -> glTexCoord2f(u, v))) return;
        RenderContext.immediate().uv(u, v);
    }

    public static void glTexCoord2d(double u, double v) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord2d", u, v);
        if (DisplayLists.recording() && DisplayLists.record(() -> glTexCoord2d(u, v))) return;
        RenderContext.immediate().uv(u, v);
    }

    // ------------------------------------------------------------------ fixed-function vertex arrays

    public static void glEnableClientState(int array) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.enable(array, true);
    }

    public static void glDisableClientState(int array) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.enable(array, false);
    }

    public static void glVertexPointer(int size, int type, int stride, long offset) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8074, size, type, stride, offset);
    }

    public static void glNormalPointer(int type, int stride, long offset) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8075, 3, type, stride, offset);
    }

    public static void glTexCoordPointer(int size, int type, int stride, long offset) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8078, size, type, stride, offset);
    }

    public static void glColorPointer(int size, int type, int stride, long offset) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8076, size, type, stride, offset);
    }

    public static void glVertexPointer(int size, int stride, FloatBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8074, size, 0x1406, stride, data);
    }

    public static void glNormalPointer(int stride, FloatBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8075, 3, 0x1406, stride, data);
    }

    public static void glTexCoordPointer(int size, int stride, FloatBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8078, size, 0x1406, stride, data);
    }

    public static void glColorPointer(int size, boolean unsigned, int stride, java.nio.ByteBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8076, size, unsigned ? 0x1401 : 0x1400, stride, data);
    }

    public static void glColorPointer(int size, int type, int stride, java.nio.ByteBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8076, size, type, stride, data);
    }

    public static void glColorPointer(int size, int stride, FloatBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8076, size, 0x1406, stride, data);
    }

    // The other pointers into client memory of LWJGL 2: the buffer's element type names the GL type (the same constants its own methods pass).
    public static void glVertexPointer(int size, int stride, java.nio.DoubleBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8074, size, 0x140A, stride, data);
    }

    public static void glVertexPointer(int size, int stride, java.nio.IntBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8074, size, 0x1404, stride, data);
    }

    public static void glVertexPointer(int size, int stride, java.nio.ShortBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8074, size, 0x1402, stride, data);
    }

    public static void glVertexPointer(int size, int type, int stride, java.nio.ByteBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8074, size, type, stride, data);
    }

    public static void glTexCoordPointer(int size, int stride, java.nio.DoubleBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8078, size, 0x140A, stride, data);
    }

    public static void glTexCoordPointer(int size, int stride, java.nio.IntBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8078, size, 0x1404, stride, data);
    }

    public static void glTexCoordPointer(int size, int stride, java.nio.ShortBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8078, size, 0x1402, stride, data);
    }

    public static void glTexCoordPointer(int size, int type, int stride, java.nio.ByteBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8078, size, type, stride, data);
    }

    public static void glColorPointer(int size, int stride, java.nio.DoubleBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8076, size, 0x140A, stride, data);
    }

    public static void glNormalPointer(int stride, java.nio.ByteBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8075, 3, 0x1400, stride, data);
    }

    public static void glNormalPointer(int stride, java.nio.DoubleBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8075, 3, 0x140A, stride, data);
    }

    public static void glNormalPointer(int stride, java.nio.IntBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8075, 3, 0x1404, stride, data);
    }

    public static void glNormalPointer(int type, int stride, java.nio.ByteBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(0x8075, 3, type, stride, data);
    }

    public static void glInterleavedArrays(int format, int stride, long offset) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.interleaved(format, stride, offset);
    }

    public static void glInterleavedArrays(int format, int stride, java.nio.ByteBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.interleaved(format, stride, data);
    }

    public static void glInterleavedArrays(int format, int stride, java.nio.ShortBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.interleaved(format, stride, data);
    }

    public static void glInterleavedArrays(int format, int stride, java.nio.IntBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.interleaved(format, stride, data);
    }

    public static void glInterleavedArrays(int format, int stride, java.nio.FloatBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.interleaved(format, stride, data);
    }

    public static void glInterleavedArrays(int format, int stride, java.nio.DoubleBuffer data) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.interleaved(format, stride, data);
    }

    public static void glPushClientAttrib(int mask) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.push(mask);
    }

    public static void glPopClientAttrib() {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.pop();
    }

    public static void glDrawArrays(int mode, int first, int count) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.draw(mode, first, count, ARRAYS);
    }

    // Indexed draws read the emulated arrays too: the real core-profile call has no QUADS mode and no client arrays.
    public static void glDrawElements(int mode, java.nio.IntBuffer indices) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.drawElements(mode, indices, 0x1405, ARRAYS);
    }

    public static void glDrawElements(int mode, java.nio.ShortBuffer indices) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.drawElements(mode, indices, 0x1403, ARRAYS);
    }

    public static void glDrawElements(int mode, java.nio.ByteBuffer indices) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.drawElements(mode, indices, 0x1401, ARRAYS);
    }

    public static void glDrawElements(int mode, int type, java.nio.ByteBuffer indices) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.drawElements(mode, indices, type, ARRAYS);
    }

    /** {@code count} indices from the buffer's position on, whatever follows them in it. */
    public static void glDrawElements(int mode, int count, int type, java.nio.ByteBuffer indices) {
        // LWJGL 2 only asked for as many bytes as there are indices
        if (indices.remaining() < count) {
            throw new IllegalArgumentException("Number of remaining buffer elements is " + indices.remaining() + ", must be at least " + count);
        }
        int width = type == 0x1405 ? 4 : type == 0x1403 ? 2 : 1;
        java.nio.ByteBuffer used = indices.duplicate().order(indices.order());
        used.limit(Math.min(used.limit(), used.position() + count * width));
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.drawElements(mode, used, type, ARRAYS);
    }

    public static void glDrawElements(int mode, int count, int type, long offset) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.drawElements(mode, count, type, offset, ARRAYS);
    }

    private static final org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.Emitter ARRAYS = new org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.Emitter() {
        @Override
        public void begin(int m) {
            glBegin(m);
        }

        @Override
        public void texCoord(float u, float v) {
            glTexCoord2f(u, v);
        }

        @Override
        public void color(float r, float g, float b, float a) {
            glColor4f(r, g, b, a);
        }

        @Override
        public void normal(float x, float y, float z) {
            glNormal3f(x, y, z);
        }

        @Override
        public void edge(boolean drawn) {
            glEdgeFlag(drawn);
        }

        @Override
        public void secondary(float r, float g, float b) {
            GL14.glSecondaryColor3f(r, g, b);
        }

        @Override
        public void fog(float at) {
            GL14.glFogCoordf(at);
        }

        @Override
        public void light(float block, float sky) {
            if (DisplayLists.recording() && DisplayLists.record(() -> RenderContext.arrayLight(block, sky))) return;
            RenderContext.arrayLight(block, sky);
        }

        @Override
        public void vertex(float x, float y, float z) {
            glVertex3f(x, y, z);
        }

        @Override
        public void end() {
            glEnd();
        }
    };

    // ------------------------------------------------------------------ the rest of LWJGL 2's GL11: other argument types and queries of what is emulated above

    public static void glTexCoord1f(float s) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord1f", s);
        org.kylebeep.legacyconnector.v1_7_10.client.TexCoords.set(s, 0, 1);
    }

    public static void glTexCoord3f(float s, float t, float r) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord3f", s, t, r);
        org.kylebeep.legacyconnector.v1_7_10.client.TexCoords.set(s, t, 1);
    }

    public static void glTexCoord4f(float s, float t, float r, float q) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord4f", s, t, r, q);
        org.kylebeep.legacyconnector.v1_7_10.client.TexCoords.set(s, t, q);
    }

    public static void glTexCoord1d(double s) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord1d", s);
        org.kylebeep.legacyconnector.v1_7_10.client.TexCoords.set(s, 0, 1);
    }

    public static void glTexCoord3d(double s, double t, double r) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord3d", s, t, r);
        org.kylebeep.legacyconnector.v1_7_10.client.TexCoords.set(s, t, 1);
    }

    public static void glTexCoord4d(double s, double t, double r, double q) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("GL11.glTexCoord4d", s, t, r, q);
        org.kylebeep.legacyconnector.v1_7_10.client.TexCoords.set(s, t, q);
    }

    public static void glVertex4i(int x, int y, int z, int w) {
        glVertex4d(x, y, z, w);
    }

    public static void glRectd(double x1, double y1, double x2, double y2) {
        glBegin(GL_POLYGON);
        glVertex2d(x1, y1);
        glVertex2d(x2, y1);
        glVertex2d(x2, y2);
        glVertex2d(x1, y2);
        glEnd();
    }

    public static void glRectf(float x1, float y1, float x2, float y2) {
        glRectd(x1, y1, x2, y2);
    }

    public static void glRecti(int x1, int y1, int x2, int y2) {
        glRectd(x1, y1, x2, y2);
    }

    public static void glArrayElement(int index) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.element(index, ARRAYS);
    }

    public static java.nio.ByteBuffer glGetPointer(int pname, long size) {
        int array = pname == 0x808E ? 0x8074 : pname == 0x808F ? 0x8075 : pname == 0x8090 ? 0x8076 : pname == 0x8092 ? 0x8078 : 0;
        return org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.memory(array);
    }

    public static void glTexGend(int coord, int pname, double param) {
        glTexGeni(coord, pname, (int) param);
    }

    public static void glTexGen(int coord, int pname, java.nio.IntBuffer params) {
        int p = params.position();
        if (pname == GL_TEXTURE_GEN_MODE) glTexGeni(coord, pname, params.get(p));
        else if (params.remaining() >= 4) glTexGen(coord, pname, FloatBuffer.wrap(new float[] {params.get(p), params.get(p + 1), params.get(p + 2), params.get(p + 3)}));
    }

    public static void glTexGen(int coord, int pname, java.nio.DoubleBuffer params) {
        int p = params.position();
        if (pname == GL_TEXTURE_GEN_MODE) glTexGeni(coord, pname, (int) params.get(p));
        else if (params.remaining() >= 4) glTexGen(coord, pname, FloatBuffer.wrap(new float[] {(float) params.get(p), (float) params.get(p + 1), (float) params.get(p + 2), (float) params.get(p + 3)}));
    }

    /** Colours come as the whole range of an int, the other values as they are. */
    public static void glFog(int pname, java.nio.IntBuffer params) {
        glFog(pname, FloatBuffer.wrap(floats(params, pname == org.kylebeep.legacyconnector.v1_7_10.client.LegacyFog.GL_FOG_COLOR)));
    }

    private static float first(float[] value) {
        return value.length == 0 ? 0 : value[0];
    }

    private static void put(float[] value, FloatBuffer out) {
        for (int i = 0; i < value.length && i < out.remaining(); i++) out.put(out.position() + i, value[i]);
    }

    private static void put(float[] value, java.nio.DoubleBuffer out) {
        for (int i = 0; i < value.length && i < out.remaining(); i++) out.put(out.position() + i, value[i]);
    }

    /** A colour asked for in ints is the whole range of an int, any other value is rounded. */
    private static void put(float[] value, boolean colour, java.nio.IntBuffer out) {
        for (int i = 0; i < value.length && i < out.remaining(); i++) out.put(out.position() + i, colour ? (int) (value[i] * 2147483647.0) : Math.round(value[i]));
    }

    public static void glGetLight(int light, int pname, java.nio.IntBuffer params) {
        put(org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.current().light(light, pname), colorName(pname), params);
    }

    public static void glGetMaterial(int face, int pname, FloatBuffer params) {
        put(org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glGetMaterial(pname), params);
    }

    public static void glGetMaterial(int face, int pname, java.nio.IntBuffer params) {
        put(org.kylebeep.legacyconnector.core.glsl.LegacyFixedState.glGetMaterial(pname), colorName(pname), params);
    }

    public static int glGetTexGeni(int coord, int pname) {
        return Math.round(first(RenderContext.mcc$getTexGen(coord, pname)));
    }

    public static float glGetTexGenf(int coord, int pname) {
        return first(RenderContext.mcc$getTexGen(coord, pname));
    }

    public static double glGetTexGend(int coord, int pname) {
        return first(RenderContext.mcc$getTexGen(coord, pname));
    }

    public static void glGetTexGen(int coord, int pname, java.nio.IntBuffer params) {
        put(RenderContext.mcc$getTexGen(coord, pname), false, params);
    }

    public static void glGetTexGen(int coord, int pname, FloatBuffer params) {
        put(RenderContext.mcc$getTexGen(coord, pname), params);
    }

    public static void glGetTexGen(int coord, int pname, java.nio.DoubleBuffer params) {
        put(RenderContext.mcc$getTexGen(coord, pname), params);
    }

    public static int glGetTexEnvi(int target, int pname) {
        return Math.round(first(org.kylebeep.legacyconnector.v1_7_10.client.TexEnv.get(target, pname)));
    }

    public static float glGetTexEnvf(int target, int pname) {
        return first(org.kylebeep.legacyconnector.v1_7_10.client.TexEnv.get(target, pname));
    }

    public static void glGetTexEnv(int target, int pname, java.nio.IntBuffer params) {
        put(org.kylebeep.legacyconnector.v1_7_10.client.TexEnv.get(target, pname), pname == GL_TEXTURE_ENV_COLOR, params);
    }

    public static void glGetTexEnv(int target, int pname, FloatBuffer params) {
        put(org.kylebeep.legacyconnector.v1_7_10.client.TexEnv.get(target, pname), params);
    }

    public static void glGetClipPlane(int plane, java.nio.DoubleBuffer equation) {
        put(RenderContext.mcc$getClipPlane(plane - 0x3000), equation);
    }

    // queries the driver still answers, under their LWJGL 2 names

    public static void glGetTexParameter(int target, int pname, FloatBuffer params) {
        glGetTexParameterfv(target, pname, params);
    }

    public static void glGetTexParameter(int target, int pname, java.nio.IntBuffer params) {
        glGetTexParameteriv(target, pname, params);
    }

    public static void glGetTexLevelParameter(int target, int level, int pname, FloatBuffer params) {
        params.put(params.position(), glGetTexLevelParameteri(target, level, pname));
    }

    public static void glReadPixels(int x, int y, int width, int height, int format, int type, java.nio.DoubleBuffer pixels) {
        glReadPixels(x, y, width, height, format, type, org.lwjgl.system.MemoryUtil.memByteBuffer(pixels));
    }

    /** 32 rows of four bytes from the bottom up, the left pixel in the highest bit of the first byte. */
    public static void glPolygonStipple(java.nio.ByteBuffer mask) {
        if (mask.remaining() < 128) return;
        int[] rows = new int[32];
        for (int i = 0; i < 128; i++) rows[i / 4] |= (mask.get(mask.position() + i) & 0xFF) << 24 - i % 4 * 8;
        mcc$stipple(rows);
    }

    private static void mcc$stipple(int[] rows) {
        if (DisplayLists.recording() && DisplayLists.record(() -> mcc$stipple(rows))) return;
        RenderContext.mcc$stipplePattern(rows);
    }

    public static void glGetPolygonStipple(java.nio.ByteBuffer mask) {
        int[] rows = RenderContext.mcc$stipplePattern();
        for (int i = 0; i < 128 && i < mask.remaining(); i++) mask.put(mask.position() + i, (byte) (rows[i / 4] >> 24 - i % 4 * 8));
    }

    // ------------------------------------------------------------------ feedback and selection (core/glsl/RenderModes)

    /** What was batched is drawn before the mode changes, or taken by the mode that ends. */
    public static int glRenderMode(int mode) {
        if (!RenderSystem.isOnRenderThread()) return 0;
        RenderContext.mcc$beforeTargetChange();
        return RenderModes.renderMode(mode);
    }

    public static void glFeedbackBuffer(int type, FloatBuffer buffer) {
        RenderModes.feedbackBuffer(type, buffer);
    }

    public static void glSelectBuffer(java.nio.IntBuffer buffer) {
        RenderModes.selectBuffer(buffer);
    }

    private static void mcc$names(Runnable change) {
        if (DisplayLists.recording() && DisplayLists.record(() -> mcc$names(change))) return;
        if (!RenderSystem.isOnRenderThread() || !RenderModes.collecting()) return;
        RenderContext.mcc$beforeTargetChange(); // what was drawn before belongs to the names before
        change.run();
    }

    public static void glInitNames() {
        mcc$names(RenderModes::initNames);
    }

    public static void glPushName(int name) {
        mcc$names(() -> RenderModes.pushName(name));
    }

    public static void glPopName() {
        mcc$names(RenderModes::popName);
    }

    public static void glLoadName(int name) {
        mcc$names(() -> RenderModes.loadName(name));
    }

    public static void glPassThrough(float token) {
        mcc$names(() -> RenderModes.passThrough(token));
    }

    /** Textures live where the driver wants them; drivers have always answered that all are at hand. */
    public static boolean glAreTexturesResident(java.nio.IntBuffer textures, java.nio.ByteBuffer residences) {
        return true;
    }

    // ------------------------------------------------------------------ pixels at the raster position (client/PixelDraws)

    private static void mcc$rasterPos(double x, double y, double z, double w) {
        if (DisplayLists.recording() && DisplayLists.record(() -> mcc$rasterPos(x, y, z, w))) return;
        PixelDraws.rasterPos(x, y, z, w);
    }

    public static void glRasterPos2d(double x, double y) {
        mcc$rasterPos(x, y, 0, 1);
    }

    public static void glRasterPos3d(double x, double y, double z) {
        mcc$rasterPos(x, y, z, 1);
    }

    public static void glRasterPos4d(double x, double y, double z, double w) {
        mcc$rasterPos(x, y, z, w);
    }

    public static void glRasterPos2f(float x, float y) {
        mcc$rasterPos(x, y, 0, 1);
    }

    public static void glRasterPos3f(float x, float y, float z) {
        mcc$rasterPos(x, y, z, 1);
    }

    public static void glRasterPos4f(float x, float y, float z, float w) {
        mcc$rasterPos(x, y, z, w);
    }

    public static void glRasterPos2i(int x, int y) {
        mcc$rasterPos(x, y, 0, 1);
    }

    public static void glRasterPos3i(int x, int y, int z) {
        mcc$rasterPos(x, y, z, 1);
    }

    public static void glRasterPos4i(int x, int y, int z, int w) {
        mcc$rasterPos(x, y, z, w);
    }

    public static void glPixelZoom(float x, float y) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glPixelZoom(x, y))) return;
        PixelDraws.zoom(x, y);
    }

    /** The bytes from the buffer's position on in the machine's order; a list keeps a copy. */
    private static java.nio.ByteBuffer mcc$bytes(java.nio.Buffer data) {
        if (data == null) return null;
        java.nio.ByteBuffer out = java.nio.ByteBuffer.allocate(data.remaining() * (data instanceof java.nio.ByteBuffer ? 1 : data instanceof java.nio.ShortBuffer ? 2 : 4))
                .order(java.nio.ByteOrder.nativeOrder());
        if (data instanceof java.nio.ByteBuffer b) out.put(0, b, b.position(), b.remaining());
        else if (data instanceof java.nio.ShortBuffer b) out.asShortBuffer().put(0, b, b.position(), b.remaining());
        else if (data instanceof java.nio.IntBuffer b) out.asIntBuffer().put(0, b, b.position(), b.remaining());
        else if (data instanceof FloatBuffer b) out.asFloatBuffer().put(0, b, b.position(), b.remaining());
        return out;
    }

    private static void mcc$drawPixels(int width, int height, int format, int type, java.nio.ByteBuffer data) {
        if (data == null) return;
        if (DisplayLists.recording() && DisplayLists.record(() -> mcc$drawPixels(width, height, format, type, data))) return;
        PixelDraws.draw(width, height, format, type, data);
    }

    public static void glDrawPixels(int width, int height, int format, int type, java.nio.ByteBuffer pixels) {
        mcc$drawPixels(width, height, format, type, mcc$bytes(pixels));
    }

    public static void glDrawPixels(int width, int height, int format, int type, java.nio.IntBuffer pixels) {
        mcc$drawPixels(width, height, format, type, mcc$bytes(pixels));
    }

    public static void glDrawPixels(int width, int height, int format, int type, java.nio.ShortBuffer pixels) {
        mcc$drawPixels(width, height, format, type, mcc$bytes(pixels));
    }

    public static void glDrawPixels(int width, int height, int format, int type, long offset) {
        mcc$drawPixels(width, height, format, type, PixelDraws.unpackBuffer(offset));
    }

    public static void glCopyPixels(int x, int y, int width, int height, int type) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glCopyPixels(x, y, width, height, type))) return;
        PixelDraws.copy(x, y, width, height, type);
    }

    public static void glBitmap(int width, int height, float originX, float originY, float moveX, float moveY, java.nio.ByteBuffer bits) {
        mcc$bitmap(width, height, originX, originY, moveX, moveY, mcc$bytes(bits));
    }

    /** Without a buffer object bound the offset is a null pointer: only the raster position moves. */
    public static void glBitmap(int width, int height, float originX, float originY, float moveX, float moveY, long offset) {
        mcc$bitmap(width, height, originX, originY, moveX, moveY, PixelDraws.unpackBuffer(offset));
    }

    private static void mcc$bitmap(int width, int height, float originX, float originY, float moveX, float moveY, java.nio.ByteBuffer bits) {
        if (DisplayLists.recording() && DisplayLists.record(() -> mcc$bitmap(width, height, originX, originY, moveX, moveY, bits))) return;
        PixelDraws.bitmap(width, height, originX, originY, moveX, moveY, bits);
    }

    public static void glPolygonStipple(long offset) {
        java.nio.ByteBuffer mask = PixelDraws.unpackBuffer(offset);
        if (mask != null) glPolygonStipple(mask);
    }

    public static void glGetPolygonStipple(long offset) {
        java.nio.ByteBuffer mask = java.nio.ByteBuffer.allocateDirect(128);
        glGetPolygonStipple(mask);
        PixelDraws.packBuffer(offset, mask);
    }

    // ------------------------------------------------------------------ pixel transfer (client/PixelTransfer)

    public static void glPixelStorei(int pname, int value) {
        if (!RenderSystem.isOnRenderThread()) return;
        PixelTransfer.store(pname, value);
        GL11Guard.glPixelStorei(pname, value);
    }

    public static void glPixelStoref(int pname, float value) {
        glPixelStorei(pname, Math.round(value));
    }

    public static void glPixelTransferf(int pname, float value) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glPixelTransferf(pname, value))) return;
        PixelTransfer.set(pname, value);
    }

    public static void glPixelTransferi(int pname, int value) {
        glPixelTransferf(pname, value);
    }

    private static void mcc$pixelMap(int map, float[] values) {
        if (DisplayLists.recording() && DisplayLists.record(() -> mcc$pixelMap(map, values.clone()))) return;
        PixelTransfer.map(map, values);
    }

    public static void glPixelMap(int map, FloatBuffer values) {
        float[] v = new float[values.remaining()];
        for (int i = 0; i < v.length; i++) v[i] = values.get(values.position() + i);
        mcc$pixelMap(map, v);
    }

    /** Whole numbers are the index itself in a map of indices, a part of their range in the others. */
    public static void glPixelMapu(int map, java.nio.IntBuffer values) {
        float[] v = new float[values.remaining()];
        for (int i = 0; i < v.length; i++) v[i] = PixelTransfer.indices(map) ? values.get(values.position() + i) : (values.get(values.position() + i) & 0xFFFFFFFFL) / 4294967295F;
        mcc$pixelMap(map, v);
    }

    public static void glPixelMapu(int map, java.nio.ShortBuffer values) {
        float[] v = new float[values.remaining()];
        for (int i = 0; i < v.length; i++) v[i] = (values.get(values.position() + i) & 0xFFFF) / (PixelTransfer.indices(map) ? 1F : 65535F);
        mcc$pixelMap(map, v);
    }

    public static void glPixelMapfv(int map, int size, long offset) {
        java.nio.ByteBuffer b = PixelDraws.unpackBuffer(offset);
        if (b != null && b.remaining() >= size * 4) glPixelMap(map, b.asFloatBuffer().limit(size));
    }

    public static void glPixelMapuiv(int map, int size, long offset) {
        java.nio.ByteBuffer b = PixelDraws.unpackBuffer(offset);
        if (b != null && b.remaining() >= size * 4) glPixelMapu(map, b.asIntBuffer().limit(size));
    }

    public static void glPixelMapusv(int map, int size, long offset) {
        java.nio.ByteBuffer b = PixelDraws.unpackBuffer(offset);
        if (b != null && b.remaining() >= size * 2) glPixelMapu(map, b.asShortBuffer().limit(size));
    }

    public static void glGetPixelMap(int map, FloatBuffer values) {
        float[] v = PixelTransfer.map(map);
        for (int i = 0; i < v.length && i < values.remaining(); i++) values.put(values.position() + i, v[i]);
    }

    public static void glGetPixelMapu(int map, java.nio.IntBuffer values) {
        float[] v = PixelTransfer.map(map);
        for (int i = 0; i < v.length && i < values.remaining(); i++) {
            values.put(values.position() + i, PixelTransfer.indices(map) ? (int) v[i] : (int) Math.round(v[i] * 4294967295.0));
        }
    }

    public static void glGetPixelMapu(int map, java.nio.ShortBuffer values) {
        float[] v = PixelTransfer.map(map);
        for (int i = 0; i < v.length && i < values.remaining(); i++) {
            values.put(values.position() + i, (short) Math.round(PixelTransfer.indices(map) ? v[i] : v[i] * 65535F));
        }
    }

    private static java.nio.ByteBuffer mcc$room(int map, int width) {
        return java.nio.ByteBuffer.allocateDirect(PixelTransfer.map(map).length * width).order(java.nio.ByteOrder.nativeOrder());
    }

    public static void glGetPixelMapfv(int map, long offset) {
        java.nio.ByteBuffer b = mcc$room(map, 4);
        glGetPixelMap(map, b.asFloatBuffer());
        PixelDraws.packBuffer(offset, b);
    }

    public static void glGetPixelMapuiv(int map, long offset) {
        java.nio.ByteBuffer b = mcc$room(map, 4);
        glGetPixelMapu(map, b.asIntBuffer());
        PixelDraws.packBuffer(offset, b);
    }

    public static void glGetPixelMapusv(int map, long offset) {
        java.nio.ByteBuffer b = mcc$room(map, 2);
        glGetPixelMapu(map, b.asShortBuffer());
        PixelDraws.packBuffer(offset, b);
    }

    // ------------------------------------------------------------------ edge flags

    public static void glEdgeFlag(boolean drawn) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glEdgeFlag(drawn))) return;
        RenderContext.immediate().edge(drawn);
    }

    public static void glEdgeFlagPointer(int stride, java.nio.ByteBuffer flags) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(GL_EDGE_FLAG_ARRAY, 1, GL_BYTE, stride, flags);
    }

    public static void glEdgeFlagPointer(int stride, long offset) {
        org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays.setPointer(GL_EDGE_FLAG_ARRAY, 1, GL_BYTE, stride, offset);
    }

    // ------------------------------------------------------------------ evaluators (client/Evaluators)

    private static void mcc$map1(int target, double u1, double u2, int stride, int order, double[] points) {
        if (DisplayLists.recording() && DisplayLists.record(() -> mcc$map1(target, u1, u2, stride, order, points))) return;
        Evaluators.map1(target, u1, u2, stride, order, i -> i < points.length ? points[i] : 0);
    }

    private static void mcc$map2(int target, double u1, double u2, int uStride, int uOrder, double v1, double v2, int vStride, int vOrder, double[] points) {
        if (DisplayLists.recording() && DisplayLists.record(() -> mcc$map2(target, u1, u2, uStride, uOrder, v1, v2, vStride, vOrder, points))) return;
        Evaluators.map2(target, u1, u2, uStride, uOrder, v1, v2, vStride, vOrder, i -> i < points.length ? points[i] : 0);
    }

    private static double[] mcc$points(FloatBuffer points) {
        double[] out = new double[points.remaining()];
        for (int i = 0; i < out.length; i++) out[i] = points.get(points.position() + i);
        return out;
    }

    private static double[] mcc$points(java.nio.DoubleBuffer points) {
        double[] out = new double[points.remaining()];
        for (int i = 0; i < out.length; i++) out[i] = points.get(points.position() + i);
        return out;
    }

    public static void glMap1f(int target, float u1, float u2, int stride, int order, FloatBuffer points) {
        mcc$map1(target, u1, u2, stride, order, mcc$points(points));
    }

    public static void glMap2f(int target, float u1, float u2, int uStride, int uOrder, float v1, float v2, int vStride, int vOrder, FloatBuffer points) {
        mcc$map2(target, u1, u2, uStride, uOrder, v1, v2, vStride, vOrder, mcc$points(points));
    }

    public static void glMapGrid1f(int n, float u1, float u2) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glMapGrid1f(n, u1, u2))) return;
        Evaluators.grid1(n, u1, u2);
    }

    public static void glMapGrid2f(int nu, float u1, float u2, int nv, float v1, float v2) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glMapGrid2f(nu, u1, u2, nv, v1, v2))) return;
        Evaluators.grid2(nu, u1, u2, nv, v1, v2);
    }

    public static void glEvalCoord1f(float u) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glEvalCoord1f(u))) return;
        Evaluators.coord1(u);
    }

    public static void glEvalCoord2f(float u, float v) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glEvalCoord2f(u, v))) return;
        Evaluators.coord2(u, v);
    }

    public static void glMap1d(int target, double u1, double u2, int stride, int order, java.nio.DoubleBuffer points) {
        mcc$map1(target, u1, u2, stride, order, mcc$points(points));
    }

    public static void glMap2d(int target, double u1, double u2, int uStride, int uOrder, double v1, double v2, int vStride, int vOrder, java.nio.DoubleBuffer points) {
        mcc$map2(target, u1, u2, uStride, uOrder, v1, v2, vStride, vOrder, mcc$points(points));
    }

    public static void glMapGrid1d(int n, double u1, double u2) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glMapGrid1d(n, u1, u2))) return;
        Evaluators.grid1(n, u1, u2);
    }

    public static void glMapGrid2d(int nu, double u1, double u2, int nv, double v1, double v2) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glMapGrid2d(nu, u1, u2, nv, v1, v2))) return;
        Evaluators.grid2(nu, u1, u2, nv, v1, v2);
    }

    public static void glEvalCoord1d(double u) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glEvalCoord1d(u))) return;
        Evaluators.coord1(u);
    }

    public static void glEvalCoord2d(double u, double v) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glEvalCoord2d(u, v))) return;
        Evaluators.coord2(u, v);
    }

    public static void glEvalPoint1(int i) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glEvalPoint1(i))) return;
        Evaluators.point1(i);
    }

    public static void glEvalPoint2(int i, int j) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glEvalPoint2(i, j))) return;
        Evaluators.point2(i, j);
    }

    public static void glEvalMesh1(int mode, int p1, int p2) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glEvalMesh1(mode, p1, p2))) return;
        Evaluators.mesh1(mode, p1, p2);
    }

    public static void glEvalMesh2(int mode, int p1, int p2, int q1, int q2) {
        if (DisplayLists.recording() && DisplayLists.record(() -> glEvalMesh2(mode, p1, p2, q1, q2))) return;
        Evaluators.mesh2(mode, p1, p2, q1, q2);
    }

    public static void glGetMap(int target, int query, FloatBuffer out) {
        double[] v = Evaluators.get(target, query);
        for (int i = 0; i < v.length && i < out.remaining(); i++) out.put(out.position() + i, (float) v[i]);
    }

    public static void glGetMap(int target, int query, java.nio.DoubleBuffer out) {
        double[] v = Evaluators.get(target, query);
        for (int i = 0; i < v.length && i < out.remaining(); i++) out.put(out.position() + i, v[i]);
    }

    public static void glGetMap(int target, int query, java.nio.IntBuffer out) {
        double[] v = Evaluators.get(target, query);
        for (int i = 0; i < v.length && i < out.remaining(); i++) out.put(out.position() + i, (int) Math.round(v[i]));
    }

    private static boolean mcc$uploading;

    /** See {@link PixelTransfer#upload}. */
    private static PixelTransfer.Upload mcc$transferred(int width, int height, int format, int type, java.nio.Buffer pixels) {
        if (pixels == null || mcc$uploading || !RenderSystem.isOnRenderThread() || format != GL_COLOR_INDEX && format != GL_DEPTH_COMPONENT && !PixelTransfer.active()) return null;
        return PixelTransfer.upload(mcc$bytes(pixels), width, height, format, type);
    }

    /** Runs an upload of pixels whose rows lie one after another. */
    private static void mcc$tight(Runnable upload) {
        int[] names = {GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_ROWS, GL_UNPACK_SKIP_PIXELS, GL_UNPACK_SWAP_BYTES};
        int[] was = new int[names.length];
        for (int i = 0; i < names.length; i++) {
            was[i] = org.lwjgl.opengl.GL11.glGetInteger(names[i]);
            org.lwjgl.opengl.GL11.glPixelStorei(names[i], i == 0 ? 4 : 0);
        }
        mcc$uploading = true;
        try {
            upload.run();
        } finally {
            mcc$uploading = false;
            for (int i = 0; i < names.length; i++) org.lwjgl.opengl.GL11.glPixelStorei(names[i], was[i]);
        }
    }

    public static void glReadBuffer(int mode) {
        RenderContext.mcc$bufferChange(false);
        GL11Guard.glReadBuffer(mode);
    }

    public static void glDrawBuffer(int mode) {
        RenderContext.mcc$bufferChange(true);
        GL11Guard.glDrawBuffer(mode);
    }

    /** Read back as the driver does it, or through the transfer and the maps while they are set (rows as GL_PACK_ALIGNMENT has them). */
    public static void glReadPixels(int x, int y, int width, int height, int format, int type, java.nio.ByteBuffer pixels) {
        if (!mcc$readChanged(x, y, width, height, format, type, pixels)) GL11Guard.glReadPixels(x, y, width, height, format, type, pixels);
    }

    public static void glReadPixels(int x, int y, int width, int height, int format, int type, java.nio.ShortBuffer pixels) {
        if (!PixelTransfer.changes(format) || !mcc$readChanged(x, y, width, height, format, type, org.lwjgl.system.MemoryUtil.memByteBuffer(pixels)))
            GL11Guard.glReadPixels(x, y, width, height, format, type, pixels);
    }

    public static void glReadPixels(int x, int y, int width, int height, int format, int type, java.nio.IntBuffer pixels) {
        if (!PixelTransfer.changes(format) || !mcc$readChanged(x, y, width, height, format, type, org.lwjgl.system.MemoryUtil.memByteBuffer(pixels)))
            GL11Guard.glReadPixels(x, y, width, height, format, type, pixels);
    }

    public static void glReadPixels(int x, int y, int width, int height, int format, int type, java.nio.FloatBuffer pixels) {
        if (!PixelTransfer.changes(format) || !mcc$readChanged(x, y, width, height, format, type, org.lwjgl.system.MemoryUtil.memByteBuffer(pixels)))
            GL11Guard.glReadPixels(x, y, width, height, format, type, pixels);
    }

    /** Reads through {@code glPixelTransfer} and {@code glPixelMap}; false when nothing of them is set for this format, or for the driver to do. */
    private static boolean mcc$readChanged(int x, int y, int width, int height, int format, int type, java.nio.ByteBuffer pixels) {
        if (!PixelTransfer.changes(format) || !RenderSystem.isOnRenderThread() || width <= 0 || height <= 0) return false;
        PixelTransfer.Store store = new PixelTransfer.Store(org.lwjgl.opengl.GL11.glGetInteger(GL_PACK_ALIGNMENT), org.lwjgl.opengl.GL11.glGetInteger(GL_PACK_ROW_LENGTH),
                org.lwjgl.opengl.GL11.glGetInteger(GL_PACK_SKIP_ROWS), org.lwjgl.opengl.GL11.glGetInteger(GL_PACK_SKIP_PIXELS), org.lwjgl.opengl.GL11.glGetInteger(GL_PACK_SWAP_BYTES) != 0, false);
        float[] read = format == GL_DEPTH_COMPONENT || format == GL_STENCIL_INDEX ? PixelDraws.readValues(x, y, width, height, format == GL_DEPTH_COMPONENT)
                : PixelDraws.readColours(x, y, width, height);
        return PixelTransfer.write(read, format, type, width, height, store, pixels);
    }
}
