package org.kylebeep.legacyconnector.client.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryStack;

/**
 * Asks OpenGL what is set at a draw ({@link GlDraw}). The two bindings it needs for a question, the texture unit and the copy buffer, are as before when it
 * returns. Only for {@link GlCheck}: these are some hundred questions per draw.
 */
final class GlState {
    private record Input(String name, int location, boolean whole) {}

    private record Sampler(String name, int location, String kind, int target, int binding) {}

    private record Program(boolean linked, List<Input> inputs, List<Sampler> samplers, List<Integer> outputs) {}

    private final Map<Integer, Program> programs = new HashMap<>();
    private final boolean interfaces = GL.getCapabilities().OpenGL43, samplerObjects = GL.getCapabilities().OpenGL33;

    /** A program was linked anew or is gone. */
    void forget(int program) {
        programs.remove(program);
    }

    GlDraw read(GlDraw.Range range) {
        int id = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
        Program p = id == 0 ? new Program(false, List.of(), List.of(), null) : programs.computeIfAbsent(id, this::program);
        int array = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING), frame = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean complete = frame == 0 || GL30C.glCheckFramebufferStatus(GL30C.GL_DRAW_FRAMEBUFFER) == GL30C.GL_FRAMEBUFFER_COMPLETE;
        List<GlDraw.Input> inputs = new ArrayList<>();
        if (array != 0) for (Input in : p.inputs) inputs.add(input(in));
        List<Integer> unwritten = new ArrayList<>();
        List<GlDraw.Attached> attached = frame == 0 || !complete ? List.of() : attached(p, unwritten);
        return new GlDraw(id, p.linked, array, inputs, textures(id, p), frame, complete, attached, unwritten, range, caches(array));
    }

    // ------------------------------------------------------------------ the program

    private Program program(int id) {
        boolean linked = GL20C.glGetProgrami(id, GL20C.GL_LINK_STATUS) != 0;
        if (!linked) return new Program(false, List.of(), List.of(), null);
        List<Input> inputs = new ArrayList<>();
        List<Sampler> samplers = new ArrayList<>();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer size = stack.mallocInt(1), type = stack.mallocInt(1);
            for (int i = 0, n = GL20C.glGetProgrami(id, GL20C.GL_ACTIVE_ATTRIBUTES); i < n; i++) {
                String name = GL20C.glGetActiveAttrib(id, i, size, type);
                int at = GL20C.glGetAttribLocation(id, name);
                if (at >= 0) inputs.add(new Input(name, at, whole(type.get(0)))); // gl_VertexID has no place
            }
            for (int i = 0, n = GL20C.glGetProgrami(id, GL20C.GL_ACTIVE_UNIFORMS); i < n; i++) {
                String name = GL20C.glGetActiveUniform(id, i, size, type);
                String base = name.endsWith("[0]") ? name.substring(0, name.length() - 3) : name;
                for (int k = 0; k < size.get(0); k++) {
                    String one = k == 0 ? name : base + "[" + k + "]";
                    Sampler s = sampler(one, GL20C.glGetUniformLocation(id, one), type.get(0));
                    if (s != null && s.location >= 0) samplers.add(s);
                }
            }
        }
        return new Program(true, inputs, samplers, interfaces ? outputs(id) : null);
    }

    private static boolean whole(int type) {
        return switch (type) {
            case GL11C.GL_INT, GL11C.GL_UNSIGNED_INT, GL20C.GL_INT_VEC2, GL20C.GL_INT_VEC3, GL20C.GL_INT_VEC4, GL30C.GL_UNSIGNED_INT_VEC2, GL30C.GL_UNSIGNED_INT_VEC3,
                    GL30C.GL_UNSIGNED_INT_VEC4 -> true;
            default -> false;
        };
    }

    /** The sampler types whose textures are looked at; buffer and multisample textures have no levels and no filter. */
    private static Sampler sampler(String name, int at, int type) {
        return switch (type) {
            case GL20C.GL_SAMPLER_1D -> new Sampler(name, at, "sampler1D", GL11C.GL_TEXTURE_1D, GL11C.GL_TEXTURE_BINDING_1D);
            case GL20C.GL_SAMPLER_2D -> new Sampler(name, at, "sampler2D", GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_BINDING_2D);
            case GL30C.GL_INT_SAMPLER_2D -> new Sampler(name, at, "isampler2D", GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_BINDING_2D);
            case GL30C.GL_UNSIGNED_INT_SAMPLER_2D -> new Sampler(name, at, "usampler2D", GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_BINDING_2D);
            case GL20C.GL_SAMPLER_2D_SHADOW -> new Sampler(name, at, "sampler2DShadow", GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_BINDING_2D);
            case GL20C.GL_SAMPLER_3D -> new Sampler(name, at, "sampler3D", GL12C.GL_TEXTURE_3D, GL12C.GL_TEXTURE_BINDING_3D);
            case GL20C.GL_SAMPLER_CUBE -> new Sampler(name, at, "samplerCube", GL13C.GL_TEXTURE_CUBE_MAP, GL13C.GL_TEXTURE_BINDING_CUBE_MAP);
            case GL30C.GL_SAMPLER_2D_ARRAY -> new Sampler(name, at, "sampler2DArray", GL30C.GL_TEXTURE_2D_ARRAY, GL30C.GL_TEXTURE_BINDING_2D_ARRAY);
            default -> null;
        };
    }

    /** The places of the fragment shader's outputs, or null when the program has no list of them that says enough. */
    private static List<Integer> outputs(int id) {
        int n = GL43C.glGetProgramInterfacei(id, GL43C.GL_PROGRAM_OUTPUT, GL43C.GL_ACTIVE_RESOURCES);
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String name = GL43C.glGetProgramResourceName(id, GL43C.GL_PROGRAM_OUTPUT, i, 256);
            if (name.startsWith("gl_FragDepth")) continue;
            int at = GL43C.glGetProgramResourceLocation(id, GL43C.GL_PROGRAM_OUTPUT, name);
            if (at < 0) return null;
            out.add(at);
            if (!name.endsWith("[0]")) continue;
            String base = name.substring(0, name.length() - 2);
            for (int k = 1, next; k < 8 && (next = GL43C.glGetProgramResourceLocation(id, GL43C.GL_PROGRAM_OUTPUT, base + k + "]")) >= 0; k++) out.add(next);
        }
        return out;
    }

    // ------------------------------------------------------------------ the arrays

    private static GlDraw.Input input(Input in) {
        int at = in.location;
        if (GL20C.glGetVertexAttribi(at, GL20C.GL_VERTEX_ATTRIB_ARRAY_ENABLED) == 0) return new GlDraw.Input(in.name, in.whole, false, false, null, 0, 0, 0, 0);
        int parts = GL20C.glGetVertexAttribi(at, GL20C.GL_VERTEX_ATTRIB_ARRAY_SIZE), stride = GL20C.glGetVertexAttribi(at, GL20C.GL_VERTEX_ATTRIB_ARRAY_STRIDE);
        int bytes = bytes(GL20C.glGetVertexAttribi(at, GL20C.GL_VERTEX_ATTRIB_ARRAY_TYPE), parts);
        return new GlDraw.Input(in.name, in.whole, true, GL20C.glGetVertexAttribi(at, GL30C.GL_VERTEX_ATTRIB_ARRAY_INTEGER) != 0,
                memory(GL20C.glGetVertexAttribi(at, GL15C.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING)), GL20C.glGetVertexAttribPointer(at, GL20C.GL_VERTEX_ATTRIB_ARRAY_POINTER),
                stride == 0 ? bytes : stride, bytes, GL.getCapabilities().OpenGL33 ? GL20C.glGetVertexAttribi(at, GL33C.GL_VERTEX_ATTRIB_ARRAY_DIVISOR) : 0);
    }

    static int bytes(int type, int parts) {
        return switch (type) {
            case GL11C.GL_BYTE, GL11C.GL_UNSIGNED_BYTE -> parts;
            case GL11C.GL_SHORT, GL11C.GL_UNSIGNED_SHORT, GL30C.GL_HALF_FLOAT -> 2 * parts;
            case GL11C.GL_DOUBLE -> 8 * parts;
            case GL12C.GL_UNSIGNED_INT_2_10_10_10_REV, GL33C.GL_INT_2_10_10_10_REV -> 4;
            default -> 4 * parts;
        };
    }

    /** A buffer that was deleted and is still in an array object lives on, but has no name any more that could be asked about. */
    static GlDraw.Memory memory(int buffer) {
        if (buffer == 0 || !GL15C.glIsBuffer(buffer)) return new GlDraw.Memory(buffer, -1, false);
        int before = GL11C.glGetInteger(GL31C.GL_COPY_READ_BUFFER);
        GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, buffer);
        boolean mapped = GL15C.glGetBufferParameteri(GL31C.GL_COPY_READ_BUFFER, GL15C.GL_BUFFER_MAPPED) != 0
                && (GL15C.glGetBufferParameteri(GL31C.GL_COPY_READ_BUFFER, GL30C.GL_BUFFER_ACCESS_FLAGS) & 0x40) == 0; // GL_MAP_PERSISTENT_BIT
        var m = new GlDraw.Memory(buffer, GL15C.glGetBufferParameteri(GL31C.GL_COPY_READ_BUFFER, GL15C.GL_BUFFER_SIZE), mapped);
        GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, before);
        return m;
    }

    static GlDraw.Memory indexMemory() {
        return memory(GL11C.glGetInteger(GL15C.GL_ELEMENT_ARRAY_BUFFER_BINDING));
    }

    // ------------------------------------------------------------------ the textures

    private List<GlDraw.Texture> textures(int id, Program p) {
        if (p.samplers.isEmpty()) return List.of();
        List<GlDraw.Texture> out = new ArrayList<>();
        int before = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
        for (Sampler s : p.samplers) {
            int unit = GL20C.glGetUniformi(id, s.location);
            GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit);
            int texture = GL11C.glGetInteger(s.binding);
            int face = s.target == GL13C.GL_TEXTURE_CUBE_MAP ? GL13C.GL_TEXTURE_CUBE_MAP_POSITIVE_X : s.target;
            int base = texture == 0 ? 0 : GL11C.glGetTexParameteri(s.target, GL12C.GL_TEXTURE_BASE_LEVEL);
            boolean picture = texture != 0 && GL11C.glGetTexLevelParameteri(face, base, GL11C.GL_TEXTURE_WIDTH) > 0;
            out.add(new GlDraw.Texture(s.name, s.kind, unit, texture, picture, picture ? missing(s, face, base, unit) : null));
        }
        GL13C.glActiveTexture(before);
        return out;
    }

    /** What keeps a texture from being complete for its filter and its sampler, or null. */
    private String missing(Sampler s, int face, int base, int unit) {
        int object = samplerObjects ? GL11C.glGetInteger(GL33C.GL_SAMPLER_BINDING) : 0;
        int min = parameter(s, object, GL11C.GL_TEXTURE_MIN_FILTER), mag = parameter(s, object, GL11C.GL_TEXTURE_MAG_FILTER);
        if (GL11C.glGetTexLevelParameteri(face, base, GL30C.GL_TEXTURE_RED_TYPE) != 0) {
            int type = GL11C.glGetTexLevelParameteri(face, base, GL30C.GL_TEXTURE_RED_TYPE);
            boolean whole = type == GL11C.GL_INT || type == GL11C.GL_UNSIGNED_INT, asked = s.kind.startsWith("i") || s.kind.startsWith("u");
            if (whole != asked) return whole ? "it holds whole numbers, the sampler reads fractions" : "it holds fractions, the sampler reads whole numbers";
            if (whole && (mag != GL11C.GL_NEAREST || min != GL11C.GL_NEAREST && min != GL11C.GL_NEAREST_MIPMAP_NEAREST)) return "whole numbers with a smoothing filter";
        }
        if (GL11C.glGetTexLevelParameteri(face, base, GL14C.GL_TEXTURE_DEPTH_SIZE) > 0) {
            boolean compares = parameter(s, object, GL14C.GL_TEXTURE_COMPARE_MODE) != GL11C.GL_NONE;
            if (compares != s.kind.endsWith("Shadow")) return compares ? "it compares depths, the sampler does not" : "the sampler compares depths, the texture does not";
        }
        if (min == GL11C.GL_NEAREST || min == GL11C.GL_LINEAR) return null;
        int width = GL11C.glGetTexLevelParameteri(face, base, GL11C.GL_TEXTURE_WIDTH), height = GL11C.glGetTexLevelParameteri(face, base, GL11C.GL_TEXTURE_HEIGHT);
        int depth = s.target == GL12C.GL_TEXTURE_3D ? GL11C.glGetTexLevelParameteri(face, base, GL12C.GL_TEXTURE_DEPTH) : 1;
        int last = Math.min(GL11C.glGetTexParameteri(s.target, GL12C.GL_TEXTURE_MAX_LEVEL), base + 31 - Integer.numberOfLeadingZeros(Math.max(depth, Math.max(width, height))));
        for (int level = base + 1; level <= last; level++) {
            int is = GL11C.glGetTexLevelParameteri(face, level, GL11C.GL_TEXTURE_WIDTH), due = Math.max(1, width >> level - base);
            if (is != due) return "its filter reads smaller pictures, and level " + level + " is " + (is == 0 ? "missing" : is + " wide instead of " + due);
        }
        return null;
    }

    private static int parameter(Sampler s, int object, int name) {
        return object != 0 ? GL33C.glGetSamplerParameteri(object, name) : GL11C.glGetTexParameteri(s.target, name);
    }

    // ------------------------------------------------------------------ the target

    private static List<GlDraw.Attached> attached(Program p, List<Integer> unwritten) {
        List<GlDraw.Attached> out = new ArrayList<>();
        for (int i = 0, n = GL11C.glGetInteger(GL20C.GL_MAX_DRAW_BUFFERS); i < n; i++) {
            int to = GL11C.glGetInteger(GL20C.GL_DRAW_BUFFER0 + i);
            if (to == GL11C.GL_NONE || !colour(i)) continue;
            int type = attachment(to, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
            if (type == GL11C.GL_NONE) continue;
            if (type == GL11C.GL_TEXTURE) out.add(new GlDraw.Attached("colour " + i, attachment(to, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)));
            if (p.outputs != null && !p.outputs.contains(i)) unwritten.add(i);
        }
        if (GL11C.glGetBoolean(GL11C.GL_DEPTH_TEST) && GL11C.glGetBoolean(GL11C.GL_DEPTH_WRITEMASK)
                && attachment(GL30C.GL_DEPTH_ATTACHMENT, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) == GL11C.GL_TEXTURE) {
            out.add(new GlDraw.Attached("depth", attachment(GL30C.GL_DEPTH_ATTACHMENT, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)));
        }
        return out;
    }

    private static int attachment(int place, int name) {
        return GL30C.glGetFramebufferAttachmentParameteri(GL30C.GL_DRAW_FRAMEBUFFER, place, name);
    }

    private static boolean colour(int buffer) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var mask = stack.malloc(4);
            GL30C.glGetBooleani_v(GL11C.GL_COLOR_WRITEMASK, buffer, mask);
            return mask.getInt(0) != 0;
        }
    }

    // ------------------------------------------------------------------ what the game keeps in mind instead of asking

    private static final StackWalker GAME = StackWalker.getInstance();

    /** The game skips a call that would set what it believes is set: a mod's own call behind its back, or a deleted texture, makes the next draw wrong. */
    private static List<String> caches(int array) {
        List<String> out = new ArrayList<>(0);
        differs(out, "blending", GlStateManager.BLEND.mode.enabled, GL11C.glIsEnabled(GL11C.GL_BLEND));
        differs(out, "the depth test", GlStateManager.DEPTH.mode.enabled, GL11C.glIsEnabled(GL11C.GL_DEPTH_TEST));
        differs(out, "writing depth", GlStateManager.DEPTH.mask, GL11C.glGetBoolean(GL11C.GL_DEPTH_WRITEMASK));
        differs(out, "leaving out back faces", GlStateManager.CULL.enable.enabled, GL11C.glIsEnabled(GL11C.GL_CULL_FACE));
        int before = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
        if (before != GlStateManager._getActiveTexture()) out.add("another texture unit is the active one");
        for (int i = 0; i < GlStateManager.TEXTURES.length; i++) {
            GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + i);
            int is = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D), believed = GlStateManager.TEXTURES[i].binding;
            if (is != believed && believed != -1) out.add( // -1: deleted by the game itself, its next bind is never left out
                    "texture " + believed + " is in unit " + i + ", OpenGL has " + is);
        }
        GL13C.glActiveTexture(before);
        var buffer = BufferUploader.lastImmediateBuffer;
        // only the game's own draws rely on it: a mod that draws from its own array leaves the game wrong only when it is still bound afterwards
        if (buffer != null && buffer.arrayObjectId != array && GAME.walk(frames -> frames.anyMatch(f -> f.getClassName().equals(BufferUploader.class.getName())))) {
            out.add("its own vertex array is bound, OpenGL has another one");
        }
        return out;
    }

    private static void differs(List<String> out, String what, boolean believed, boolean is) {
        if (believed != is) out.add(what + " is " + (believed ? "on" : "off") + ", OpenGL has it " + (is ? "on" : "off"));
    }
}
