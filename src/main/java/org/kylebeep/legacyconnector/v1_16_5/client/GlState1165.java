package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.Supplier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.glsl.ExpFogSource;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * The rest of 1.16's fixed-function {@code RenderSystem} / {@code GlStateManager} calls (forward stage A1, 1.16.5 -> 1.17.1), next to the colour,
 * matrix and texture calls of {@code migrate/Render1165}:
 * <ul>
 *   <li><b>fog</b>: 1.17 made fog shader state. {@code fogStart}/{@code fogEnd}/{@code fog(GL_FOG_COLOR, ...)} set the shader fog. The equation and density
 *       ({@code fogMode(EXP|EXP2)}, {@code fogDensity}) are kept as GL state ({@link #fogEquation}, {@link #fogDensityValue}): 1.16 render types draw
 *       exponential fog with them exactly (their fixed-function program, {@code RenderTypes1165}), and a 1.16 GLSL program reads them as {@code gl_Fog}.
 *       Everything else is drawn with the frame's shader fog, which is linear: exponential fog becomes the linear range that looks like it, with a marked
 *       start that the game's shaders (and Sodium's terrain shader) read back as the exponential equation ({@link ExpFogSource}; a shader that does not
 *       know the mark draws the look-alike; a density of 0 or less: no fog). Inside NeoForge's {@code ViewportEvent.RenderFog} (Forge 36's {@code RenderFogEvent} and
 *       {@code FogDensity}, whose listeners set fog with these calls after vanilla had set its own) that range goes into the event, which vanilla applies
 *       after its listeners (setting the shader fog there would be overwritten); every fog setup starts in linear mode with vanilla's range, as 1.16's {@code setupFog} set it
 *       before {@code RenderFogEvent}, unless a cancelled {@code FogDensity} keeps the previous state ({@link #densityFromEvent}). Before each frame
 *       and after the level the state is 1.16's no fog (exp2, density 0, {@link #noFog}), so the first fog setup of a frame starts from it.
 *       NVIDIA's eye-radial distance is the frame's fog distance;</li>
 *   <li><b>attribute stack</b> ({@code pushLightingAttributes}, {@code pushTextureAttributes}, {@code popAttributes}): {@code glPushAttrib} does not exist in
 *       the core profile. 1.16.5 pushed {@code GL_ENABLE_BIT | GL_LIGHTING_BIT} and {@code GL_ENABLE_BIT | GL_TEXTURE_BIT}; what those groups hold that
 *       1.21.1 still has is saved and restored through {@code GlStateManager} (so its cache stays true), see {@link GlAttributes1165};</li>
 *   <li>{@code assertThread(check)}, {@code isInInitPhase()}, {@code blendColor}, {@code drawArrays}, {@code glBindBuffer(target, supplier)} and the
 *       texture coordinate generation of the end portal (gone with fixed function: the end portal is a shader since 1.17).</li>
 * </ul>
 */
public final class GlState1165 {
    private GlState1165() {}

    private static final int GL_FOG_COLOR = 0x0B66;
    private static final int GL_FOG_START = 0x0B63;
    private static final int GL_FOG_END = 0x0B64;

    /** GL's fog equations ({@code GL_LINEAR} is {@link FogMode1165#LINEAR}). */
    public static final int GL_EXP = 0x0800, GL_EXP2 = 0x0801;

    /**
     * The fog equation, density and linear range last asked for, kept so code that reads them back sees its own values; they start as 1.16.5's
     * {@code GlStateManager.FogState} did (GL's defaults: exp, density 1, start 0, end 1). Each frame then resets them to no fog ({@link #noFog}).
     */
    private static int fogMode = GL_EXP;
    private static float fogDensity = 1.0F;
    private static float linearStart = 0.0F;
    private static float linearEnd = 1.0F;
    /** The equation and linear range in force when the current fog event began (what 1.16's GL state held before this setup). */
    private static int priorMode = GL_EXP;
    private static float priorStart = 0.0F;
    private static float priorEnd = 1.0F;
    /** Whether a listener set the equation, start or end during the current fog event (those stay over {@link #densityFromEvent}). */
    private static boolean modeSet, startSet, endSet;
    /** True while the fog event is posted, and whether a listener set fog during it. */
    private static boolean inFogEvent;
    private static boolean fogTouched;
    private static boolean installed;

    /** Hooks the fog event (once, from the client runtime): see the class comment. */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, ViewportEvent.RenderFog.class, GlState1165::fogEventStart);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, ViewportEvent.RenderFog.class, GlState1165::fogEventEnd);
        // 1.16.5 set no fog (FogRenderer's density 0, exp2) every frame before rendering (Minecraft.runGameLoop) and at the end of the level
        // (WorldRenderer, before Forge's render-last event); 1.21.1 keeps both calls as setupNoFog, these events follow each of them
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, RenderFrameEvent.Pre.class, e -> {
            noFog();
            ShadeModel1165.reset(); // the last render type of the frame before left GL flat
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                noFog();
                ShadeModel1165.reset(); // the level's last render type left GL flat
            }
        });
        // a 1.16 mod's GLSL reads these as gl_Fog
        org.kylebeep.legacyconnector.core.glsl.LegacyGlFog.source(true, () -> {
            float[] range = linearRange();
            return new org.kylebeep.legacyconnector.core.glsl.LegacyGlFog.Params(range[0], range[1], fogDensity);
        });
        // unit 2 has the lightmap in 1.16, unit 1 the overlay
        org.kylebeep.legacyconnector.core.glsl.LegacyGlCoordinates.source(true, () -> new org.kylebeep.legacyconnector.core.glsl.LegacyGlCoordinates.Current(
                org.kylebeep.legacyconnector.v1_16_5.migrate.GlFixed1165.currentTexCoordS(0), org.kylebeep.legacyconnector.v1_16_5.migrate.GlFixed1165.currentTexCoordT(0),
                org.kylebeep.legacyconnector.v1_16_5.migrate.GlFixed1165.currentTexCoordS(2), org.kylebeep.legacyconnector.v1_16_5.migrate.GlFixed1165.currentTexCoordT(2)));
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
        priorMode = fogMode;
        priorStart = linearStart;
        priorEnd = linearEnd;
        modeSet = startSet = endSet = false;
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

    /** The shader fog range the current state draws: {start, end}. */
    static float[] range() {
        if (fogMode == GL_EXP || fogMode == GL_EXP2) return ExpFogSource.range(fogMode == GL_EXP2, fogDensity);
        return new float[] {linearStart, linearEnd};
    }

    /**
     * 1.16.5's no-fog call ({@code FogRenderer}'s density 0 with exp2, before each frame and after the level): fog in GL state stays switched on
     * where a fog shard asks for it but draws nothing until the next fog setup. The game's own no-fog setup already cleared the shader fog.
     */
    static void noFog() {
        fogMode = GL_EXP2;
        fogDensity = 0.0F;
    }

    /** Puts the state into the fog event being posted, or straight into the shader fog outside it. */
    private static void applyFog() {
        if (inFogEvent) {
            fogTouched = true;
            return;
        }
        float[] range = range();
        RenderSystem.setShaderFogStart(range[0]);
        RenderSystem.setShaderFogEnd(range[1]);
    }

    public static void fogStart(float start) {
        linearStart = start;
        startSet |= inFogEvent;
        applyFog();
    }

    public static void fogEnd(float end) {
        linearEnd = end;
        endSet |= inFogEvent;
        applyFog();
    }

    /** {@code fogDensity(d)}: the density of exponential fog (see the class comment). */
    public static void fogDensity(float density) {
        fogDensity = density;
        if (fogMode == GL_EXP || fogMode == GL_EXP2) applyFog();
    }

    public static void fogMode(int mode) {
        fogMode = mode;
        modeSet |= inFogEvent;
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

    /**
     * A cancelled Forge 36 {@code FogDensity} event: Forge 36's {@code setupFog} then only called {@code fogDensity(density)} and skipped vanilla's
     * water, lava and linear branches (and its {@code RenderFogEvent}), so the equation and linear range stay what GL held before this setup, the
     * previous setup's or whatever a mod set since, including in this event's listeners. What {@link #beginFog} assumed for vanilla is dropped again;
     * with a linear equation the density changes nothing, as in GL.
     */
    static void densityFromEvent(float density) {
        if (!modeSet) fogMode = priorMode;
        if (!startSet) linearStart = priorStart;
        if (!endSet) linearEnd = priorEnd;
        fogDensity = density;
        applyFog();
    }

    /** The GL fog equation in force: {@code GL_LINEAR}, {@link #GL_EXP} or {@link #GL_EXP2} (render thread). */
    public static int fogEquation() {
        return fogMode;
    }

    /** The GL fog density in force (GL's default 1). */
    public static float fogDensityValue() {
        return fogDensity;
    }

    /** GL's linear fog start and end as the legacy code last had them ({@code gl_Fog.start/end}), whichever equation is in force. */
    public static float[] linearRange() {
        return new float[] {linearStart, linearEnd};
    }

    // ------------------------------------------------------------------ attribute stack

    /** {@code pushLightingAttributes()}: 1.16.5's {@code glPushAttrib(GL_ENABLE_BIT | GL_LIGHTING_BIT)}. */
    public static void pushLightingAttributes() {
        GlAttributes1165.push(GlAttributes1165.ENABLE_BIT | GlAttributes1165.LIGHTING_BIT);
    }

    /** {@code pushTextureAttributes()}: 1.16.5's {@code glPushAttrib(GL_ENABLE_BIT | GL_TEXTURE_BIT)}. */
    public static void pushTextureAttributes() {
        GlAttributes1165.push(GlAttributes1165.ENABLE_BIT | GlAttributes1165.TEXTURE_BIT);
    }

    /** {@code popAttributes()}: what the last push saved comes back; an unmatched pop does nothing (GL would raise a stack underflow). */
    public static void popAttributes() {
        GlAttributes1165.pop();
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
        if (ClientArrays1165.drawArrays(mode, first, count)) return; // GL 1.x client-side arrays (ClientArrays1165)
        org.kylebeep.legacyconnector.client.WorldLastDepth.using();
        GL11.glDrawArrays(mode, first, count);
    }

    public static void glBindBuffer(int target, Supplier<Integer> buffer) {
        GlStateManager._glBindBuffer(target, buffer.get());
    }

    /** {@code GlStateManager._multMatrix(buffer)}: sixteen floats in column order, multiplied onto the current matrix as {@code multMatrix} does
     * (any buffer: a heap one too, at its position). */
    public static void multMatrix(java.nio.FloatBuffer matrix) {
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.multMatrix(org.kylebeep.legacyconnector.core.glsl.MatrixBuffers.read(matrix));
    }

    /** {@code setupEndPortalTexGen()}, {@code mulTextureByProjModelView()}: fixed-function texture coordinate generation, gone with 1.17's shaders. */
    public static void noTexGen() {
    }
}
