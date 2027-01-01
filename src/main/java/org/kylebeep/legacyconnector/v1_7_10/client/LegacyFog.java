package org.kylebeep.legacyconnector.v1_7_10.client;

/**
 * Fog parameters legacy fog handlers set with {@code GL11.glFogf}/{@code glFogi} (Biomes O' Plenty's biome fog, planet
 * fog). The modern game has no fixed-function fog: what a handler sets while its fog event runs is captured here and
 * applied to the modern fog of the frame; fog calls at other times change nothing.
 */
public final class LegacyFog {
    public static final int GL_FOG_DENSITY = 0x0B62;
    public static final int GL_FOG_START = 0x0B63;
    public static final int GL_FOG_END = 0x0B64;
    public static final int GL_FOG_MODE = 0x0B65;
    public static final int GL_EXP = 0x0800;
    public static final int GL_EXP2 = 0x0801;
    public static final int GL_FOG_COLOR = 0x0B66;

    private static boolean capturing;
    public static float start;
    public static float end;
    public static float density;
    public static int mode;

    /**
     * Fog a sky renderer set with GL calls itself during the current sky pass (outside a fog event): 1.7.10/1.12 GL kept it for the
     * pass's later fogged draws. The Betweenlands' rift draws the overworld sky into its own buffer under the overworld's fog colour;
     * the frame's fog (the dimension's) turned that sky gray. Cleared when a sky pass begins, so it never outlives the renderer that set it.
     */
    public record SkyFog(float r, float g, float b, float a, float start, float end) {}

    private static float[] skyColor;
    private static float skyStart = Float.NaN;
    private static float skyEnd = Float.NaN;
    private static float skyDensity = Float.NaN;
    private static int skyMode = -1;

    /**
     * Fog legacy code set with GL calls itself outside a fog event, for the world geometry it draws after (see LegacyFixedFunction): mode
     * (fog modes of legacy_ff.fsh: 3 linear, 4 exp, 5 exp2), colour, start, end, density; NaN where it set none (the frame's value then).
     * Quantized: one render type per look. Lives until the outermost legacy render context ends ({@link #resetWorld}): 1.7.10's
     * renderer set its own fog again before the next pass.
     */
    public record WorldFog(int mode, float r, float g, float b, float start, float end, float density) {}

    private static float[] worldColor;
    private static float worldStart = Float.NaN;
    private static float worldEnd = Float.NaN;
    private static float worldDensity = Float.NaN;
    private static int worldMode = -1;
    /** The fog colour a legacy renderer worked out for a view of its own ({@code updateFogColor}), until the outermost legacy context ends. */
    private static float[] viewColor;

    public static void viewColor(float r, float g, float b) {
        viewColor = new float[] {r, g, b, 1.0F};
    }

    /** The colour of the legacy view's fog, or null: the frame's. */
    public static float[] viewColor() {
        return viewColor;
    }

    /** Sets the range the game's fog renderer answers ({@code RenderSystem}'s fog start and end) with the calls 1.12.2's {@code setupFog} made. */
    public static void setRange(float start, float end) {
        boolean exp2 = start == org.kylebeep.legacyconnector.core.glsl.ExpFogSource.MARK_EXP2;
        if ((exp2 || start == org.kylebeep.legacyconnector.core.glsl.ExpFogSource.MARK_EXP) && end > 0.0F) {
            fog(GL_FOG_MODE, exp2 ? GL_EXP2 : GL_EXP);
            worldMode = skyMode; // the view's own density counts, also when the frame's event set the same mode
            fog(GL_FOG_DENSITY, (exp2 ? org.kylebeep.legacyconnector.core.glsl.ExpFogSource.END_EXP2 : org.kylebeep.legacyconnector.core.glsl.ExpFogSource.END_EXP) / end);
            return;
        }
        fog(GL_FOG_MODE, 0x2601); // GL_LINEAR
        fog(GL_FOG_START, start);
        fog(GL_FOG_END, end);
    }

    /** Runs what the game's own renderer draws for legacy code under the fog that code has set ({@link #worldFog}); the frame's fog comes back after. */
    public static void under(Runnable draw) {
        WorldFog own = worldFog();
        if (own == null) {
            draw.run();
            return;
        }
        float start = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart(), end = com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd();
        float[] c = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor().clone();
        var shape = com.mojang.blaze3d.systems.RenderSystem.getShaderFogShape();
        try {
            if (own.mode() == 3) {
                if (!Float.isNaN(own.start())) com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(own.start());
                if (!Float.isNaN(own.end())) com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(own.end());
            } else {
                float[] range = org.kylebeep.legacyconnector.core.glsl.ExpFogSource.range(own.mode() == 5, Float.isNaN(own.density()) ? 1.0F : own.density());
                com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(range[0]);
                com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(range[1]);
                com.mojang.blaze3d.systems.RenderSystem.setShaderFogShape(com.mojang.blaze3d.shaders.FogShape.SPHERE);
            }
            if (!Float.isNaN(own.r())) com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(own.r(), own.g(), own.b(), 1.0F);
            draw.run();
        } finally {
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(start);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(end);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(c[0], c[1], c[2], c[3]);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogShape(shape);
        }
    }

