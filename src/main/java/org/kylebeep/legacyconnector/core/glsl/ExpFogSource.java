package org.kylebeep.legacyconnector.core.glsl;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Exponential fog (GL's {@code GL_EXP} and {@code GL_EXP2}) in shaders that only know linear fog. Legacy code that sets exponential fog gets, as the
 * frame's shader fog, the linear range that looks like it: from the camera to where the exponential fog is about 98% thick ({@link #END_EXP} or
 * {@link #END_EXP2} divided by the density). The start of that range is marked: a tiny value ({@link #MARK_EXP}, {@link #MARK_EXP2}) instead
 * of 0, which a linear fog function draws the same, so a shader the layer does not know draws the look-alike unchanged. The linear fog functions of
 * the game's shaders (and of other renderers' copies, see {@link FogFunction}) are rewritten as their source is compiled: a marked start makes them
 * draw the exponential equation itself, with the density read back from the end. Pure Java, unit tested.
 */
public final class ExpFogSource {
    private ExpFogSource() {}

    /**
     * The marked fog starts: GL_EXP and GL_EXP2. Above 0, so other mods that read the frame's fog find a valid range (Dynamic Surroundings refuses a
     * negative start, with a warning each frame), and far nearer than any start a renderer sets (a linear function still fogs from the camera).
     */
    public static final float MARK_EXP = 1.0e-6F, MARK_EXP2 = 2.0e-6F;
    /** Where {@code exp(-d z)} and {@code exp(-(d z)^2)} are about 2% (98% fog): the end of the look-alike range is this divided by the density. */
    public static final float END_EXP = 3.9F, END_EXP2 = 2.0F;

    /** The shader fog {start, end} of exponential fog of {@code density}: {@code exp2} true for GL_EXP2, false for GL_EXP. */
    public static float[] range(boolean exp2, float density) {
        if (density <= 0.0F) return new float[] {1.0E6F, 1.0E6F + 1.0F}; // no fog
        return new float[] {exp2 ? MARK_EXP2 : MARK_EXP, (exp2 ? END_EXP2 : END_EXP) / density};
    }

    /** The density of the GL_EXP2 fog a shader fog range carries ({@link #range}), or NaN when it carries none (linear fog, GL_EXP, no fog). */
    public static float exp2Density(float start, float end) {
        return start == MARK_EXP2 && end > 0.0F ? END_EXP2 / end : Float.NaN;
    }

    /**
     * A linear fog function the rewrite knows, by name and the parameter positions (from 0) of the colour, the distance, the fog colour (-1: none,
     * the function answers a fade factor), the start and the end.
     */
    public record FogFunction(String name, int color, int distance, int fogColor, int start, int end) {
        boolean fade() {
            return fogColor < 0;
        }
    }

    /** The fog function of the terrain shaders of Sodium and of Embeddium, which took it over. */
    public static final java.util.List<FogFunction> SODIUM_TERRAIN = java.util.List.of(new FogFunction("_linearFog", 0, 1, 2, 3, 4));

    /** The game's own: {@code fog.glsl}'s {@code linear_fog(inColor, vertexDistance, fogStart, fogEnd, fogColor)} and {@code linear_fog_fade(...)}. */
    public static final List<FogFunction> GAME = List.of(new FogFunction("linear_fog", 0, 1, 4, 2, 3), new FogFunction("linear_fog_fade", -1, 0, -1, 1, 2));

    private static final Pattern PARAMS = Pattern.compile("\\(([^)]*)\\)\\s*\\{");

    /** {@code source} with every definition of the {@code functions} rewritten (see the class comment); unchanged when it defines none. */
    public static String transform(String source, List<FogFunction> functions) {
        if (source == null) return null;
        String out = source;
        for (FogFunction f : functions) {
            if (!out.contains(f.name)) continue;
            out = rewrite(out, f);
        }
        return out;
    }

    private static String rewrite(String source, FogFunction f) {
        Pattern head = Pattern.compile("\\b(vec4|float)\\s+" + Pattern.quote(f.name) + "\\s*(\\([^)]*\\)\\s*\\{)");
        Matcher m = head.matcher(source);
        StringBuilder out = new StringBuilder(source.length() + 512);
        int last = 0;
        while (m.find()) {
            Matcher p = PARAMS.matcher(m.group(2));
            if (!p.find()) continue;
            String[] names = parameterNames(p.group(1));
            if (names == null || !fits(names.length, f) || (f.fade() != m.group(1).equals("float"))) continue;
            int bodyStart = m.end();
            // keep a body's leading conditional (#ifdef ... wrapping the whole function) around the inserted code
            int insertAt = bodyStart;
            Matcher directive = Pattern.compile("\\G[ \\t]*\\r?\\n?[ \\t]*(#if[^\\n]*\\n)").matcher(source);
            if (directive.find(bodyStart)) insertAt = directive.end();
            out.append(source, last, insertAt).append(code(f, names));
            last = insertAt;
        }
        if (last == 0) return source;
        out.append(source, last, source.length());
        return out.toString();
    }

    private static boolean fits(int count, FogFunction f) {
        int max = Math.max(Math.max(f.color, f.distance), Math.max(f.fogColor, Math.max(f.start, f.end)));
        return count == max + 1;
    }

    /** The parameter names of a GLSL parameter list ({@code in}/{@code const} qualifiers allowed), or null when one cannot be read. */
    private static String[] parameterNames(String list) {
        if (list.isBlank()) return new String[0];
        String[] parts = list.split(",");
        String[] names = new String[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String[] words = parts[i].trim().split("\\s+");
            if (words.length < 2) return null;
            names[i] = words[words.length - 1];
            if (!names[i].matches("[A-Za-z_]\\w*")) return null;
        }
        return names;
    }

    /** The code put first in the function: a marked start draws GL's exponential equation. */
    static String code(FogFunction f, String[] p) {
        String start = p[f.start], end = p[f.end], dist = p[f.distance];
        StringBuilder s = new StringBuilder(512);
        s.append("\n    // Legacy Connector: a marked start (").append(MARK_EXP).append(" GL_EXP, ").append(MARK_EXP2)
                .append(" GL_EXP2) is legacy exponential fog; the density is read back from the end\n");
        s.append("    if (").append(start).append(" > 5.0e-7 && ").append(start).append(" < 4.0e-6) {\n");
        s.append("        bool lcExp2 = ").append(start).append(" > 1.5e-6;\n");
        s.append("        float lcZ = (lcExp2 ? ").append(glsl(END_EXP2)).append(" : ").append(glsl(END_EXP)).append(") / ").append(end).append(" * ").append(dist)
                .append(";\n");
        s.append("        float lcFog = clamp(lcExp2 ? exp(-lcZ * lcZ) : exp(-lcZ), 0.0, 1.0);\n");
        if (f.fade()) {
            s.append("        return lcFog;\n");
        } else {
            String color = p[f.color], fogColor = p[f.fogColor];
            s.append("        return vec4(mix(").append(color).append(".rgb, ").append(fogColor).append(".rgb, (1.0 - lcFog) * ").append(fogColor).append(".a), ")
                    .append(color).append(".a);\n");
        }
        s.append("    }\n");
        return s.toString();
    }

    private static String glsl(float v) {
        return Float.toString(v);
    }
}
