package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What legacy programs need besides the translation itself (alpha test, lightmap matrix), and the optional check with the real driver. */
class GlslDriverTest {
    @Test
    void alphaTestRunsAfterTheShader() {
        String f = GlslTranslator.withAlphaTest(GlslTranslator.link(null, "uniform sampler2D t;\nvoid main() { gl_FragColor = texture2D(t, gl_TexCoord[0].st); }\n").fragment());
        assertTrue(f.startsWith("#version 150\nuniform float lc_AlphaRef;\n"), f);
        assertTrue(f.endsWith("    lc_user_main();\n    if (lc_AlphaRef >= 0.0 && !(lc_FragColor.a > lc_AlphaRef)) discard;\n}\n"), f);
        assertTrue(GlslTranslator.withAlphaTest(GlslTranslator.link(null, "void main() { gl_FragData[0] = vec4(1.0); }").fragment()).contains("!(lc_FragData[0].a >"));
        assertTrue(GlslTranslator.withAlphaTest(GlslTranslator.link("void main() { gl_Position = ftransform(); }", null).fragment()).contains("discard;\n}\n"));
        String own = "#version 150\nout vec4 color;\nvoid main() {\n    color = vec4(1.0);\n}\n";
        assertEquals(own, GlslTranslator.withAlphaTest(own));
    }

    @Test
    void namesLaterGlslTookAreRenamed() {
        GlslTranslator.Linked l = GlslTranslator.link(null, "uniform sampler2D texture; // texture\nvoid main() { gl_FragColor = texture2D(texture, gl_TexCoord[0].st); }\n");
        assertTrue(l.fragment().contains("uniform sampler2D lc_r_texture;"), l.fragment());
        assertTrue(l.fragment().contains("texture(lc_r_texture, lc_TexCoord[0].st)"), l.fragment());
        assertEquals("texture", l.uniforms().get(0).name()); // the mod asks for its own name
        // a shader for old and new GLSL picks the lookup with a macro: texture is the built-in there
        String macro = GlslTranslator.link(null, "uniform sampler2D tex;\n#define LOOKUP texture\nvoid main() { gl_FragColor = LOOKUP(tex, gl_TexCoord[0].st); }\n").fragment();
        assertTrue(!macro.contains("lc_r_"), macro);
    }

    /** GL's own attributes had names no mod could take; the game's are ordinary words. */
    @Test
    void aModsOwnNamesStayApartFromTheGamesAttributes() {
        GlslTranslator.Linked l = GlslTranslator.link("#version 120\nuniform vec4 Position;\nvarying vec3 Normal; // Normal\nstruct Lamp { vec3 Color; };\nuniform Lamp lamp;\n"
                + "#define SHIFT (Position + vec4(lamp.Color, 0.0))\n"
                + "void main() { Normal = gl_Normal; gl_FrontColor = gl_Color; gl_Position = gl_ModelViewProjectionMatrix * (gl_Vertex + SHIFT + Position); }",
                "#version 120\nvarying vec3 Normal;\nuniform vec4 Position;\nuniform vec4 Color;\nvoid main() { gl_FragColor = vec4(Normal, 1.0) * gl_Color * Color + Position; }");
        for (String line : List.of("uniform vec4 lc_r_Position;", "in vec3 Position;", "out vec3 lc_r_Normal; // Normal", "in vec3 Normal;", "in vec4 Color;", "struct Lamp { vec3 Color; };",
                "#define SHIFT (lc_r_Position + vec4(lamp.Color, 0.0))", "lc_r_Normal = Normal;", "((vec4(Position, 1.0)) + SHIFT + lc_r_Position)")) assertTrue(l.vertex().contains(line), line + " in\n" + l.vertex());
        for (String line : List.of("in vec3 lc_r_Normal;", "uniform vec4 lc_r_Position;", "vec4(lc_r_Normal, 1.0) * lc_FrontColor * lc_r_Color + lc_r_Position")) assertTrue(l.fragment().contains(line), line + " in\n" + l.fragment());
        assertEquals(List.of("Position", "lamp", "Color"), l.uniforms().stream().map(GlslTranslator.UniformDecl::name).toList()); // the mod asks for its own names
        // attributes the mod declares under these names are the game's
        String own = GlslTranslator.link("attribute vec3 Position;\nattribute vec2 UV0;\nvec3 moved(in vec3 Normal) { return Normal; }\nvarying vec2 uv;\n"
                + "void main() { uv = UV0; gl_Position = vec4(moved(Position), 1.0); }", "varying vec2 uv;\nvoid main() { gl_FragColor = vec4(uv, 0.0, 1.0); }").vertex();
        assertTrue(own.contains("in vec3 Position;") && own.contains("in vec2 UV0;") && own.contains("moved(Position)") && own.contains("uv = UV0;"), own);
        // a stage the game compiles by itself is asked for its uniforms by the game, under the names of the program's file
        assertTrue(GlslTranslator.stage(GlslTranslator.Stage.FRAGMENT, "uniform vec4 Color;\nvoid main() { gl_FragColor = Color; }").contains("uniform vec4 Color;"));
    }

