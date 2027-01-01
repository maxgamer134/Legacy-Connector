package org.kylebeep.legacyconnector.compat;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.renderer.ShaderInstance;
import org.kylebeep.legacyconnector.core.degraded.Degraded;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/**
 * The legacy alpha test and fog of a draw, handed to the Iris shader pack program that draws it. Under a shader pack a legacy draw is made by the pack's
 * program, not by the layer's fixed-function programs, so GL 1.x state reaches it only through the uniforms a pack reads (the OptiFine names Iris
 * provides): {@code alphaTestRef} (Iris also names it {@code iris_currentAlphaTest}), {@code fogMode}, {@code fogStart}, {@code fogEnd},
 * {@code fogDensity}, {@code fogColor}, and Iris's own {@code iris_FogStart/End/Density/Color} of its core-shader programs.
 *
 * <p>How: a legacy render state arms a {@link Source} from its setup to its clear. When a draw is made while one is armed and a pack is in use
 * ({@link IrisState#compatPack}), the values the program uploaded itself are read back after its {@code apply()}, the legacy values written over
 * them, and the program's own values written back right after the draw: uniform values live in the program, so nothing reaches the frame's other draws
 * with it (Iris uploads {@code fogColor} and {@code iris_Fog*} once per frame, the others at every apply). Nothing runs without a pack, or when no
 * legacy state is armed.
 *
 * <p>Alpha: a pack discards {@code alpha < alphaTestRef}, so {@code GL_GEQUAL r} is {@code r}, {@code GL_GREATER r} is the next float above
 * {@code r} (exact in float arithmetic), {@code GL_ALWAYS} is 0 and {@code GL_NEVER} skips the draw: exact for a pack that reads
 * {@code alphaTestRef}. {@code GL_LESS / LEQUAL / EQUAL / NOTEQUAL} have no form there (the pack's discard is fixed-form) and stay the pack's: noted
 * in the degraded report. Iris 1.8.14 also adds a test of its own to each program, {@code alpha > iris_currentAlphaTest}
 * ({@code AlphaTest.toExpression}), and {@code ExtendedShader.apply} sets that uniform to the {@code ShaderKey}'s 1e-4 or 0.1: written over like the
 * pack's, so the legacy reference holds there too. Only a program without that uniform keeps its own cut-off; where it is stricter than the legacy
 * test, fragments between the two are lost, noted as well. Fog: the legacy equation goes to {@code fogMode} as GL's own value ({@code GL_LINEAR}, {@code GL_EXP},
 * {@code GL_EXP2}; 0 = no fog, as Iris writes it), with its range, density and colour. Iris's {@code iris_FogDensity} knows only linear (below 0) and
 * {@code EXP2}: legacy {@code EXP} fog of density {@code k} goes there as {@code EXP2} of density {@code k / sqrt(ln 2)}, so both reach 1/2 at
 * {@code d = ln 2 / k}; the curves differ away from that distance (noted).
 *
 * <p>A pack that declares none of these uniforms hardcodes its own discards and fog (Complementary Reimagined r5.10.1 reads none of
 * {@code alphaTestRef}, {@code fogStart}, {@code fogEnd}, {@code fogDensity}, {@code fogMode}; it reads {@code fogColor}): there the legacy state
 * reaches only Iris's added alpha test, which the report lists as "shader pack does not read the state", not as a loss of the layer.
 */
public final class IrisFixedState {
    private IrisFixedState() {}

    public static final int GL_NEVER = 0x0200, GL_LESS = 0x0201, GL_EQUAL = 0x0202, GL_LEQUAL = 0x0203, GL_GREATER = 0x0204, GL_NOTEQUAL = 0x0205,
            GL_GEQUAL = 0x0206, GL_ALWAYS = 0x0207;
    /** Fog equations as GL names them; {@link #FOG_NONE} is fog switched off. */
    public static final int FOG_NONE = 0, GL_LINEAR = 0x2601, GL_EXP = 0x0800, GL_EXP2 = 0x0801;

    /** The legacy state of the draw, filled by the armed {@link Source}. */
    public static final class State {
        public int alphaFunc = GL_ALWAYS;
        public float alphaRef;
        public int fogMode = FOG_NONE;
        public float fogStart, fogEnd, fogDensity = 1.0F;
        public float fogR, fogG, fogB;
        /** Only the alpha test is the legacy state's: the program keeps the fog the pack gave it. */
        public boolean keepFog;