    public static void resetWorld() {
        viewColor = null;
        worldColor = null;
        worldStart = worldEnd = worldDensity = Float.NaN;
        worldMode = -1;
    }

    /** The fog legacy code set for its own world geometry, or null when it set none (the frame's fog applies). */
    public static WorldFog worldFog() {
        float[] c = worldColor;
        int worldMode = LegacyFog.worldMode;
        float worldDensity = LegacyFog.worldDensity;
        if ((worldMode >= 0 || !Float.isNaN(worldDensity) || c != null) && (worldMode < 0 || Float.isNaN(worldDensity)) && frameExp()) {
            // what the code left as it was in the frame's exponential fog
            if (worldMode < 0) worldMode = frameMode();
            if (Float.isNaN(worldDensity)) worldDensity = frameDensity();
        }
        // the density counts in the exponential modes only, and a linear fog of the frame's own range is the frame's fog
        if (c == null && worldMode != GL_EXP && worldMode != GL_EXP2 && Float.isNaN(worldStart) && Float.isNaN(worldEnd)) return null;
        int mode = worldMode == GL_EXP ? 4 : worldMode == GL_EXP2 ? 5 : 3;
        return new WorldFog(mode, c == null ? Float.NaN : q(c[0]), c == null ? Float.NaN : q(c[1]), c == null ? Float.NaN : q(c[2]),
                Float.isNaN(worldStart) ? Float.NaN : Math.round(worldStart * 4.0F) / 4.0F,
                Float.isNaN(worldEnd) ? Float.NaN : Math.round(worldEnd * 4.0F) / 4.0F,
                Float.isNaN(worldDensity) ? Float.NaN : Math.round(worldDensity * 100000.0F) / 100000.0F);
    }

    public static void beginSkyPass() {
        skyColor = null;
        skyStart = skyEnd = skyDensity = Float.NaN;
        skyMode = -1;
    }

    /** Called by the GL11 emulation for {@code glFog(GL_FOG_COLOR, ...)}. */
    public static void color(int pname, java.nio.FloatBuffer params) {
        if (pname != GL_FOG_COLOR || params == null || params.remaining() < 4 || capturing
                || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        int p = params.position();
        skyColor = new float[] {params.get(p), params.get(p + 1), params.get(p + 2), params.get(p + 3)};
        float[] frame = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
        worldColor = skyColor[0] == frame[0] && skyColor[1] == frame[1] && skyColor[2] == frame[2] ? null : skyColor;
    }

    /** The fog a sky renderer set during this pass, or null when it set none (the frame's fog applies). Quantized: one render type per look. */
    public static SkyFog skyFog() {
        float[] c = skyColor;
        if (c == null && Float.isNaN(skyStart) && Float.isNaN(skyEnd) && Float.isNaN(skyDensity)) return null;
        float[] frame = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
        if (c == null) c = frame;
        float start = skyStart, end = skyEnd;
        if ((skyMode == GL_EXP || skyMode == GL_EXP2) && !Float.isNaN(skyDensity)) {
            start = 0.0F;
            end = skyDensity <= 0.0F ? Float.MAX_VALUE : (skyMode == GL_EXP2 ? 2.0F : 3.0F) / skyDensity;
        }
        if (Float.isNaN(start)) start = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart();
        if (Float.isNaN(end)) end = com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd();
        return new SkyFog(q(c[0]), q(c[1]), q(c[2]), q(c[3]), Math.round(start * 2.0F) / 2.0F, Math.round(end * 2.0F) / 2.0F);
    }

    private static float q(float v) {
        return Math.round(Math.max(0.0F, Math.min(1.0F, v)) * 255.0F) / 255.0F;
    }

    private LegacyFog() {}

    /**
     * Whether the frame has the ordinary fog of the distance. Only there the old game's {@code setupFog} posted {@code RenderFogEvent}: inside water or
     * lava and with Blindness it set that fog itself and asked nobody (Darkness, which came later, counts as Blindness here).
     */
    public static boolean ofDistance(net.minecraft.world.level.material.FogType type, net.minecraft.world.entity.Entity viewer) {
        return type == net.minecraft.world.level.material.FogType.NONE && !(viewer instanceof net.minecraft.world.entity.LivingEntity living
                && (living.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || living.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS)));
    }

