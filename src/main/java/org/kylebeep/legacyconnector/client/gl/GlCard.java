package org.kylebeep.legacyconnector.client.gl;

import java.util.ArrayList;
import java.util.List;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;

/** The card, its driver and the limits that matter for old mods' drawing, read once at the start. */
final class GlCard {
    static final String CARD = "Card: ", DRIVER = "Driver and OpenGL version: ";

    private record Limit(String name, int pname) {}

    private static final List<Limit> LIMITS = List.of(
            new Limit("texture size", GL11C.GL_MAX_TEXTURE_SIZE), new Limit("textures of a fragment shader", GL20C.GL_MAX_TEXTURE_IMAGE_UNITS),
            new Limit("textures in all", GL20C.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS), new Limit("vertex attributes", GL20C.GL_MAX_VERTEX_ATTRIBS),
            new Limit("values between shaders", GL20C.GL_MAX_VARYING_FLOATS), new Limit("uniform values of a vertex shader", GL20C.GL_MAX_VERTEX_UNIFORM_COMPONENTS),
            new Limit("uniform values of a fragment shader", GL20C.GL_MAX_FRAGMENT_UNIFORM_COMPONENTS), new Limit("uniform block size", GL31C.GL_MAX_UNIFORM_BLOCK_SIZE),
            new Limit("uniform buffer alignment", GL31C.GL_UNIFORM_BUFFER_OFFSET_ALIGNMENT), new Limit("draw buffers", GL20C.GL_MAX_DRAW_BUFFERS),
            new Limit("colour attachments", GL30C.GL_MAX_COLOR_ATTACHMENTS), new Limit("samples", GL30C.GL_MAX_SAMPLES),
            new Limit("indices of a draw (advised)", GL12C.GL_MAX_ELEMENTS_INDICES), new Limit("vertices of a draw (advised)", GL12C.GL_MAX_ELEMENTS_VERTICES));

    private GlCard() {}

    static List<String> read(GLCapabilities caps) {
        List<String> out = new ArrayList<>();
        out.add(CARD + GL11C.glGetString(GL11C.GL_RENDERER) + " (" + GL11C.glGetString(GL11C.GL_VENDOR) + ")");
        out.add(DRIVER + GL11C.glGetString(GL11C.GL_VERSION) + ", shader language " + GL11C.glGetString(GL20C.GL_SHADING_LANGUAGE_VERSION));
        boolean debug = (GL11C.glGetInteger(GL30C.GL_CONTEXT_FLAGS) & GL43C.GL_CONTEXT_FLAG_DEBUG_BIT) != 0;
        out.add("Debug context: " + (debug ? "yes" : "no") + ", debug messages: " + (caps.GL_KHR_debug ? "yes" : "no, this driver has none"));
        StringBuilder b = new StringBuilder("Limits: ");
        for (Limit l : LIMITS) b.append(l.name()).append(' ').append(GL11C.glGetInteger(l.pname())).append(", ");
        if (caps.OpenGL44) b.append("bytes between vertices ").append(GL11C.glGetInteger(GL44C.GL_MAX_VERTEX_ATTRIB_STRIDE)).append(", ");
        try (MemoryStack s = MemoryStack.stackPush()) {
            var w = s.mallocFloat(2);
            GL11C.glGetFloatv(GL12C.GL_ALIASED_LINE_WIDTH_RANGE, w);
            b.append("line width ").append(w.get(0)).append(" to ").append(w.get(1));
        }
        out.add(b.toString());
        return out;
    }
}