        void reset() {
            keepFog = false;
            alphaFunc = GL_ALWAYS;
            alphaRef = 0.0F;
            fogMode = FOG_NONE;
            fogStart = fogEnd = 0.0F;
            fogDensity = 1.0F;
            fogR = fogG = fogB = 0.0F;
        }
    }

    /** Fills the state of the draw about to be made, from the legacy GL state at that moment. */
    @FunctionalInterface
    public interface Source {
        void fill(State state);
    }

    private static Source source;
    private static final State STATE = new State();
    private static boolean drawing;

    /** A legacy render state's setup (render thread). */
    public static void arm(Source s) {
        source = s;
    }

    /** Its clear: only the source it armed is dropped. */
    public static void disarm(Source s) {
        if (source == s) source = null;
    }

    public static boolean armed() {
        return source != null;
    }

    private static int readMask;

    /**
     * Which of the uniforms the program of the last legacy draw under a pack declares (bit i = the i-th of alphaTestRef, iris_currentAlphaTest,
     * fogMode, fogStart, fogEnd, fogDensity, fogColor, iris_FogStart, iris_FogEnd, iris_FogDensity, iris_FogColor); for scenarios.
     */
    /** Diagnosis only: what was drawn, each line once. */
    public static java.util.Set<String> probing;