    /** What a lenient compiler lets through and one that keeps to the rules refuses. */
    @Test
    void whatOnlyLaterVersionsAllowIsAskedForOrGone() {
        String v = GlslTranslator.link("#version 330 compatibility\nlayout(location = 0) in vec3 pos;\nvoid main() { gl_Position = vec4(pos, 1.0); }\n", null).vertex();
        assertTrue(v.startsWith("#version 150\n#extension GL_ARB_explicit_attrib_location : enable\n"), v);
        String f = GlslTranslator.link(null, "#version 330 compatibility\nin vec4 c;\nout vec4 gl_FragColor;\nlayout(location = 1) out vec4 second;\nvoid main() { gl_FragColor = c; }\n").fragment();
        assertEquals(f.indexOf("out vec4 lc_FragColor;"), f.lastIndexOf("out vec4 lc_FragColor;"), f);
        assertTrue(GlslTranslator.withAlphaTest(f).startsWith("#version 150\n#extension GL_ARB_explicit_attrib_location : enable\nuniform float lc_AlphaRef;\n"), f);
        assertTrue(!GlslTranslator.link(null, "void main() { gl_FragColor = vec4(1.0); }").fragment().contains("#extension"));
    }

    @Test
    void redeclaredTexCoordGoes() {
        String v = GlslTranslator.link("varying vec4 gl_TexCoord[2];\nvoid main() { gl_Position = ftransform(); gl_TexCoord[0] = gl_MultiTexCoord0; }\n", null).vertex();
        assertEquals(v.indexOf("vec4 lc_TexCoord["), v.lastIndexOf("vec4 lc_TexCoord["), v);
    }

    @Test
    void lightmapCoordinatesAreScaledToTheTexture() {
        String v = GlslTranslator.link("void main() { gl_Position = ftransform(); gl_TexCoord[1] = gl_TextureMatrix[1] * gl_MultiTexCoord1; }", null).vertex();
        assertTrue(v.contains("i == 1 ? mat4(vec4(0.00390625,"), v);
    }

    /**
     * Compiles and links translated shaders with the real driver: every {@code name.vert}/{@code name.frag} pair in the folder named by
     * {@code -Dlegacyconnector.glslDir=...}, and the layer's fixed-function programs for every attribute set ({@link FixedFunctionSource} with
     * {@code legacy_ff.fsh}, the game's includes inlined when they are on the class path) (a hidden window; skipped without the property).
     */
    @Test
    void compilesWithTheDriver() throws Exception {
        String dir = org.kylebeep.legacyconnector.core.flags.Flags.GLSL_DIR.get();
        if (dir == null) return;
        List<String> failures = GlslDriverCheck.run(Path.of(dir));
        assertTrue(failures.isEmpty(), String.join("\n\n", failures));
    }