    public static void begin() {
        capturing = true;
        start = Float.NaN;
        end = Float.NaN;
        density = Float.NaN;
        mode = -1;
    }

    /** The mode and the density the frame's fog events left in GL, as mods read them back during the world: NaN and -1 while none set any. */
    private static float eventDensity = Float.NaN;
    private static int eventMode = -1;

    /** Both old games set the mode before every fog and the density only with an exponential one: a density stays until the next, a mode does not. */
    public static void end() {
        if (capturing) {
            if (!Float.isNaN(density)) {
                eventDensity = density;
                densityGiven = true;
            }
            eventMode = mode;
            eventsRan = true;
        }
        capturing = false;
    }

    /** What the frame's fog is made of until {@link #settled}: the density inside a mod's fluid, and what its events said. */
    private static float fluidDensity = Float.NaN;
    private static boolean densityGiven, eventsRan;

    /** The viewer is in a mod's fluid: {@code setupFog} set exponential fog of this density, which GL kept after the world was drawn. */
    public static void inFluid(float value) {
        fluidDensity = value;
    }

    /** After all of the fog event, which comes for every fog the game sets: what GL is left with. */
    public static void settled(net.neoforged.neoforge.client.event.ViewportEvent.RenderFog e) {
        if (Float.isNaN(fluidDensity)) fluidDensity = ofTheGame(e.getType(), e.getCamera().getEntity());
        settle();
    }

