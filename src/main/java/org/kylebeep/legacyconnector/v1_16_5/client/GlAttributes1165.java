package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayDeque;
import java.util.Deque;
import net.neoforged.neoforge.client.GlStateBackup;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.core.glsl.LineStipple;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/**
 * 1.16's attribute stack ({@code RenderSystem.pushLightingAttributes}/{@code pushTextureAttributes}/{@code popAttributes}) without {@code glPushAttrib},
 * which the core profile does not have. 1.16.5's {@code GlStateManager} pushed {@code GL_ENABLE_BIT | GL_LIGHTING_BIT} (8256) and
 * {@code GL_ENABLE_BIT | GL_TEXTURE_BIT} (270336); a pop restores what the matching push saved, and only that: state outside those groups that a mod
 * changes between push and pop (the colour, the fog range, the blend function, the depth mask, the viewport) stays changed, as in 1.16. What the groups
 * hold that 1.21.1 still has:
 * <ul>
 *   <li>{@code GL_ENABLE_BIT}: the blend, depth test, cull, scissor test, polygon offset (fill and line), colour logic and stencil test switches, and
 *       fog on or off (1.16's {@code disableFog}, which the layer turns into 1.17's "no fog", see {@code Render1165.noFog});</li>
 *   <li>{@code GL_LIGHTING_BIT}: the two light directions (1.16's fixed-function lights, the shader lights since 1.17) and the colours and directions a
 *       mod gave them with {@code glLight} ({@code GameLights});</li>
 *   <li>{@code GL_TEXTURE_BIT}: the active texture unit, the texture bound to each unit and the shader textures (1.16's {@code TextureManager.bind} is
 *       shader texture 0 in the layer).</li>
 * </ul>
 * The fixed-function members the layer keeps for a mod's own draws are saved with their groups ({@link Fixed}: alpha test, shade model, line stipple, the
 * raw switches); the material, texture environment and generation are not. The rest of the state is
 * read from and written through {@code GlStateManager} (NeoForge's {@code GlStateBackup} for the switches it caches), so its cache stays true.
 *
 * <p>A raw {@code GL11.glPushAttrib(mask)} (which the core profile does not have either) pushes the groups of its mask the same way, with the other
 * groups that 1.21.1 still has state for: {@code GL_CURRENT_BIT} (the current colour: the shader colour), {@code GL_POLYGON_BIT} (cull switch, polygon
 * offset), {@code GL_FOG_BIT} (fog on or off, the shader fog range and colour), {@code GL_DEPTH_BUFFER_BIT} (depth test, function, mask),
 * {@code GL_VIEWPORT_BIT}, {@code GL_STENCIL_BUFFER_BIT} (stencil test, function, masks, operations), {@code GL_TRANSFORM_BIT} (the matrix mode),
 * {@code GL_COLOR_BUFFER_BIT} (blend switch and function, logic op, colour mask) and {@code GL_SCISSOR_BIT} (scissor switch and box).
 */
public final class GlAttributes1165 {
    private GlAttributes1165() {}

    static final int LIGHTING_BIT = 0x40;
    static final int ENABLE_BIT = 0x2000;
    static final int TEXTURE_BIT = 0x40000;
    static final int CURRENT_BIT = 0x1, POLYGON_BIT = 0x8, FOG_BIT = 0x80, DEPTH_BUFFER_BIT = 0x100, STENCIL_BUFFER_BIT = 0x400, VIEWPORT_BIT = 0x800,
            LINE_BIT = 0x4, TRANSFORM_BIT = 0x1000, COLOR_BUFFER_BIT = 0x4000, SCISSOR_BIT = 0x80000;
    /** The groups whose state lives in {@code GlStateBackup}: one read on push, the masked fields written back on pop. */
    private static final int BACKUP_GROUPS = ENABLE_BIT | POLYGON_BIT | DEPTH_BUFFER_BIT | STENCIL_BUFFER_BIT | COLOR_BUFFER_BIT | SCISSOR_BIT;
    /** The texture units {@code GlStateManager} and {@code RenderSystem} track (12 in 1.21.1). */
    static final int UNITS = 12;
    /** Pushes past this depth are dropped, as GL drops a push that overflows its stack (GL's own is at least 16 deep). */
    static final int MAX_DEPTH = 64;

    /** The state the attribute groups cover; {@link #LIVE} reads and writes the game's, a test gives its own. */
    interface Gl {
        GlStateBackup switches();

