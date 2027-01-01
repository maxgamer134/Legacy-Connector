package org.kylebeep.legacyconnector.client.gl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Drawing that OpenGL leaves undefined: one driver shows it as meant, another one shows nothing, a wrong colour or ends the game. Each rule names the
 * part of the specification (OpenGL 4.6 core, the same text since 3.2 unless said). The rules only tell; nothing is put right here.
 */
final class GlRules {
    record Finding(String severity, String text) {}

    private GlRules() {}

    static List<Finding> of(GlDraw d) {
        List<Finding> out = new ArrayList<>();
        if (d.program() == 0) out.add(high("drawn without a program")); // 7.3
        else if (!d.linked()) out.add(high("drawn with a program that is not linked"));
        if (d.vertexArray() == 0) out.add(high("drawn without a vertex array object")); // 10.3.1, an error in the core profile
        inputs(d, out);
        if (d.range() != null && d.range().indices() != null) indices(d.range(), out);
        textures(d, out);
        if (!d.framebufferComplete()) out.add(high("drawn into an incomplete framebuffer")); // 9.4.4
        for (int buffer : d.unwritten()) {
            out.add(new Finding("MEDIUM", "draw buffer " + buffer + " is written, and the fragment shader has no output for it: its colour is undefined")); // 15.2.3
        }
        for (String cache : d.caches()) out.add(new Finding("MEDIUM", "the game believes " + cache));
        return out;
    }

    private static Finding high(String text) {
        return new Finding("HIGH", text);
    }

    private static void inputs(GlDraw d, List<Finding> out) {
        for (GlDraw.Input in : d.inputs()) {
            String name = "vertex input " + in.name();
            if (!in.on()) {
                // 10.2: the current value; of another type than the shader's it is undefined, and after a draw with the array on it is too
                out.add(new Finding(in.whole() ? "HIGH" : "LOW", name + (in.whole() ? " (whole numbers)" : "") + " has no array: it reads the current value"));
                continue;
            }
            if (in.memory().buffer() == 0) {
                out.add(high(name + " has an array without a buffer")); // 10.3.9
                continue;
            }
            if (in.whole() != in.arrayWhole()) { // 11.1.1
                out.add(high(name + (in.whole() ? " takes whole numbers, its array gives fractions" : " takes fractions, its array gives whole numbers")));
            }
            if (in.memory().mapped()) out.add(high(name + " reads a buffer that is mapped")); // 6.3.2
            long last = d.range() == null ? -1 : in.divisor() == 0 ? d.range().last() : (d.range().instances() - 1) / in.divisor();
            if (in.memory().size() >= 0 && last >= 0 && in.offset() + last * in.stride() + in.bytes() > in.memory().size()) { // 6.4
                out.add(high(name + " reads past the end of its buffer: vertex " + last + " at " + (in.offset() + last * in.stride()) + ", the buffer has " + in.memory().size() + " bytes"));
            }
        }
    }

    private static void indices(GlDraw.Range r, List<Finding> out) {
        GlDraw.Memory m = r.indices();
        if (m.buffer() == 0) out.add(high("drawn with indices and no index buffer"));
        else if (m.mapped()) out.add(high("the index buffer is mapped"));
        else if (m.size() >= 0 && r.indexStart() + r.indexBytes() > m.size()) {
            out.add(high("indices are read past the end of their buffer: " + (r.indexStart() + r.indexBytes()) + " of " + m.size() + " bytes"));
        }
    }

    private static void textures(GlDraw d, List<Finding> out) {
        Map<Integer, GlDraw.Texture> units = new HashMap<>();
        for (GlDraw.Texture t : d.textures()) {
            GlDraw.Texture other = units.putIfAbsent(t.unit(), t);
            if (other != null && !other.kind().equals(t.kind())) { // 7.11, an error at the draw that not every driver gives
                out.add(high("the samplers " + other.sampler() + " (" + other.kind() + ") and " + t.sampler() + " (" + t.kind() + ") read the same texture unit"));
            }
            String name = t.kind() + " " + t.sampler();
            if (t.texture() == 0) out.add(high(name + " reads a unit without a texture")); // 11.1.3.5: black, or what the driver keeps there
            else if (!t.picture()) out.add(high(name + " reads a texture that never got a picture"));
            else if (t.missing() != null) out.add(high(name + " reads an incomplete texture: " + t.missing())); // 8.17
            if (t.texture() != 0) {
                for (GlDraw.Attached a : d.attached()) if (a.texture() == t.texture()) out.add(high(name + " reads the texture that is drawn into as " + a.place())); // 9.3.1
            }
        }
    }
}