    /** The density both old games set inside water and lava, NaN for any other fog; the blind had the blindness' fog, which came first. */
    private static float ofTheGame(net.minecraft.world.level.material.FogType type, net.minecraft.world.entity.Entity viewer) {
        boolean water = type == net.minecraft.world.level.material.FogType.WATER;
        if (!water && type != net.minecraft.world.level.material.FogType.LAVA) return Float.NaN;
        if (!(viewer instanceof net.minecraft.world.entity.LivingEntity living)) return water ? 0.1F : 2.0F;
        if (living.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || living.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS)) return Float.NaN;
        return water ? waterDensity(living.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING),
                living.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.OXYGEN_BONUS), org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10")) : 2.0F;
    }

    /** With Water Breathing 1.7.10 set 0.05 and 1.12.2 0.01; with mods of both it is 1.7.10's. */
    static float waterDensity(boolean waterBreathing, double respiration, boolean is1710) {
        return waterBreathing ? is1710 ? 0.05F : 0.01F : Math.max(0.0F, 0.1F - (float) respiration * 0.03F);
    }

    static void settle() {
        if (!Float.isNaN(fluidDensity)) {
            if (!densityGiven) {
                eventDensity = fluidDensity;
                eventMode = GL_EXP;
            }
        } else if (!eventsRan) {
            eventMode = -1;
        }
        fluidDensity = Float.NaN;
        densityGiven = eventsRan = false;
    }

    /** The density of the frame's exponential fog, given by the FogDensity event (both old games handed it to GL). */
    public static void setExpDensity(net.neoforged.neoforge.client.event.ViewportEvent.RenderFog e, float value) {
        density = value;
        setExp(e, value);
    }

    /** What {@code glGet} answers for a fog parameter: the legacy code's own, else the frame's (linear with GL's density of 1, exponential inside a fluid or by an event). */
    static float current(int pname) {
        float own = switch (pname) {
            case GL_FOG_START -> capturing ? start : worldStart;
            case GL_FOG_END -> capturing ? end : worldEnd;
            case GL_FOG_DENSITY -> capturing ? density : worldDensity;
            default -> (capturing ? mode : worldMode) < 0 ? Float.NaN : capturing ? mode : worldMode;
        };
        if (!Float.isNaN(own)) return own;
        boolean frame = com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread(); // a chunk being built elsewhere: GL's own defaults
        return switch (pname) {
            case GL_FOG_START -> frame ? com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart() : 0.0F;
            case GL_FOG_END -> frame ? com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd() : 1.0F;
            case GL_FOG_DENSITY -> frame ? frameDensity() : 1.0F;
            default -> frame ? frameMode() : 0x2601; // GL_LINEAR
        };
    }

    /** The mode of the frame's fog: exponential inside a fluid, whose range is marked for it ({@link #setExp}), else what the frame's events left. */
    private static int frameMode() {
        float start = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart();
        return start == org.kylebeep.legacyconnector.core.glsl.ExpFogSource.MARK_EXP ? GL_EXP : start == org.kylebeep.legacyconnector.core.glsl.ExpFogSource.MARK_EXP2 ? GL_EXP2 : eventMode >= 0 ? eventMode : 0x2601;
    }

    private static boolean frameExp() {
        float start = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart();
        return start == org.kylebeep.legacyconnector.core.glsl.ExpFogSource.MARK_EXP || start == org.kylebeep.legacyconnector.core.glsl.ExpFogSource.MARK_EXP2;
    }

    /** The density of the frame's exponential fog, which its range stands for; outside one the last density an event gave, GL's own of 1 before any. */
    private static float frameDensity() {
        if (!frameExp()) return Float.isNaN(eventDensity) ? 1.0F : eventDensity;
        float ranged = (frameMode() == GL_EXP2 ? org.kylebeep.legacyconnector.core.glsl.ExpFogSource.END_EXP2 : org.kylebeep.legacyconnector.core.glsl.ExpFogSource.END_EXP) / com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd();
        return Math.abs(eventDensity - ranged) < ranged * 1.0E-4F ? eventDensity : ranged; // without the rounding
    }

    public static final int GL_COLOR_CLEAR_VALUE = 0x0C22;
    private static float[] clearColor;

    /**
     * GL's clear colour as the old game left it: the frame's fog colour, or what legacy code set since. The modern game clears its other targets with black in
     * between, so the real value says nothing.
     */
    public static void keepClearColor(float red, float green, float blue, float alpha) {
        clearColor = new float[] {red, green, blue, alpha};
    }

    /** {@code EntityRenderer.updateFogColor} ended with {@code glClearColor} of the frame's fog colour in both games; sky renderers read it back. */
    public static void keepFogColor(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor e) {
        keepClearColor(e.getRed(), e.getGreen(), e.getBlue(), 0.0F);
    }

    /** The kept clear colour, or null before any was set. */
    public static float[] clearColor() {
        return clearColor;
    }

    /** {@code glGetFloat(GL_FOG_COLOR, buffer)}. */
    public static void currentColor(java.nio.FloatBuffer params) {
        if (worldColor == null && !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        float[] c = worldColor != null ? worldColor : com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
        for (int i = 0; i < 4 && i < params.remaining(); i++) params.put(params.position() + i, c[i]);
    }

    /** Called by the GL11 emulation for {@code glFogf} and {@code glFogi}. */
    public static void fog(int pname, float value) {
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        if (!capturing) {
            switch (pname) {
                // the frame's own value put back (read with glGet before): the frame's fog again
                case GL_FOG_START -> {
                    skyStart = value;
                    worldStart = value == com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart() ? Float.NaN : value;
                }
                case GL_FOG_END -> {
                    skyEnd = value;
                    worldEnd = value == com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd() ? Float.NaN : value;
                }
                case GL_FOG_DENSITY -> {
                    skyDensity = value;
                    worldDensity = frameExp() && value == frameDensity() ? Float.NaN : value;
                }
                case GL_FOG_MODE -> {
                    skyMode = (int) value;
                    worldMode = (frameExp() || eventMode >= 0) && skyMode == frameMode() ? -1 : skyMode;
                }
                default -> {
                }
            }
            return;
        }
        switch (pname) {
            case GL_FOG_START -> start = value;
            case GL_FOG_END -> end = value;
            case GL_FOG_DENSITY -> density = value;
            case GL_FOG_MODE -> mode = (int) value;
            default -> {
            }
        }
    }

    /**
     * The shader fog {start, end} of the exponential fog the running fog event sets: GL_EXP2 when its handler asked for that, else GL_EXP (what
     * 1.7.10's and 1.12.2's setupFog use inside water, lava and clouds). The start is marked, so the fog functions of the shaders draw GL's own
     * equation, which fogs what is near far more than a straight line to the same end ({@link org.kylebeep.legacyconnector.core.glsl.ExpFogSource}).
     */
    public static float[] expRange(float density) {
        return org.kylebeep.legacyconnector.core.glsl.ExpFogSource.range(mode == GL_EXP2, density);
    }

    /** {@link #expRange} as the fog of a fog event, measured around the camera as GL's eye-radial fog distance is. */
    public static void setExp(net.neoforged.neoforge.client.event.ViewportEvent.RenderFog e, float density) {
        float[] range = expRange(density);
        e.setNearPlaneDistance(range[0]);
        e.setFarPlaneDistance(range[1]);
        e.setFogShape(com.mojang.blaze3d.shaders.FogShape.SPHERE);
    }
}
