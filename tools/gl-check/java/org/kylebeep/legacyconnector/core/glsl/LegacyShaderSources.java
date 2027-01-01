package org.kylebeep.legacyconnector.core.glsl;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Source of a shader the game is about to compile ({@code Program.compileShaderInternal}: post-processing programs of
 * {@code shaders/program}, core shaders): GLSL 1.10/1.20/1.30 text written for the old compatibility profile, which the core profile
 * rejects, is translated to GLSL 1.50 first (the post chains of 1.7.10 and 1.12.2 mods use the same JSON and the same {@code Position},
 * {@code ProjMat}, {@code OutSize}, {@code DiffuseSampler} conventions as the game's own, only the GLSL is old). Vanilla and modern mod
 * shaders ({@code #version 150} or higher without legacy built-ins) are untouched, as is everything when {@code render.legacyShaders} is off.
 */
public final class LegacyShaderSources {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Shaders");
    private static final Pattern VERSION = Pattern.compile("(?m)^[ \\t]*#[ \\t]*version[ \\t]+(\\d+)");
    private static final Pattern LEGACY_NAMES = Pattern.compile(
            "\\b(gl_(Vertex|Color|Normal|MultiTexCoord\\d|ModelView\\w*|Projection\\w*|NormalMatrix|TextureMatrix|TexCoord|FrontColor|FogFragCoord|FragColor|FragData|Fog|LightSource)"
                    + "|texture2D\\w*|texture1D\\w*|texture3D\\w*|textureCube\\w*|shadow2D\\w*|ftransform|varying|attribute)\\b");
    private static final Map<String, Boolean> REPORTED = new ConcurrentHashMap<>();

    private LegacyShaderSources() {}

    /** Whether the source is written for the old profile and needs translating. */
    public static boolean isLegacy(String source) {
        if (source == null || source.contains("#moj_import") || source.contains("// legacyconnector:translated")) return false;
        Matcher v = VERSION.matcher(source);
        int version = v.find() ? Integer.parseInt(v.group(1)) : 110;
        if (version < 150) return true;
        // 150 and above only when it still uses the removed built-ins (some mods declare 150 and keep texture2D). A name the source defines
        // itself is not the built-in: core-profile code from a shader pipeline (Iris, its packs) brings its own ftransform() or texture2D macro
        String body = stripComments(source);
        Matcher m = LEGACY_NAMES.matcher(body);
        while (m.find()) if (!definesItself(body, m.group(1))) return true;
        return false;
    }

    /** Whether {@code body} defines {@code name} itself: a function with a body ({@code vec4 ftransform() { ... }}) or a macro. */
    static boolean definesItself(String body, String name) {
        String n = Pattern.quote(name);
        return Pattern.compile("(?m)^[ \\t]*#[ \\t]*define[ \\t]+" + n + "\\b").matcher(body).find()
                || Pattern.compile("\\b[A-Za-z_][A-Za-z0-9_]*[ \\t\\r\\n]+" + n + "[ \\t]*\\([^)]*\\)[ \\t\\r\\n]*\\{").matcher(body).find();
    }

    private static String stripComments(String s) {
        return s.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\\n]*", " ");
    }

    /**
     * The source to compile: translated when it is legacy GLSL, else as it is. A source that does not translate is returned as it is (the
     * game's compiler then reports it as it always did).
     *
     * @param vertex true for the vertex stage
     * @param name   the shader's name, for the log
     */
    public static String translate(boolean vertex, String name, String source) {
        try {
            if (!LegacyPrograms.enabled() || !isLegacy(source)) return source;
            String out = GlslTranslator.stage(vertex ? GlslTranslator.Stage.VERTEX : GlslTranslator.Stage.FRAGMENT, source);
            if (REPORTED.putIfAbsent(name + (vertex ? ".vsh" : ".fsh"), true) == null) LOG.debug("Translated the legacy GLSL of {} ({})", name, vertex ? "vertex" : "fragment");
            return out;
        } catch (GlslTranslator.GlslException e) {
            if (REPORTED.putIfAbsent(name + "!" + e.getMessage(), true) == null) LOG.warn("The legacy GLSL of {} does not translate and is compiled as it is: {}", name, e.getMessage());
            return source;
        } catch (RuntimeException e) {
            return source;
        }
    }
}