        void switches(GlStateBackup switches);

        boolean stencilTest();

        void stencilTest(boolean on);

        boolean fogOff();

        void fogOff(boolean off);

        /** The two light directions, or null before any lighting was set up. */
        Vector3f[] lights();

        void lights(Vector3f first, Vector3f second);

        int activeUnit();

        void activeUnit(int unit);

        int boundTexture(int unit);

        void bindTexture(int unit, int texture);

        int shaderTexture(int slot);

        void shaderTexture(int slot, int texture);

        /** The current colour (the shader colour), rgba. */
        float[] shaderColor();

        void shaderColor(float[] rgba);

        /** The shader fog: start, end, r, g, b, a. */
        float[] fog();

        void fog(float[] fog);

        /** The viewport and the scissor box: x, y, width, height. */
        int[] viewport();

        void viewport(int[] box);

        int[] scissorBox();

        void scissorBox(int[] box);

        int matrixMode();

        void matrixMode(int mode);
    }

    /** What one push saved: the push's groups and their state. */
    private record Saved(int mask, GlStateBackup switches, boolean stencilTest, boolean fogOff, Vector3f[] lights,
            org.kylebeep.legacyconnector.core.glsl.GameLights.State lightColors, int activeUnit, int[] bound, int[] shaderTextures, float[] color,
            float[] fog, int[] viewport, int[] scissor, int matrixMode, Fixed fixed) {}

    /** Fixed-function state the layer itself holds: a renderer that set its own alpha test, shading or stipple between push and pop left it to the next one. */
    private record Fixed(AlphaTest1165.Test alpha, int shadeModel, boolean stipple, int stippleFactor, int stipplePattern, float lineWidth, java.util.Set<Integer> caps) {
        static Fixed save(int mask) {
            if ((mask & (ENABLE_BIT | COLOR_BUFFER_BIT | LIGHTING_BIT | LINE_BIT)) == 0) return null;
            return new Fixed(AlphaTest1165.save(), ShadeModel1165.get(), LineStipple.enabled(), LineStipple.factor(), LineStipple.pattern(),
                    (mask & LINE_BIT) != 0 ? (RenderSystem.isOnRenderThread() ? RenderSystem.getShaderLineWidth() : 1.0F) : 0.0F, RawGl1165.caps());
        }

        void restore(int mask) {
            if ((mask & (ENABLE_BIT | COLOR_BUFFER_BIT)) != 0) AlphaTest1165.restore(alpha, (mask & COLOR_BUFFER_BIT) != 0);
            if ((mask & LIGHTING_BIT) != 0) ShadeModel1165.shadeModel(shadeModel);
            if ((mask & (ENABLE_BIT | LIGHTING_BIT)) != 0) RawGl1165.restoreCaps(caps, (mask & ENABLE_BIT) != 0);
            if ((mask & (ENABLE_BIT | LINE_BIT)) != 0) LineStipple.enable(stipple);
            if ((mask & LINE_BIT) != 0) {
                LineStipple.set(stippleFactor, (short) stipplePattern);
                RenderSystem.lineWidth(lineWidth);
            }
        }
    }

    private static final Deque<Saved> STACK = new ArrayDeque<>();
    static Gl gl = new Live();

    static void push(int mask) {
        if (STACK.size() >= MAX_DEPTH) return;
        GlStateBackup switches = (mask & BACKUP_GROUPS) != 0 ? gl.switches() : null;
        boolean stencil = (mask & (ENABLE_BIT | STENCIL_BUFFER_BIT)) != 0 && gl.stencilTest();
        boolean fogOff = (mask & (ENABLE_BIT | FOG_BIT)) != 0 && gl.fogOff();
        Vector3f[] lights = null;
        org.kylebeep.legacyconnector.core.glsl.GameLights.State colors = null;
        if ((mask & LIGHTING_BIT) != 0) {
            Vector3f[] now = gl.lights();
            if (now != null && now[0] != null && now[1] != null) lights = new Vector3f[] {new Vector3f(now[0]), new Vector3f(now[1])};
            colors = org.kylebeep.legacyconnector.core.glsl.GameLights.save();
        }
        int active = 0;
        int[] bound = null;
        int[] shader = null;
        if ((mask & TEXTURE_BIT) != 0) {
            active = gl.activeUnit();
            bound = new int[UNITS];
            shader = new int[UNITS];
            for (int i = 0; i < UNITS; i++) {
                bound[i] = gl.boundTexture(i);
                shader[i] = gl.shaderTexture(i);
            }
        }
        float[] color = (mask & CURRENT_BIT) != 0 ? gl.shaderColor().clone() : null;
        float[] fog = (mask & FOG_BIT) != 0 ? gl.fog().clone() : null;
        int[] viewport = (mask & VIEWPORT_BIT) != 0 ? gl.viewport().clone() : null;
        int[] scissor = (mask & SCISSOR_BIT) != 0 ? gl.scissorBox().clone() : null;
        int matrixMode = (mask & TRANSFORM_BIT) != 0 ? gl.matrixMode() : 0;
        STACK.push(new Saved(mask, switches, stencil, fogOff, lights, colors, active, bound, shader, color, fog, viewport, scissor, matrixMode, Fixed.save(mask)));
    }

