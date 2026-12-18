package org.kylepitcock.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * The rest of 1.16's fixed-function {@code RenderSystem} / {@code GlStateManager} calls (forward stage A1, 1.16.5 -> 1.17.1), next to the colour,
 * matrix and texture calls of {@code migrate/Render1165}:
 * <ul>
 *   <li><b>fog</b>: 1.17 made fog shader state, and the core shaders draw linear fog only. {@code fogStart}/{@code fogEnd}/{@code fog(GL_FOG_COLOR, ...)}
 *       set the shader fog; exponential fog ({@code fogMode(EXP|EXP2)} with {@code fogDensity}) is drawn as the linear fog that looks like it: from the camera
 *       to where the exponential fog is nearly opaque ({@code 2 / density} for {@code EXP2}, {@code 3.9 / density} for {@code EXP}: both about 98% thick there, the rule {@code FogDensity1165} uses;
 *       a density of 0 or less: no fog). Inside NeoForge's {@code ViewportEvent.RenderFog} (Forge 36's {@code RenderFogEvent}, whose listeners set fog with
 *       these calls after vanilla had set its own) the result goes into the event, which vanilla applies after its listeners (setting the shader fog
 *       there would be overwritten); every frame starts in linear mode, as 1.16's {@code setupFog} set it. NVIDIA's eye-radial distance has no counterpart;</li>
 *   <li><b>attribute stack</b> ({@code pushLightingAttributes}, {@code pushTextureAttributes}, {@code popAttributes}): {@code glPushAttrib} does not exist in
 *       the core profile. The state a 1.16 mod changes between push and pop that 1.21.1 still has is saved and restored: shader colour, shader fog
 *       (start, end, colour) and the blend, depth test and cull switches;</li>
 *   <li>{@code assertThread(check)}, {@code isInInitPhase()}, {@code blendColor}, {@code drawArrays}, {@code glBindBuffer(target, supplier)} and the
 *       texture coordinate generation of the end portal (gone with fixed function: the end portal is a shader since 1.17).</li>
 * </ul>
 */
public final class GlState1165 {
    private GlState1165() {}

    private static final int GL_FOG_COLOR = 0x0B66;
    private static final int GL_FOG_START = 0x0B63;
    private static final int GL_FOG_END = 0x0B64;

    /** The fog equation last asked for ({@code GL_LINEAR} by default); kept so code that reads it back sees its own value. */
    private static int fogMode = FogMode1165.LINEAR.value;
    private static float fogDensity = 1.0F;
    /** The linear range last asked for (NaN: none yet), applied again when the mode goes back to linear. */
    private static float linearStart = Float.NaN;
    private static float linearEnd = Float.NaN;
    /** True while the fog event is posted, and whether a listener set fog during it. */
    private static boolean inFogEvent;
    private static boolean fogTouched;
    private static boolean installed;

    private static final int GL_EXP = 0x0800;
    private static final int GL_EXP2 = 0x0801;

