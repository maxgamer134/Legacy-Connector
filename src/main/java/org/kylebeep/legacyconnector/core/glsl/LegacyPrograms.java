package org.kylebeep.legacyconnector.core.glsl;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The shader objects and programs legacy mods create ({@code GL20}, {@code ARBShaderObjects}, 1.7.10's and 1.12.2's
 * {@code OpenGlHelper}), kept as virtual objects so they can be made on any thread and survive without a driver call: their ids never
 * reach the driver. A program links by translating its stages (see {@link GlslTranslator}); the real GL program is made lazily, on the
 * render thread, for the vertex format a draw uses ({@link LegacyProgramShader}), so a failing translation or compilation only leaves
 * that program unshaded (the draw uses the game's own shader), never throws and is logged once.
 *
 * <p>Uniform locations are virtual too (indices into the program's table); values the mod sets are kept and uploaded to the real program
 * whenever a draw applies it. Changing a uniform while geometry drawn with the program is still batched draws that geometry first
 * ({@link org.kylebeep.legacyconnector.v1_7_10.client.RenderContext#flushPending}), as immediate-mode GL drew it at once.
 */
public final class LegacyPrograms {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Shaders");

    public static final int VERTEX_SHADER = 35633, FRAGMENT_SHADER = 35632;
    static final int DELETE_STATUS = 35712, COMPILE_STATUS = 35713, LINK_STATUS = 35714, VALIDATE_STATUS = 35715, INFO_LOG_LENGTH = 35716,
            ATTACHED_SHADERS = 35717, ACTIVE_UNIFORMS = 35718, ACTIVE_UNIFORM_MAX_LENGTH = 35719, SHADER_SOURCE_LENGTH = 35720,
            ACTIVE_ATTRIBUTES = 35721, SHADER_TYPE = 35663, OBJECT_SUBTYPE_ARB = 35663;

    private static final AtomicInteger NEXT = new AtomicInteger(0x20000000);
    private static final Map<Integer, Shader> SHADERS = new ConcurrentHashMap<>();
    private static final Map<Integer, Program> PROGRAMS = new ConcurrentHashMap<>();
    private static volatile Program current;
    private static final AtomicInteger FAILURES = new AtomicInteger();

    private LegacyPrograms() {}

    /** {@code render.legacyShaders}: programs run. */
    public static boolean enabled() {
        return LegacyConfig.renderLegacyShaders();
    }

    // ------------------------------------------------------------------ objects

    static final class Shader {
        final int id;
        final int type;
        volatile String source = "";
        volatile boolean compiled;
        volatile String log = "";
        volatile boolean deleted;

        Shader(int id, int type) {
            this.id = id;
            this.type = type;
        }
    }

    /** A uniform value the mod set (float / int vector or matrix). */
    static final class Val {
        final String name;
        final int kind; // 0 float, 1 int, 2 matrix
        final int n;    // components (matrix: dimension)
        final boolean transpose;
        final float[] f;
        final int[] i;

        Val(String name, int kind, int n, boolean transpose, float[] f, int[] i) {
            this.name = name;
            this.kind = kind;
            this.n = n;
            this.transpose = transpose;
            this.f = f;
            this.i = i;
        }

        boolean same(Val o) {
            return o != null && kind == o.kind && n == o.n && transpose == o.transpose && java.util.Arrays.equals(f, o.f)
                    && java.util.Arrays.equals(i, o.i);
        }
    }

    public static final class Program {
        final int id;
        final List<Shader> attached = new ArrayList<>();
        volatile boolean linked;
        volatile boolean usable; // linked and translated: draws may use it
        volatile boolean failedLater;
        volatile String log = "";
        volatile GlslTranslator.Linked translated;
        /** The translation {@link #readsTexture} was answered for, and the answer. */
        private GlslTranslator.Linked readsTextureOf;
        private boolean readsTexture;
        volatile boolean deleted;
        volatile boolean geometryPending;
        /** Made by a 1.16+ mod through the game's program classes: its draws go through {@code BufferUploader} while it is bound. */
        volatile boolean drawsThroughUploader;
        final Map<String, Integer> locations = new HashMap<>();
        final List<String> locationNames = new ArrayList<>();
        final Map<String, GlslTranslator.UniformDecl> declared = new HashMap<>();
        final Map<Integer, Val> values = new ConcurrentHashMap<>();
        /** Counts changes of {@link #values}, raised after the change: a shader that sent this version has nothing new to send. */
        final java.util.concurrent.atomic.AtomicInteger valuesVersion = new java.util.concurrent.atomic.AtomicInteger();
        /** Answers of {@link #uniformLocation} since the last link, -1 included: mods ask by name before every draw. */
        final Map<String, Integer> asked = new ConcurrentHashMap<>();
        final Map<String, Integer> attribBindings = new HashMap<>();
        final Map<String, Integer> userAttribLocations = new HashMap<>();
        final Map<VertexFormat, LegacyProgramShader> instances = new HashMap<>();
        final String label;
        /** The legacy class that created it (the first caller outside the layer), for the census report. */
        String owner = "?";

        Program(int id) {
            this.id = id;
            this.label = "legacy program " + id;
        }

        public int id() {
            return id;
        }

        public boolean usable() {
            return usable && !failedLater;
        }

        /** Whether the program has no fragment stage of its own, so that the fixed one draws, which does ask for {@code GL_TEXTURE_2D}. */
        public boolean fixedFragment() {
            GlslTranslator.Linked l = translated;
            return l != null && l.fixedFragment();
        }

        /** Whether it reads more than the place and colour of a corner: texture or lightmap coordinates, the normal, or a texture. */
        boolean readsTexture() {
            GlslTranslator.Linked l = translated;
            if (l != readsTextureOf) {
                readsTexture = l != null && (l.vertex().contains("in vec2 UV0;") || l.vertex().contains("in ivec2 UV2;") || l.vertex().contains("in vec3 Normal;")
                        || l.usesSampler0() || l.uniforms().stream().anyMatch(GlslTranslator.UniformDecl::isSampler));
                readsTextureOf = l;
            }
            return readsTexture;
        }

        synchronized int locationFor(String asked) {
            // GL gives an array and its first element one location
            String name = asked.endsWith("[0]") ? asked.substring(0, asked.length() - 3) : asked;
            Integer l = locations.get(name);
            if (l != null) return l;
            int loc = locationNames.size();
            locationNames.add(name);
            locations.put(name, loc);
            return loc;
        }
    }

    // ------------------------------------------------------------------ shaders

    public static int createShader(int type) {
        int id = NEXT.getAndIncrement();
        SHADERS.put(id, new Shader(id, type));
        return id;
    }

    public static void shaderSource(int id, CharSequence source) {
        Shader s = SHADERS.get(id);
        if (s != null) s.source = source == null ? "" : source.toString();
    }

    public static void compileShader(int id) {
        Shader s = SHADERS.get(id);
        if (s == null) return;
        if (!enabled()) {
            s.compiled = true;
            return;
        }
        try {
            if (s.type == VERTEX_SHADER) GlslTranslator.link(s.source, null);
            else if (s.type == FRAGMENT_SHADER) GlslTranslator.link(null, s.source);
            else throw new GlslTranslator.GlslException("shader type " + s.type + " is not supported (only vertex and fragment shaders)");
            s.compiled = true;
            s.log = "";
        } catch (GlslTranslator.GlslException e) {
            s.compiled = false;
            s.log = e.getMessage() + "\n";
            warn("shader " + id + " does not translate: " + e.getMessage());
        }
    }

    public static boolean isShader(int id) {
        return SHADERS.containsKey(id);
    }

    /** Parameter of a shader or a program object (one id space). */
    public static int objectParam(int id, int pname) {
        return SHADERS.containsKey(id) ? shaderParam(id, pname) : programParam(id, pname);
    }

    public static String objectLog(int id) {
        return SHADERS.containsKey(id) ? shaderLog(id) : programLog(id);
    }

    public static int shaderParam(int id, int pname) {
        Shader s = SHADERS.get(id);
        if (s == null) return switch (pname) {
            case COMPILE_STATUS, LINK_STATUS, VALIDATE_STATUS -> 1;
            default -> 0;
        };
        return switch (pname) {
            case COMPILE_STATUS -> s.compiled ? 1 : 0;
            case DELETE_STATUS -> s.deleted ? 1 : 0;
            case SHADER_TYPE -> s.type;
            case INFO_LOG_LENGTH -> s.log.isEmpty() ? 0 : s.log.length() + 1;
            case SHADER_SOURCE_LENGTH -> s.source.length() + 1;
            default -> 0;
        };
    }

    public static String shaderLog(int id) {
        Shader s = SHADERS.get(id);
        return s == null ? "" : s.log;
    }

    public static void deleteShader(int id) {
        Shader s = SHADERS.get(id);
        if (s != null) {
            s.deleted = true;
            dropDeleted(s); // a shader still attached stays until the last program lets go of it, as in GL
        }
    }

    /** Forgets a shader (its source and log) that is deleted and attached to no program. */
    private static void dropDeleted(Shader s) {
        if (!s.deleted) return;
        for (Program p : PROGRAMS.values()) {
            synchronized (p) {
                if (p.attached.contains(s)) return;
            }
        }
        SHADERS.remove(s.id);
    }

    // ------------------------------------------------------------------ programs

    public static int createProgram() {
        int id = NEXT.getAndIncrement();
        Program p = new Program(id);
        p.owner = StackWalker.getInstance().walk(f -> f.map(StackWalker.StackFrame::getClassName)
                .filter(c -> !c.startsWith("org.kylebeep.legacyconnector.") && !c.startsWith("legacyconnector.")).findFirst().orElse("?"));
        PROGRAMS.put(id, p);
        return id;
    }

    /**
     * The shader census: makes the real program of every program legacy code has linked so far, for each vertex format it can be drawn with, and
     * writes one line per program (OK or FAILED, the class that made it, its shaders' first lines) to {@code report}, with the log and the
     * translated source of each failure. Render thread. Returns the summary line.
     */
    public static String census(java.nio.file.Path report) {
        RenderSystem.assertOnRenderThread();
        int ok = 0, failed = 0, unlinked = 0;
        StringBuilder out = new StringBuilder(), fails = new StringBuilder();
        List<Program> all = new ArrayList<>(PROGRAMS.values());
        all.sort(java.util.Comparator.comparingInt(p -> p.id));
        for (Program p : all) {
            if (!p.linked && p.log.isEmpty()) {
                unlinked++;
                continue;
            }
            boolean good = p.usable();
            for (VertexFormat f : new VertexFormat[] {DefaultVertexFormat.NEW_ENTITY, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, DefaultVertexFormat.BLOCK}) {
                good = good && shaderFor(p, f) != null;
            }
            StringBuilder heads = new StringBuilder();
            for (Shader sh : p.attached) {
                String first = sh.source.strip().lines().filter(l -> !l.isBlank() && !l.startsWith("#version")).findFirst().orElse("");
                heads.append(sh.type == VERTEX_SHADER ? " vs[" : sh.type == FRAGMENT_SHADER ? " fs[" : " other[")
                        .append(Integer.toHexString(sh.source.hashCode())).append(' ').append(first.length() > 60 ? first.substring(0, 60) : first).append(']');
            }
            out.append(good ? "OK     " : "FAILED ").append(Integer.toHexString(p.id)).append(' ').append(p.owner).append(heads).append('\n');
            if (good) {
                ok++;
                continue;
            }
            failed++;
            fails.append("---- ").append(Integer.toHexString(p.id)).append(' ').append(p.owner).append('\n').append(p.log).append('\n');
            if (p.translated != null) fails.append(p.translated.vertex()).append("\n----\n").append(p.translated.fragment()).append('\n');
        }
        String summary = "GLSL CENSUS: " + (ok + failed) + " legacy programs linked, " + ok + " ok, " + failed + " failed"
                + (unlinked > 0 ? " (" + unlinked + " created but never linked by the mod)" : "");
        try {
            java.nio.file.Files.createDirectories(report.toAbsolutePath().getParent());
            java.nio.file.Files.writeString(report, summary + "\n\n" + out + (fails.length() > 0 ? "\nFailures\n" + fails : ""));
        } catch (java.io.IOException e) {
            LOG.warn("Cannot write {}", report, e);
        }
        LOG.info("{} (report: {})", summary, report);
        return summary;
    }

    public static void attach(int program, int shader) {
        Program p = PROGRAMS.get(program);
        Shader s = SHADERS.get(shader);
        if (p == null || s == null) return;
        synchronized (p) {
            if (!p.attached.contains(s)) p.attached.add(s);
        }
    }

    public static void detach(int program, int shader) {
        Program p = PROGRAMS.get(program);
        Shader s = SHADERS.get(shader);
        if (p == null || s == null) return;
        synchronized (p) {
            p.attached.remove(s);
        }
        dropDeleted(s);
    }

    public static void link(int program) {
        Program p = PROGRAMS.get(program);
        if (p == null) return;
        if (RenderSystem.isOnRenderThread()) beforeStateChange(p); // geometry drawn with the old link draws before it is replaced
        synchronized (p) {
            p.usable = false;
            p.failedLater = false;
            p.translated = null;
            p.log = "";
            p.locations.clear();
            p.locationNames.clear();
            p.declared.clear();
            p.values.clear();
            p.valuesVersion.incrementAndGet();
            p.asked.clear();
            p.userAttribLocations.clear();
            closeInstances(p);
            if (!enabled()) {
                p.linked = true;
                return;
            }
            Shader vs = null, fs = null;
            for (Shader s : p.attached) {
                if (s.type == VERTEX_SHADER) {
                    if (vs != null) {
                        fail(p, "more than one vertex shader attached");
                        return;
                    }
                    vs = s;
                } else if (s.type == FRAGMENT_SHADER) {
                    if (fs != null) {
                        fail(p, "more than one fragment shader attached");
                        return;
                    }
                    fs = s;
                } else {
                    fail(p, "shader type " + s.type + " is not supported (only vertex and fragment shaders)");
                    return;
                }
            }
            if (vs == null && fs == null) {
                fail(p, "no shaders attached");
                return;
            }
            try {
                GlslTranslator.Linked l = GlslTranslator.link(vs == null ? null : vs.source, fs == null ? null : fs.source);
                p.translated = l;
                for (GlslTranslator.UniformDecl u : l.uniforms()) p.declared.put(u.name(), u);
                int idx = 0;
                for (String a : l.userAttributes()) p.userAttribLocations.put(a, p.attribBindings.getOrDefault(a, 8 + idx++));
                p.linked = true;
            } catch (GlslTranslator.GlslException e) {
                fail(p, e.getMessage());
                return;
            }
        }
        // verify against the driver now when this is the render thread (the mod reads the link status); else the first draw does
        if (RenderSystem.isOnRenderThread() && glReady()) {
            try {
                shaderFor(p, DefaultVertexFormat.NEW_ENTITY);
            } catch (RuntimeException | LinkageError e) {
                fail(p, String.valueOf(e.getMessage()));
                return;
            }
        }
        p.usable = !p.failedLater;
        if (p.usable) LOG.debug("{} translated ({} uniforms)", p.label, p.declared.size());
    }

    /** A draw with {@code p} threw while its shader was set up: the program stays unshaded from now on, logged once. */
    static void noteDrawFailure(Program p, Throwable e) {
        if (!p.failedLater) {
            p.failedLater = true;
            warn(p.label + " failed while drawing and stays unshaded: " + e);
        }
    }

    private static void fail(Program p, String why) {
        p.linked = false;
        p.usable = false;
        p.log = why + "\n";
        warn(p.label + " is not used: " + why);
    }

    private static void warn(String message) {
        org.kylebeep.legacyconnector.core.degraded.Ledgers.count(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.SHADER, "(legacy shader programs)",
                message.length() > 200 ? message.substring(0, 200) : message, 1);
        int n = FAILURES.incrementAndGet();
        if (n <= 40) LOG.warn("{}{}", message, n == 40 ? " (further shader problems are not logged)" : "");
    }

    private static boolean glReady() {
        try {
            return net.minecraft.client.Minecraft.getInstance() != null && net.minecraft.client.Minecraft.getInstance().getWindow() != null
                    && org.lwjgl.opengl.GL.getCapabilities() != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static int programParam(int id, int pname) {
        Program p = PROGRAMS.get(id);
        if (p == null) return switch (pname) {
            case LINK_STATUS, VALIDATE_STATUS, COMPILE_STATUS -> 1;
            default -> 0;
        };
        return switch (pname) {
            case LINK_STATUS, VALIDATE_STATUS -> p.linked && (p.usable || !enabled() || p.translated != null && !p.failedLater) ? 1 : 0;
            case DELETE_STATUS -> p.deleted ? 1 : 0;
            case ATTACHED_SHADERS -> p.attached.size();
            case INFO_LOG_LENGTH -> p.log.isEmpty() ? 0 : p.log.length() + 1;
            case ACTIVE_UNIFORMS -> p.declared.size();
            case ACTIVE_UNIFORM_MAX_LENGTH -> 64;
            case ACTIVE_ATTRIBUTES -> p.userAttribLocations.size();
            default -> 0;
        };
    }

    public static String programLog(int id) {
        Program p = PROGRAMS.get(id);
        return p == null ? "" : p.log;
    }

    public static void deleteProgram(int id) {
        Program p = PROGRAMS.get(id);
        if (p == null) return;
        if (RenderSystem.isOnRenderThread()) beforeStateChange(p); // its pending geometry draws with it, before its shaders close
        p.deleted = true;
        if (current == p) current = null;
        closeInstances(p);
        PROGRAMS.remove(id);
        List<Shader> held;
        synchronized (p) {
            held = new ArrayList<>(p.attached);
        }
        held.forEach(LegacyPrograms::dropDeleted);
    }

    private static void closeInstances(Program p) {
        LegacyProgramTypes.forget(p.id);
        List<LegacyProgramShader> old;
        synchronized (p) {
            old = new ArrayList<>(p.instances.values());
            p.instances.clear();
        }
        if (old.isEmpty()) return;
        Runnable close = () -> {
            for (LegacyProgramShader s : old) {
                try {
                    s.close();
                } catch (RuntimeException e) {
                    // already gone
                }
            }
        };
        if (RenderSystem.isOnRenderThread()) close.run();
        else RenderSystem.recordRenderCall(close::run);
    }

    // ------------------------------------------------------------------ use

    /** glUseProgram. Only the render thread has a current program (loading threads set programs up but draw nothing). */
    public static void use(int id) {
        if (!RenderSystem.isOnRenderThread()) return;
        Program p = id == 0 ? null : PROGRAMS.get(id);
        // a legacy draw is immediate: geometry drawn with the program bound so far is drawn before another program (or none) is bound,
        // while its uniforms and texture units still hold what the draw saw
        Program old = current;
        if (old != p) org.kylebeep.legacyconnector.v1_7_10.client.GuiHold.settle(); // drawn without a program, or with the one before
        if (old != null && old != p) beforeStateChange(old);
        current = p;
    }

    /** Whether {@code id} is one of the virtual programs. */
    public static boolean isProgram(int id) {
        return id != 0 && PROGRAMS.containsKey(id);
    }

    /**
     * Marks a program whose draws are the game's own ({@code BufferUploader.drawWithShader}) rather than the legacy emulation's: a 1.16 mod binds it in
     * its render type's setup and draws through the render type, so the draw itself has to pick the program's shader ({@link #shaderForUploaderDraw}).
     */
    public static void drawsThroughBufferUploader(int id) {
        Program p = PROGRAMS.get(id);
        if (p != null) p.drawsThroughUploader = true;
    }

    /**
     * Whether the vertex stage of program {@code id} reads its vertices only through attributes the mod declared (and points itself), not GL's own
     * ({@code gl_Vertex}, {@code ftransform()}): such a program draws a kept buffer as it is, no vertex format of the game fits it. Also true for a
     * program the translator could not read, which only the driver knows.
     */
    public static boolean readsOwnVertices(int id) {
        Program p = PROGRAMS.get(id);
        if (p == null) return true;
        return readsOwnVertices(p.translated);
    }

    static boolean readsOwnVertices(GlslTranslator.Linked l) {
        if (l == null) return true;
        if (l.fixedVertex()) return false;
        return l.userAttributes().contains("Position") || !l.vertex().contains("in vec3 Position;");
    }

    /** The shader a {@code BufferUploader} draw of {@code format} uses because such a program is bound now (render thread), or null. */
    public static LegacyProgramShader shaderForUploaderDraw(VertexFormat format) {
        Program p = currentUsable();
        if (p == null || !p.drawsThroughUploader || format == null) return null;
        // not into Iris's shadow map (as LegacyProgramTypes)
        if (org.kylebeep.legacyconnector.compat.IrisState.compatShadowPass()) return null;
        try {
            LegacyProgramShader s = shaderFor(p, format);
            if (s != null) s.alphaRef(-1.0F);
            return s;
        } catch (RuntimeException | LinkageError e) {
            noteDrawFailure(p, e);
            return null;
        }
    }

    /** The mod program bound now when draws should use it, else null. */
    public static Program currentUsable() {
        Program p = current;
        return p != null && p.usable() ? p : null;
    }

    /**
     * The program geometry is drawn with now when it reads coordinates, normals or a texture, else null. GL gave a program all of these whether
     * {@code GL_TEXTURE_2D} was on or not: only the fixed fragment stage asks for that switch.
     */
    public static Program currentReadingTexture() {
        Program p = currentUsable();
        return p != null && p.readsTexture() && !org.kylebeep.legacyconnector.compat.IrisState.compatShadowPass() ? p : null;
    }

    /** Whether a vertex stage of a mod's own gets the corners drawn now. */
    public static boolean ownVertexStage() {
        Program p = currentUsable();
        if (p == null) return false;
        GlslTranslator.Linked l = p.translated;
        return l != null && !l.fixedVertex() && !org.kylebeep.legacyconnector.compat.IrisState.compatShadowPass();
    }

    public static boolean anyCurrent() {
        return current != null;
    }

    /** The program id bound now (glGetInteger(GL_CURRENT_PROGRAM)). */
    public static int currentId() {
        Program p = current;
        return p == null ? 0 : p.id;
    }

    /** Marks that geometry was started with {@code p}: a later uniform change draws that geometry first. */
    public static void geometryWith(Program p) {
        p.geometryPending = true;
    }

    /** Fixed-function state a bound program reads changes: geometry batched with the old state is drawn first. */
    public static void stateAboutToChange() {
        Program p = current;
        if (p != null) beforeStateChange(p);
    }

    private static void beforeStateChange(Program p) {
        if (p.geometryPending) {
            p.geometryPending = false;
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.flushPending();
        }
    }

    // ------------------------------------------------------------------ uniforms

    /** The virtual location of a uniform, or -1 when the linked program has no such uniform. */
    public static int uniformLocation(int program, CharSequence nameSeq) {
        Program p = PROGRAMS.get(program);
        if (p == null || nameSeq == null || !p.linked || !enabled()) return -1;
        String name = nameSeq.toString();
        Integer known = p.asked.get(name);
        if (known != null) return known;
        synchronized (p) { // not while link() replaces the answers
            int location = findLocation(p, name);
            p.asked.put(name, location);
            return location;
        }
    }

    private static int findLocation(Program p, String name) {
        if (name.startsWith("gl_") || name.startsWith("lc_")) return -1;
        int end = name.length();
        for (int k = 0; k < name.length(); k++) {
            char c = name.charAt(k);
            if (c == '[' || c == '.') {
                end = k;
                break;
            }
        }
        if (!p.declared.containsKey(name.substring(0, end))) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.count(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.SHADER,
                    "(legacy shader programs)", p.label + ": uniform '" + name + "' does not exist after translation (location -1)", 1);
            return -1;
        }
        return p.locationFor(name);
    }

    public static int attribLocation(int program, CharSequence name) {
        Program p = PROGRAMS.get(program);
        if (p == null || name == null) return -1;
        Integer l = p.userAttribLocations.get(name.toString());
        return l == null ? -1 : l;
    }

    public static void bindAttrib(int program, int index, CharSequence name) {
        Program p = PROGRAMS.get(program);
        if (p != null && name != null) p.attribBindings.put(name.toString(), index);
    }

    /** The name of the index-th active uniform (arrays as {@code name[0]}), "" when out of range. */
    public static String activeUniformName(int program, int index) {
        Program p = PROGRAMS.get(program);
        if (p == null || p.translated == null) return "";
        List<GlslTranslator.UniformDecl> u = p.translated.uniforms();
        if (index < 0 || index >= u.size()) return "";
        GlslTranslator.UniformDecl d = u.get(index);
        return d.arraySize() > 0 ? d.name() + "[0]" : d.name();
    }

    public static int activeUniformSize(int program, int index) {
        Program p = PROGRAMS.get(program);
        if (p == null || p.translated == null) return 1;
        List<GlslTranslator.UniformDecl> u = p.translated.uniforms();
        return index >= 0 && index < u.size() ? Math.max(1, u.get(index).arraySize()) : 1;
    }

    public static int activeUniformType(int program, int index) {
        Program p = PROGRAMS.get(program);
        if (p == null || p.translated == null) return 5126;
        List<GlslTranslator.UniformDecl> u = p.translated.uniforms();
        return index >= 0 && index < u.size() ? glType(u.get(index).type()) : 5126;
    }

    private static int glType(String t) {
        return switch (t) {
            case "float" -> 5126;
            case "vec2" -> 35664;
            case "vec3" -> 35665;
            case "vec4" -> 35666;
            case "int" -> 5124;
            case "ivec2" -> 35667;
            case "ivec3" -> 35668;
            case "ivec4" -> 35669;
            case "bool" -> 35670;
            case "mat2" -> 35674;
            case "mat3" -> 35675;
            case "mat4" -> 35676;
            case "sampler1D" -> 35677;
            case "sampler2D" -> 35678;
            case "sampler3D" -> 35679;
            case "samplerCube" -> 35680;
            case "sampler2DShadow" -> 35682;
            default -> 5126;
        };
    }

    private static void setValue(int location, Val template, int count, int stride) {
        Program p = current;
        if (p == null || template == null) return;
        // most calls repeat the value of the frame before
        if (count == 1 && template.same(p.values.get(location))) return;
        String name;
        synchronized (p) {
            if (location < 0 || location >= p.locationNames.size()) return;
            name = p.locationNames.get(location);
        }
        // elements of an array uniform: location of "name" then "name[1]", "name[2]" ... (a vector uploaded for count > 1)
        String base = name;
        int first = 0;
        int br = name.indexOf('[');
        if (br > 0 && name.endsWith("]") && name.indexOf('.') < 0) {
            base = name.substring(0, br);
            try {
                first = Integer.parseInt(name.substring(br + 1, name.length() - 1));
            } catch (NumberFormatException e) {
                return;
            }
        }
        for (int e = 0; e < count; e++) {
            String elemName = e == 0 ? name : base + "[" + (first + e) + "]";
            int loc = e == 0 ? location : p.locationFor(elemName);
            Val v;
            if (template.kind == 1) {
                v = new Val(elemName, 1, template.n, false, null, java.util.Arrays.copyOfRange(template.i, e * stride, e * stride + template.n));
            } else {
                v = new Val(elemName, template.kind, template.n, template.transpose,
                        java.util.Arrays.copyOfRange(template.f, e * stride, e * stride + (template.kind == 2 ? template.n * template.n : template.n)), null);
            }
            Val old = p.values.get(loc);
            if (v.same(old)) continue;
            beforeStateChange(p);
            p.values.put(loc, v);
            p.valuesVersion.incrementAndGet();
        }
    }

    public static void uniformF(int location, int components, float... values) {
        setValue(location, new Val("", 0, components, false, values, null), 1, components);
    }

    public static void uniformI(int location, int components, int... values) {
        setValue(location, new Val("", 1, components, false, null, values), 1, components);
    }

    public static void uniformFv(int location, int components, FloatBuffer b) {
        if (b == null) return;
        FloatBuffer d = b.duplicate();
        float[] v = new float[d.remaining()];
        d.get(v);
        int count = Math.max(1, v.length / components);
        if (v.length < components) return;
        setValue(location, new Val("", 0, components, false, v, null), count, components);
    }

    public static void uniformIv(int location, int components, IntBuffer b) {
        if (b == null) return;
        IntBuffer d = b.duplicate();
        int[] v = new int[d.remaining()];
        d.get(v);
        int count = Math.max(1, v.length / components);
        if (v.length < components) return;
        setValue(location, new Val("", 1, components, false, null, v), count, components);
    }

    public static void uniformMatrix(int location, int dim, boolean transpose, FloatBuffer b) {
        if (b == null) return;
        FloatBuffer d = b.duplicate();
        float[] v = new float[d.remaining()];
        d.get(v);
        int size = dim * dim;
        if (v.length < size) return;
        setValue(location, new Val("", 2, dim, transpose, v, null), Math.max(1, v.length / size), size);
    }

    // ------------------------------------------------------------------ real programs

    /**
     * The real shader of a program for a vertex format (render thread), made on first use; null when it cannot be made (the draw then
     * uses the game's shader). A failure marks the program unusable and is logged once.
     */
    public static LegacyProgramShader shaderFor(Program p, VertexFormat format) {
        RenderSystem.assertOnRenderThread();
        LegacyProgramShader s;
        synchronized (p) {
            s = p.instances.get(format);
        }
        if (s != null) return s;
        GlslTranslator.Linked l = p.translated;
        if (l == null || p.failedLater) return null;
        try {
            s = LegacyProgramShader.create(p, l, format);
        } catch (java.io.IOException | RuntimeException e) {
            p.failedLater = true;
            p.usable = false;
            p.log = String.valueOf(e.getMessage());
            warn(p.label + " does not compile and stays unshaded: " + e.getMessage());
            if (LOG.isDebugEnabled()) LOG.debug("translated vertex stage of {}:\n{}\nfragment stage:\n{}", p.label, l.vertex(), l.fragment());
            return null;
        }
        synchronized (p) {
            p.instances.put(format, s);
        }
        return s;
    }

    /** The program a draw with {@code p} uses (for the render type), or null. */
    static Program program(int id) {
        return PROGRAMS.get(id);
    }

    // ------------------------------------------------------------------ texture units

    private static final Object[] UNIT_TEXTURES = new Object[32];

    /** Records what legacy code bound on a texture unit other than 0: a GL texture id or a {@code ResourceLocation}. */
    public static void bindUnit(int unit, Object texture) {
        if (unit < 0 || unit >= UNIT_TEXTURES.length) return;
        Program p = current;
        if (p != null && !java.util.Objects.equals(UNIT_TEXTURES[unit], texture)) beforeStateChange(p);
        UNIT_TEXTURES[unit] = texture;
    }

    public static Object unitTexture(int unit) {
        return unit >= 0 && unit < UNIT_TEXTURES.length ? UNIT_TEXTURES[unit] : null;
    }

    /** True when any mod program exists (the texture unit bookkeeping is only needed then). */
    public static boolean hasPrograms() {
        return !PROGRAMS.isEmpty() && enabled();
    }
}