    static void pop() {
        Saved s = STACK.poll();
        if (s == null) return;
        if ((s.mask & BACKUP_GROUPS) != 0) {
            // only the masked groups' fields: the rest of the backup is put back as it is now, which changes nothing
            GlStateBackup now = gl.switches(), was = s.switches;
            if ((s.mask & ENABLE_BIT) != 0) {
                now.blendEnabled = was.blendEnabled;
                now.depthEnabled = was.depthEnabled;
                now.cullEnabled = was.cullEnabled;
                now.polyOffsetFillEnabled = was.polyOffsetFillEnabled;
                now.polyOffsetLineEnabled = was.polyOffsetLineEnabled;
                now.colorLogicEnabled = was.colorLogicEnabled;
                now.scissorEnabled = was.scissorEnabled;
            }
            if ((s.mask & POLYGON_BIT) != 0) {
                now.cullEnabled = was.cullEnabled;
                now.polyOffsetFillEnabled = was.polyOffsetFillEnabled;
                now.polyOffsetLineEnabled = was.polyOffsetLineEnabled;
                now.polyOffsetFactor = was.polyOffsetFactor;
                now.polyOffsetUnits = was.polyOffsetUnits;
            }
            if ((s.mask & DEPTH_BUFFER_BIT) != 0) {
                now.depthEnabled = was.depthEnabled;
                now.depthFunc = was.depthFunc;
                now.depthMask = was.depthMask;
            }
            if ((s.mask & STENCIL_BUFFER_BIT) != 0) {
                now.stencilFuncFunc = was.stencilFuncFunc;
                now.stencilFuncRef = was.stencilFuncRef;
                now.stencilFuncMask = was.stencilFuncMask;
                now.stencilMask = was.stencilMask;
                now.stencilFail = was.stencilFail;
                now.stencilZFail = was.stencilZFail;
                now.stencilZPass = was.stencilZPass;
            }
            if ((s.mask & COLOR_BUFFER_BIT) != 0) {
                now.blendEnabled = was.blendEnabled;
                now.blendSrcRgb = was.blendSrcRgb;
                now.blendDestRgb = was.blendDestRgb;
                now.blendSrcAlpha = was.blendSrcAlpha;
                now.blendDestAlpha = was.blendDestAlpha;
                now.colorLogicEnabled = was.colorLogicEnabled;
                now.colorLogicOp = was.colorLogicOp;
                now.colorMaskRed = was.colorMaskRed;
                now.colorMaskGreen = was.colorMaskGreen;
                now.colorMaskBlue = was.colorMaskBlue;
                now.colorMaskAlpha = was.colorMaskAlpha;
            }
            if ((s.mask & SCISSOR_BIT) != 0) now.scissorEnabled = was.scissorEnabled;
            gl.switches(now);
        }
        if ((s.mask & (ENABLE_BIT | STENCIL_BUFFER_BIT)) != 0 && gl.stencilTest() != s.stencilTest) gl.stencilTest(s.stencilTest);
        if ((s.mask & (ENABLE_BIT | FOG_BIT)) != 0 && gl.fogOff() != s.fogOff) gl.fogOff(s.fogOff);
        if (s.fog != null) gl.fog(s.fog);
        if (s.fixed != null) s.fixed.restore(s.mask);
        if (s.color != null) gl.shaderColor(s.color);
        if (s.viewport != null) gl.viewport(s.viewport);
        if (s.scissor != null) gl.scissorBox(s.scissor);
        if ((s.mask & TRANSFORM_BIT) != 0) gl.matrixMode(s.matrixMode);
        if ((s.mask & LIGHTING_BIT) != 0) {
            if (s.lights != null) gl.lights(s.lights[0], s.lights[1]);
            // the light colours and directions a mod set (after the directions: setting those puts the game's colours back)
            org.kylebeep.legacyconnector.core.glsl.GameLights.restore(s.lightColors);
        }
        if ((s.mask & TEXTURE_BIT) != 0) {
            for (int i = 0; i < UNITS; i++) {
                if (gl.boundTexture(i) != s.bound[i]) gl.bindTexture(i, s.bound[i]);
                if (gl.shaderTexture(i) != s.shaderTextures[i]) gl.shaderTexture(i, s.shaderTextures[i]);
            }
            gl.activeUnit(s.activeUnit);
        }
    }