    /** Hooks the fog event (once, from the client runtime): see the class comment. */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, ViewportEvent.RenderFog.class, GlState1165::fogEventStart);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, ViewportEvent.RenderFog.class, GlState1165::fogEventEnd);
    }

    private static void fogEventStart(ViewportEvent.RenderFog event) {
        beginFog(event.getNearPlaneDistance(), event.getFarPlaneDistance());
    }

    private static void fogEventEnd(ViewportEvent.RenderFog event) {
        float[] range = endFog();
        if (range == null) return;
        event.setNearPlaneDistance(range[0]);
        event.setFarPlaneDistance(range[1]);
        event.setCanceled(true);
    }

    /** A fog event starts with vanilla's linear range: 1.16's setupFog set linear fog before its listeners ran. */
    static void beginFog(float near, float far) {
        inFogEvent = true;
        fogTouched = false;
        fogMode = FogMode1165.LINEAR.value;
        linearStart = near;
        linearEnd = far;
    }

    /** The end of the fog event: the range a listener set during it (the event then carries it), or null when none touched fog. */
    static float[] endFog() {
        try {
            return inFogEvent && fogTouched ? range() : null;
        } finally {
            inFogEvent = false;
            fogTouched = false;
        }
    }

    /** The linear range the current state draws: {start, end}, or null when the linear range was never given. */
    static float[] range() {
        if (fogMode == GL_EXP || fogMode == GL_EXP2) {
            if (fogDensity <= 0.0F) return new float[] {1.0E6F, 1.0E6F + 1.0F};
            return new float[] {0.0F, (fogMode == GL_EXP2 ? 2.0F : 3.9F) / fogDensity};
        }
        if (Float.isNaN(linearStart) && Float.isNaN(linearEnd)) return null;
        return new float[] {Float.isNaN(linearStart) ? RenderSystem.getShaderFogStart() : linearStart, Float.isNaN(linearEnd) ? RenderSystem.getShaderFogEnd() : linearEnd};
    }

    /** Puts the state into the fog event being posted, or straight into the shader fog outside it. */
    private static void applyFog() {
        if (inFogEvent) {
            fogTouched = true;
            return;
        }
        float[] range = range();
        if (range == null) return;
        RenderSystem.setShaderFogStart(range[0]);
        RenderSystem.setShaderFogEnd(range[1]);
    }

    public static void fogStart(float start) {
        linearStart = start;
        applyFog();
    }

    public static void fogEnd(float end) {
        linearEnd = end;
        applyFog();
    }

    /** {@code fogDensity(d)}: the density of exponential fog (drawn as linear fog, see the class comment). */
    public static void fogDensity(float density) {
        fogDensity = density;
        if (fogMode == GL_EXP || fogMode == GL_EXP2) applyFog();
    }

    public static void fogMode(int mode) {
        fogMode = mode;
        applyFog();
    }

    public static void fogMode(FogMode1165 mode) {
        if (mode != null) fogMode(mode.value);
    }

    /** {@code fog(pname, params)}: the fog colour (and start/end given this way) become shader fog; other parameters had no state to keep. */
    public static void fog(int pname, float[] params) {
        if (params == null || params.length == 0) return;
        switch (pname) {
            case GL_FOG_COLOR -> {
                if (params.length >= 4) RenderSystem.setShaderFogColor(params[0], params[1], params[2], params[3]);
                else if (params.length >= 3) RenderSystem.setShaderFogColor(params[0], params[1], params[2]);
            }
            case GL_FOG_START -> fogStart(params[0]);
            case GL_FOG_END -> fogEnd(params[0]);
            case 0x0B62 -> fogDensity(params[0]); // GL_FOG_DENSITY
            default -> {
            }
        }
    }

    /** {@code RenderSystem.fog(pname, r, g, b, a)}: 1.16 passed the fog colour as four floats. */
    public static void fog(int pname, float r, float g, float b, float a) {
        fog(pname, new float[] {r, g, b, a});
    }

    /** {@code fogi(pname, value)}: integer fog parameters (the mode, NVIDIA's distance mode); nothing in the core profile reads them. */
    public static void fogi(int pname, int value) {
        if (pname == 0x0B65) fogMode(value); // GL_FOG_MODE
    }

    /** {@code setupNvFogDistance()}: NVIDIA's eye-radial fog distance extension; the core shaders compute their own distance. */
    public static void setupNvFogDistance() {
    }

    static int fogModeForTest() {
        return fogMode;
    }

    static float fogDensityForTest() {
        return fogDensity;
    }

    // ------------------------------------------------------------------ attribute stack

    /** What {@link #pushAttributes()} saved. */
    private record Saved(float[] color, float fogStart, float fogEnd, float[] fogColor, boolean blend, boolean depth, boolean cull) {}

    private static final Deque<Saved> ATTRIBUTES = new ArrayDeque<>();

    /** {@code pushLightingAttributes()}, {@code pushTextureAttributes()} and {@code pushAttributes()}: save the state 1.21.1 still has. */
    public static void pushAttributes() {
        if (ATTRIBUTES.size() >= 64) return; // GL's stack is 16 deep; a mod that never pops must not grow this without bound
        ATTRIBUTES.push(new Saved(RenderSystem.getShaderColor().clone(), RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(),
                RenderSystem.getShaderFogColor().clone(), GL11.glIsEnabled(GL11.GL_BLEND), GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
                GL11.glIsEnabled(GL11.GL_CULL_FACE)));
    }

    /** {@code popAttributes()}: restore what the last push saved; an unmatched pop does nothing (GL would raise a stack underflow). */
    public static void popAttributes() {
        Saved s = ATTRIBUTES.poll();
        if (s == null) return;
        RenderSystem.setShaderColor(s.color[0], s.color[1], s.color[2], s.color[3]);
        RenderSystem.setShaderFogStart(s.fogStart);
        RenderSystem.setShaderFogEnd(s.fogEnd);
        RenderSystem.setShaderFogColor(s.fogColor[0], s.fogColor[1], s.fogColor[2], s.fogColor[3]);
        if (s.blend) RenderSystem.enableBlend();
        else RenderSystem.disableBlend();
        if (s.depth) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
        if (s.cull) RenderSystem.enableCull();
        else RenderSystem.disableCull();
    }

    // ------------------------------------------------------------------ threads

    /** {@code assertThread(check)}: 1.16's guard took the check to run ({@code RenderSystem::isOnRenderThread} and the like). */
    public static void assertThread(Supplier<Boolean> check) {
        if (check != null && !Boolean.TRUE.equals(check.get())) {
            throw new IllegalStateException("Rendersystem called from wrong thread");
        }
    }

    /** {@code isOnGameThread()}: the client's game thread is its render thread. */
    public static boolean isOnGameThread() {
        return RenderSystem.isOnRenderThread();
    }

    public static boolean isOnGameThreadOrInit() {
        return RenderSystem.isOnRenderThreadOrInit();
    }

    private static final java.lang.reflect.Field IN_INIT = inInitField();

    private static java.lang.reflect.Field inInitField() {
        try {
            java.lang.reflect.Field f = RenderSystem.class.getDeclaredField("isInInit");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** {@code isInInitPhase()}: true between the game's {@code beginInitialization} and {@code finishInitialization}, as in 1.16. */
    public static boolean isInInitPhase() {
        if (IN_INIT == null) return false;
        try {
            return IN_INIT.getBoolean(null);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ smaller calls

    public static void blendColor(float r, float g, float b, float a) {
        GL14.glBlendColor(r, g, b, a);
    }

    public static void drawArrays(int mode, int first, int count) {
        GL11.glDrawArrays(mode, first, count);
    }

    public static void glBindBuffer(int target, Supplier<Integer> buffer) {
        GlStateManager._glBindBuffer(target, buffer.get());
    }

    /** {@code GlStateManager._multMatrix(buffer)}: sixteen floats in column order, multiplied onto the current matrix as {@code multMatrix} does. */
    public static void multMatrix(java.nio.FloatBuffer matrix) {
        org.kylepitcock.legacyconnector.v1_16_5.migrate.Render1165.multMatrix(new org.joml.Matrix4f().set(matrix));
    }

    /** {@code setupEndPortalTexGen()}, {@code mulTextureByProjModelView()}: fixed-function texture coordinate generation, gone with 1.17's shaders. */
    public static void noTexGen() {
    }
}