    /** The driver check, apart so the class loads without LWJGL's natives when the check is not asked for. */
    static final class GlslDriverCheck {
        static List<String> run(Path dir) throws Exception {
            List<String> failures = new ArrayList<>();
            org.lwjgl.glfw.GLFW.glfwInit();
            org.lwjgl.glfw.GLFW.glfwDefaultWindowHints();
            org.lwjgl.glfw.GLFW.glfwWindowHint(org.lwjgl.glfw.GLFW.GLFW_VISIBLE, org.lwjgl.glfw.GLFW.GLFW_FALSE);
            org.lwjgl.glfw.GLFW.glfwWindowHint(org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
            org.lwjgl.glfw.GLFW.glfwWindowHint(org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
            org.lwjgl.glfw.GLFW.glfwWindowHint(org.lwjgl.glfw.GLFW.GLFW_OPENGL_PROFILE, org.lwjgl.glfw.GLFW.GLFW_OPENGL_CORE_PROFILE);
            org.lwjgl.glfw.GLFW.glfwWindowHint(org.lwjgl.glfw.GLFW.GLFW_OPENGL_FORWARD_COMPAT, org.lwjgl.glfw.GLFW.GLFW_TRUE);
            long window = org.lwjgl.glfw.GLFW.glfwCreateWindow(16, 16, "glsl check", 0, 0);
            if (window == 0) throw new IllegalStateException("no GL 3.2 core context");
            try {
                org.lwjgl.glfw.GLFW.glfwMakeContextCurrent(window);
                org.lwjgl.opengl.GL.createCapabilities();
                if (Files.isDirectory(dir)) {
                    try (var files = Files.list(dir)) {
                        for (Path vert : files.filter(p -> p.toString().endsWith(".vert")).sorted().toList()) {
                            Path frag = Path.of(vert.toString().replaceAll("\\.vert$", ".frag"));
                            if (!Files.exists(frag)) continue;
                            String error = link(Files.readString(vert), Files.readString(frag));
                            if (error != null) failures.add(vert.getFileName() + ": " + error);
                        }
                    }
                }
                failures.addAll(fixedFunctionPrograms());
                failures.addAll(gameShadersWithExpFog());
            } finally {
                org.lwjgl.glfw.GLFW.glfwDestroyWindow(window);
                org.lwjgl.glfw.GLFW.glfwTerminate();
            }
            return failures;
        }

        /** The fixed-function program of every attribute set, linked as the game would (includes inlined); empty when the includes are missing. */
        private static List<String> fixedFunctionPrograms() throws Exception {
            List<String> failures = new ArrayList<>();
            String fog = resource("/assets/minecraft/shaders/include/fog.glsl"), light = resource("/assets/minecraft/shaders/include/light.glsl");
            String fragment = resource("/assets/legacyconnector/shaders/core/legacy_ff.fsh");
            if (fog != null) fog = ExpFogSource.transform(fog, ExpFogSource.GAME); // as the game compiles it (ProgramExpFogMixin)
            if (fog == null || light == null || fragment == null) {
                System.out.println("fixed-function programs not checked: the game's shader includes are not on the class path");
                return failures;
            }
            String[] names = {"Color", "UV0", "UV1", "UV2", "Normal"};
            for (int mask = 0; mask < 32; mask++) {
                List<String> attrs = new ArrayList<>(List.of("Position"));
                for (int i = 0; i < names.length; i++) if ((mask & (1 << i)) != 0) attrs.add(names[i]);
                FixedFunctionSource.Attributes a = FixedFunctionSource.Attributes.of(attrs);
                String error = linkRaw(inline(FixedFunctionSource.vertex(a), fog, light), inline(fragment, fog, light));
                if (error != null) failures.add("fixed-function " + a.signature() + ": " + error);
            }
            // the multi-texture programs (float coordinate sets for units 1 and 2) with legacy_ff_multi.fsh
            String multi = resource("/assets/legacyconnector/shaders/core/legacy_ff_multi.fsh");
            String[] extra = {"Color", "UV0", "UV1", "UV2", "Normal"};
            int multiSets = 0;
            for (int mask = 0; mask < 32; mask++) {
                List<String> attrs = new ArrayList<>(List.of("Position"));
                for (int i = 0; i < extra.length; i++) if ((mask & (1 << i)) != 0) attrs.add(extra[i]);
                FixedFunctionSource.Attributes a = FixedFunctionSource.Attributes.of(attrs, true, true);
                if (!a.multi()) continue;
                multiSets++;
                String error = linkRaw(inline(FixedFunctionSource.vertex(a), fog, light), inline(multi, fog, light));
                if (error != null) failures.add("fixed-function multi " + a.signature() + ": " + error);
            }
            System.out.println("fixed-function programs linked: 32 attribute sets and " + multiSets + " multi-texture sets, " + failures.size() + " failed");
            return failures;
        }

        /**
         * Every game core shader that uses the linear fog functions, linked with its includes inlined and the fog functions rewritten for legacy
         * exponential fog ({@link ExpFogSource}), and a program shaped like Sodium's terrain fog ({@code _linearFog} inside {@code #ifdef USE_FOG}).
         */
        private static List<String> gameShadersWithExpFog() throws Exception {
            List<String> failures = new ArrayList<>();
            java.net.URL fogUrl = GlslDriverTest.class.getResource("/assets/minecraft/shaders/include/fog.glsl");
            if (fogUrl == null) {
                System.out.println("game shaders not checked: the game's shaders are not on the class path");
                return failures;
            }
            java.net.URI root = fogUrl.toURI();
            java.nio.file.FileSystem zip = null;
            try {
                if ("jar".equals(root.getScheme())) zip = java.nio.file.FileSystems.newFileSystem(root, java.util.Map.of());
                Path include = Path.of(root).getParent();
                Path core = include.resolveSibling("core");
                int checked = 0;
                try (var files = Files.list(core)) {
                    for (Path json : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                        com.google.gson.JsonObject def = com.google.gson.JsonParser.parseString(Files.readString(json)).getAsJsonObject();
                        String vertex = stage(core, include, def.get("vertex").getAsString(), ".vsh");
                        String fragment = stage(core, include, def.get("fragment").getAsString(), ".fsh");
                        if (vertex == null || fragment == null || !(vertex + fragment).contains("linear_fog")) continue;
                        checked++;
                        String error = linkRaw(vertex, fragment);
                        if (error != null) failures.add("game shader " + json.getFileName() + ": " + error);
                    }
                }
                String sodiumShaped = "#version 330 core\n#define USE_FOG\nvec4 _linearFog(vec4 fragColor, float fragDistance, vec4 fogColor, float fogStart, float fogEnd) {\n"
                        + "#ifdef USE_FOG\n    if (fragDistance <= fogStart) {\n        return fragColor;\n    }\n"
                        + "    float factor = fragDistance < fogEnd ? smoothstep(fogStart, fogEnd, fragDistance) : 1.0;\n"
                        + "    return vec4(mix(fragColor.rgb, fogColor.rgb, factor * fogColor.a), fragColor.a);\n#else\n    return fragColor;\n#endif\n}\n"
                        + "uniform vec4 u_FogColor;\nuniform float u_FogStart;\nuniform float u_FogEnd;\nin float v_FragDistance;\nout vec4 fragColor;\n"
                        + "void main() {\n    fragColor = _linearFog(vec4(1.0), v_FragDistance, u_FogColor, u_FogStart, u_FogEnd);\n}\n";
                String rewritten = ExpFogSource.transform(sodiumShaped, List.of(new ExpFogSource.FogFunction("_linearFog", 0, 1, 2, 3, 4)));
                String error = linkRaw("#version 330 core\nin vec3 Position;\nout float v_FragDistance;\nvoid main() {\n    gl_Position = vec4(Position, 1.0);\n"
                        + "    v_FragDistance = length(Position);\n}\n", rewritten);
                if (error != null) failures.add("terrain-shaped fog: " + error);
                System.out.println("game shaders with legacy exponential fog linked: " + checked + " programs, " + failures.size() + " failed");
            } finally {
                if (zip != null) zip.close();
            }
            return failures;
        }

        /** A game shader stage with its {@code #moj_import <x>} includes inlined (their {@code #version} line dropped), the fog functions rewritten. */
        private static String stage(Path core, Path include, String name, String suffix) throws java.io.IOException {
            String file = name.contains(":") ? name.substring(name.indexOf(':') + 1) : name;
            Path path = core.resolve(file + suffix);
            if (!Files.exists(path)) return null;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("#moj_import <([^>]+)>").matcher(Files.readString(path));
            StringBuilder out = new StringBuilder();
            while (m.find()) {
                Path inc = include.resolve(m.group(1));
                if (!Files.exists(inc)) return null;
                m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(Files.readString(inc).replace("#version 150", "")));
            }
            m.appendTail(out);
            return ExpFogSource.transform(out.toString(), ExpFogSource.GAME);
        }

        private static String resource(String path) throws java.io.IOException {
            try (var in = GlslDriverTest.class.getResourceAsStream(path)) {
                return in == null ? null : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            }
        }

        /** The game's {@code #moj_import <name>} lines replaced by the include without its {@code #version} line. */
        private static String inline(String source, String fog, String light) {
            return source.replace("#moj_import <fog.glsl>", fog.replace("#version 150", "")).replace("#moj_import <light.glsl>", light.replace("#version 150", ""));
        }

        private static String link(String vertex, String fragment) {
            GlslTranslator.Linked translated;
            try {
                translated = GlslTranslator.link(vertex, fragment);
            } catch (GlslTranslator.GlslException e) {
                return "translation: " + e.getMessage();
            }
            return linkRaw(translated.vertex(), GlslTranslator.withAlphaTest(translated.fragment()));
        }

        private static String linkRaw(String vertexSource, String fragmentSource) {
            int program = org.lwjgl.opengl.GL20C.glCreateProgram();
            StringBuilder err = new StringBuilder();
            for (int stage = 0; stage < 2; stage++) {
                int sh = org.lwjgl.opengl.GL20C.glCreateShader(stage == 0 ? LegacyPrograms.VERTEX_SHADER : LegacyPrograms.FRAGMENT_SHADER);
                org.lwjgl.opengl.GL20C.glShaderSource(sh, stage == 0 ? vertexSource : fragmentSource);
                org.lwjgl.opengl.GL20C.glCompileShader(sh);
                if (org.lwjgl.opengl.GL20C.glGetShaderi(sh, LegacyPrograms.COMPILE_STATUS) == 0)
                    err.append(stage == 0 ? "vertex: " : "fragment: ").append(org.lwjgl.opengl.GL20C.glGetShaderInfoLog(sh)).append('\n');
                org.lwjgl.opengl.GL20C.glAttachShader(program, sh);
            }
            if (err.isEmpty()) {
                org.lwjgl.opengl.GL20C.glLinkProgram(program);
                if (org.lwjgl.opengl.GL20C.glGetProgrami(program, LegacyPrograms.LINK_STATUS) == 0)
                    err.append("link: ").append(org.lwjgl.opengl.GL20C.glGetProgramInfoLog(program));
            }
            org.lwjgl.opengl.GL20C.glDeleteProgram(program);
            return err.isEmpty() ? null : err.toString();
        }
    }
}