    static int depth() {
        return STACK.size();
    }

    static void clear() {
        STACK.clear();
    }

    /** The game's state, through {@code GlStateManager} and {@code RenderSystem} (render thread only, as 1.16's calls were). */
    private static final class Live implements Gl {
        @Override
        public GlStateBackup switches() {
            GlStateBackup b = new GlStateBackup();
            RenderSystem.backupGlState(b);
            return b;
        }

        @Override
        public void switches(GlStateBackup switches) {
            RenderSystem.restoreGlState(switches);
        }

        @Override
        public boolean stencilTest() {
            return GL11.glIsEnabled(GL11.GL_STENCIL_TEST); // GlStateManager does not track this switch
        }

        @Override
        public void stencilTest(boolean on) {
            if (on) GL11.glEnable(GL11.GL_STENCIL_TEST);
            else GL11.glDisable(GL11.GL_STENCIL_TEST);
        }

        @Override
        public boolean fogOff() {
            return Render1165.fogOff();
        }

        @Override
        public void fogOff(boolean off) {
            if (off) Render1165.noFog();
            else Render1165.enableFog();
        }

        @Override
        public Vector3f[] lights() {
            return RenderSystem.shaderLightDirections;
        }

        @Override
        public void lights(Vector3f first, Vector3f second) {
            RenderSystem.setShaderLights(first, second);
        }

        @Override
        public int activeUnit() {
            return GlStateManager._getActiveTexture() - GL13.GL_TEXTURE0;
        }

        @Override
        public void activeUnit(int unit) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        }

        @Override
        public int boundTexture(int unit) {
            return GlStateManager.TEXTURES[unit].binding;
        }

        @Override
        public void bindTexture(int unit, int texture) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(texture);
        }

        @Override
        public int shaderTexture(int slot) {
            return RenderSystem.getShaderTexture(slot);
        }

        @Override
        public void shaderTexture(int slot, int texture) {
            RenderSystem.setShaderTexture(slot, texture);
        }

        @Override
        public float[] shaderColor() {
            return RenderSystem.getShaderColor();
        }

        @Override
        public void shaderColor(float[] c) {
            org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.currentColor(c[0], c[1], c[2], c[3]);
        }

        @Override
        public float[] fog() {
            float[] c = RenderSystem.getShaderFogColor();
            return new float[] {RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), c[0], c[1], c[2], c[3]};
        }

        @Override
        public void fog(float[] f) {
            RenderSystem.setShaderFogStart(f[0]);
            RenderSystem.setShaderFogEnd(f[1]);
            RenderSystem.setShaderFogColor(f[2], f[3], f[4], f[5]);
        }

        @Override
        public int[] viewport() {
            int[] box = new int[4]; // as GL has it: the game does not know of a size a mod set itself
            org.lwjgl.opengl.GL11C.glGetIntegerv(org.lwjgl.opengl.GL11C.GL_VIEWPORT, box);
            return box;
        }

        @Override
        public void viewport(int[] b) {
            org.kylebeep.legacyconnector.core.client.DrawTargets.glViewport(b[0], b[1], b[2], b[3]);
        }

        @Override
        public int[] scissorBox() {
            int[] b = new int[4];
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, b); // GlStateManager does not track the box
            return b;
        }

        @Override
        public void scissorBox(int[] b) {
            GlStateManager._scissorBox(b[0], b[1], b[2], b[3]);
        }

        @Override
        public int matrixMode() {
            return Render1165.currentMatrixMode();
        }

        @Override
        public void matrixMode(int mode) {
            Render1165.matrixMode(mode);
        }
    }
}