    public static void probe(String line) {
        var all = probing;
        if (all != null && all.size() < 400 && all.add(line)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Probe").info(line);
    }

    public static int readMask() {
        return readMask;
    }

    // uniforms, in this order: the names a pack or Iris's own programs read
    private static final String[] NAMES = {"alphaTestRef", "iris_currentAlphaTest", "fogMode", "fogStart", "fogEnd", "fogDensity", "fogColor",
            "iris_FogStart", "iris_FogEnd", "iris_FogDensity", "iris_FogColor"};
    private static final int ALPHA_REF = 0, IRIS_ALPHA = 1, FOG_MODE = 2, FOG_START = 3, FOG_END = 4, FOG_DENSITY = 5, FOG_COLOR = 6,
            IRIS_START = 7, IRIS_END = 8, IRIS_DENSITY = 9, IRIS_COLOR = 10;
    private static final int[] SIZES = {1, 1, 1, 1, 1, 1, 3, 1, 1, 1, 4};

    private record Program(ShaderInstance shader, int[] locations) {}

    private static final Int2ObjectOpenHashMap<Program> PROGRAMS = new Int2ObjectOpenHashMap<>();
    private static int program;
    private static int[] locations;
    private static final float[][] SAVED = new float[NAMES.length][4];
    private static final int[] SAVED_MODE = new int[1];
    private static final boolean[] WRITTEN = new boolean[NAMES.length];

    /**
     * At the start of a draw ({@code VertexBuffer._drawWithShader}): true when the armed legacy state is {@code GL_NEVER} under a pack, so the draw
     * is skipped, as GL drew nothing.
     */
    public static boolean skipDraw() {
        drawing = false;
        Source s = source;
        if (s == null || !IrisState.compatPack()) return false;
        STATE.reset();
        try {
            s.fill(STATE);
        } catch (RuntimeException e) {
            Degraded.thrown(Degraded.Category.GL_EMULATION, "shader pack", "legacy state for a pack program", e);
            return false;
        }
        boolean never = STATE.alphaFunc == GL_NEVER;
        drawing = !never;
        return never;
    }

    /** After the program's {@code apply()}: the legacy values over the program's own. */
    public static void afterApply(ShaderInstance shader) {
        if (probing != null) {
            var box = new java.nio.ByteBuffer[] {org.lwjgl.BufferUtils.createByteBuffer(4)};
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, box[0]);
            probe("DRAW " + shader.getName() + " armed " + drawing + " shadow " + IrisState.compatShadowPass() + " prog " + GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) + " fbo "
                    + GL11.glGetInteger(0x8CA6) + " blend " + GL11.glIsEnabled(GL11.GL_BLEND) + " depth " + GL11.glIsEnabled(GL11.GL_DEPTH_TEST) + " " + GL11.glGetInteger(GL11.GL_DEPTH_FUNC)
                    + " w " + GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK) + " c " + box[0].get(0) + box[0].get(1) + box[0].get(2) + box[0].get(3) + " cull " + GL11.glIsEnabled(GL11.GL_CULL_FACE)
                    + " tex " + com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(0));
        }
        if (!drawing) return;
        int id = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        if (id <= 0) {
            drawing = false;
            return;
        }
        Program known = PROGRAMS.get(id);
        if (known == null || known.shader != shader) {
            int[] locs = new int[NAMES.length];
            for (int i = 0; i < NAMES.length; i++) locs[i] = GL20.glGetUniformLocation(id, NAMES[i]);
            known = new Program(shader, locs);
            if (PROGRAMS.size() > 512) PROGRAMS.clear(); // a pack reload makes new programs; ids are reused
            PROGRAMS.put(id, known);
        }
        program = id;
        locations = known.locations;
        int mask = 0;
        for (int i = 0; i < NAMES.length; i++) if (known.locations[i] >= 0) mask |= 1 << i;
        readMask = mask;
        java.util.Arrays.fill(WRITTEN, false);
        State s = STATE;
        alpha(s, shader);
        if (!s.keepFog) fog(s);
    }

    /** After the draw, before the program's {@code clear()}: the program's own values back. */
    public static void afterDraw() {
        if (!drawing) return;
        drawing = false;
        int[] locs = locations;
        for (int i = 0; i < NAMES.length; i++) {
            if (!WRITTEN[i]) continue;
            int loc = locs[i];
            if (i == FOG_MODE) GL20.glUniform1i(loc, SAVED_MODE[0]);
            else upload(i, loc, SAVED[i]);
        }
    }

    private static void alpha(State s, ShaderInstance shader) {
        int func = s.alphaFunc;
        float ref = Math.max(0.0F, Math.min(1.0F, s.alphaRef));
        float packRef = packAlphaRef(func, ref); // the reference of "discard alpha < packRef"; NaN = no form
        boolean reads = locations[ALPHA_REF] >= 0 || locations[IRIS_ALPHA] >= 0;
        if (Float.isNaN(packRef)) {
            Degraded.note(Degraded.Category.GL_EMULATION, "shader pack", "alpha test " + funcName(func) + " under a shader pack",
                    () -> "A legacy alpha test " + funcName(func) + " cannot be handed to a shader pack: its discard is fixed-form (alpha < alphaTestRef); the "
                            + "pack's own test draws it (partial)");
            return;
        }
        if (reads) {
            float[] v = {packRef, 0, 0, 0};
            write(ALPHA_REF, v);
            write(IRIS_ALPHA, v);
        } else if (packRef > 0.0F) {
            Degraded.info(Degraded.Category.GL_EMULATION, "shader pack", "shader pack does not read the state: alphaTestRef",
                    () -> "The shader pack " + IrisState.packName() + " declares no alphaTestRef: it hardcodes its own discards (as Complementary Reimagined "
                            + "r5.10.1 does), so a legacy alpha test reaches it only through the test Iris adds (a shader-pack limit, not a layer loss)");
        }
        float own = IrisState.programAlphaTest(); // the program's own cut-off, in force unless its uniform was written over; MAX_VALUE: the per-vertex test
        if (locations[IRIS_ALPHA] < 0 && !Float.isNaN(own) && own > 0.0F && own < 1.0F && own >= packRef) {
            Degraded.note(Degraded.Category.GL_EMULATION, "shader pack", "Iris program cut-off stricter than the legacy alpha test",
                    () -> "This program of the shader pack has a cut-off of its own and no uniform for it (its ShaderKey's " + own
                            + "); a legacy " + funcName(func) + " " + ref + " drawn by it loses the fragments between the two (partial)");
        }
    }

    private static void fog(State s) {
        int[] locs = locations;
        int mode = s.fogMode;
        boolean reads = locs[FOG_MODE] >= 0 || locs[FOG_START] >= 0 || locs[FOG_END] >= 0 || locs[FOG_DENSITY] >= 0 || locs[IRIS_START] >= 0
                || locs[IRIS_DENSITY] >= 0;
        if (!reads && mode != FOG_NONE) {
            Degraded.info(Degraded.Category.GL_EMULATION, "shader pack", "shader pack does not read the state: fog",
                    () -> "The shader pack " + IrisState.packName() + " declares none of fogMode, fogStart, fogEnd, fogDensity: it draws its own fog (as "
                            + "Complementary Reimagined r5.10.1 does), so a legacy fog equation and range cannot reach it (a shader-pack limit, not a layer loss)");
        }
        if (locs[FOG_MODE] >= 0) {
            GL20.glGetUniformiv(program, locs[FOG_MODE], SAVED_MODE);
            WRITTEN[FOG_MODE] = true;
            GL20.glUniform1i(locs[FOG_MODE], mode);
        }
        boolean none = mode == FOG_NONE;
        // no fog: the range out of reach, as the game's "no fog" (FogRenderer.setupNoFog)
        float start = none ? Float.MAX_VALUE : s.fogStart, end = none ? Float.MAX_VALUE : s.fogEnd;
        write(FOG_START, new float[] {start, 0, 0, 0});
        write(FOG_END, new float[] {end, 0, 0, 0});
        write(FOG_DENSITY, new float[] {none ? 0.0F : s.fogDensity, 0, 0, 0});
        write(FOG_COLOR, new float[] {s.fogR, s.fogG, s.fogB, 0});
        write(IRIS_START, new float[] {start, 0, 0, 0});
        write(IRIS_END, new float[] {end, 0, 0, 0});
        if (locs[IRIS_DENSITY] >= 0) {
            float density;
            if (mode == GL_EXP2) density = s.fogDensity;
            else if (mode == GL_EXP) {
                density = exp2Density(s.fogDensity);
                Degraded.info(Degraded.Category.GL_EMULATION, "shader pack", "GL_EXP fog as EXP2 in Iris's fog density",
                        "Iris's iris_FogDensity knows only linear and EXP2 fog: a legacy GL_EXP fog is drawn as EXP2 of density k / sqrt(ln 2), equal at "
                                + "d = ln 2 / k (both 1/2) and different away from that distance (partial)");
            } else density = -1.0F; // linear (Iris: below 0)
            write(IRIS_DENSITY, new float[] {density, 0, 0, 0});
        }
        if (locs[IRIS_COLOR] >= 0) {
            float[] saved = SAVED[IRIS_COLOR];
            GL20.glGetUniformfv(program, locs[IRIS_COLOR], saved);
            WRITTEN[IRIS_COLOR] = true;
            GL20.glUniform4f(locs[IRIS_COLOR], s.fogR, s.fogG, s.fogB, saved[3]);
        }
    }

    /**
     * The EXP2 density that matches GL_EXP fog of density {@code k} where it is half: {@code exp(-k d) = 1/2} at {@code d = ln 2 / k}, and
     * {@code exp(-(k2 d)^2) = 1/2} there gives {@code k2 = sqrt(ln 2) / d = k / sqrt(ln 2)}.
     */
    public static float exp2Density(float k) {
        return (float) (k / Math.sqrt(Math.log(2.0)));
    }

    /** The pack's discard reference ({@code discard alpha < ref}) for a legacy test, NaN where it has no such form; NEVER is a skipped draw. */
    public static float packAlphaRef(int func, float ref) {
        ref = Math.max(0.0F, Math.min(1.0F, ref));
        return switch (func) {
            case GL_ALWAYS -> 0.0F;
            case GL_GEQUAL -> ref;
            case GL_GREATER -> Math.nextUp(ref);
            default -> Float.NaN;
        };
    }

    private static void write(int i, float[] value) {
        int loc = locations[i];
        if (loc < 0) return;
        GL20.glGetUniformfv(program, loc, SAVED[i]);
        WRITTEN[i] = true;
        upload(i, loc, value);
    }

    private static void upload(int i, int loc, float[] v) {
        switch (SIZES[i]) {
            case 1 -> GL20.glUniform1f(loc, v[0]);
            case 3 -> GL20.glUniform3f(loc, v[0], v[1], v[2]);
            default -> GL20.glUniform4f(loc, v[0], v[1], v[2], v[3]);
        }
    }

    private static String funcName(int func) {
        return switch (func) {
            case GL_NEVER -> "GL_NEVER";
            case GL_LESS -> "GL_LESS";
            case GL_EQUAL -> "GL_EQUAL";
            case GL_LEQUAL -> "GL_LEQUAL";
            case GL_GREATER -> "GL_GREATER";
            case GL_NOTEQUAL -> "GL_NOTEQUAL";
            case GL_GEQUAL -> "GL_GEQUAL";
            default -> "GL_ALWAYS";
        };
    }
}
