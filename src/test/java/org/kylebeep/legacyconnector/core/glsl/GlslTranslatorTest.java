package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

class GlslTranslatorTest {
    private static final String ALPHA_VERT = """
            #version 120

            uniform int time; // Passed in

            void main() {
                gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
                gl_TexCoord[0] = gl_MultiTexCoord0;
                gl_FrontColor = gl_Color;
            }
            """;
    private static final String ALPHA_FRAG = """
            #version 120
            uniform float alpha;
            uniform sampler2D tex;
            void main() {
                gl_FragColor = texture2D(tex, vec2(gl_TexCoord[0])) * gl_Color * vec4(1.0, 1.0, 1.0, alpha);
            }
            """;

    @Test
    void translatesFixedFunctionProgram() {
        var l = GlslTranslator.link(ALPHA_VERT, ALPHA_FRAG);
        assertTrue(l.vertex().startsWith("#version 150\n"), l.vertex());
        assertTrue(l.fragment().startsWith("#version 150\n"), l.fragment());
        assertTrue(l.vertex().contains("in vec3 Position;") && l.vertex().contains("in vec4 Color;") && l.vertex().contains("in vec2 UV0;"));
        assertTrue(l.vertex().contains("uniform mat4 ModelViewMat;") && l.vertex().contains("uniform mat4 ProjMat;"));
        assertTrue(l.vertex().contains("gl_Position = (ProjMat * ModelViewMat) * (vec4(Position, 1.0));"), l.vertex());
        assertTrue(l.vertex().contains("out vec4 lc_FrontColor;") && l.vertex().contains("out vec4 lc_TexCoord[1];"));
        assertTrue(l.fragment().contains("in vec4 lc_FrontColor;") && l.fragment().contains("in vec4 lc_TexCoord[1];"));
        assertTrue(l.fragment().contains("out vec4 lc_FragColor;"));
        assertTrue(l.fragment().contains("lc_FragColor = texture(tex, vec2(lc_TexCoord[0])) * lc_FrontColor"), l.fragment());
        assertTrue(l.vertex().contains("void lc_user_main()") && l.vertex().contains("lc_user_main();"));
        // 120 sources keep their own #version out of the result
        assertEquals(1, count(l.vertex(), "#version 150"));
        assertFalse(Pattern.compile("^#version 120", Pattern.MULTILINE).matcher(l.vertex()).find());
        assertEquals(List.of("time", "alpha", "tex"), names(l));
        assertTrue(l.uniforms().stream().anyMatch(u -> u.name().equals("tex") && u.isSampler()));
    }

    @Test
    void normalScaleIsOne() {
        // Twilight Forest's camera_fixed.vert scales the normal by gl_NormalScale
        var l = GlslTranslator.link("""
                #version 120
                varying vec3 n;
                void main() { n = gl_NormalMatrix * gl_Normal * gl_NormalScale; gl_Position = ftransform(); }
                """, """
                #version 120
                varying vec3 n;
                void main() { gl_FragColor = vec4(n, 1.0); }
                """);
        assertFalse(l.vertex().contains("gl_NormalScale"), l.vertex());
        assertTrue(l.vertex().contains("* 1.0"), l.vertex());
    }

    private static List<String> names(GlslTranslator.Linked l) {
        List<String> out = new ArrayList<>();
        for (var u : l.uniforms()) out.add(u.name());
        return out;
    }

    private static int count(String s, String sub) {
        int n = 0;
        for (int i = s.indexOf(sub); i >= 0; i = s.indexOf(sub, i + 1)) n++;
        return n;
    }

    @Test
    void fragmentOnlyProgramGetsAFixedFunctionVertexStage() {
        String frag = """
                uniform sampler2D bgl_RenderedTexture;
                uniform int time;
                void main() {
                    vec2 texcoord = vec2(gl_TexCoord[0]);
                    gl_FragColor = texture2D(bgl_RenderedTexture, texcoord);
                }
                """;
        var l = GlslTranslator.link(null, frag);
        assertTrue(l.fixedVertex() && !l.fixedFragment());
        assertTrue(l.vertex().contains("lc_TexCoord[0] = TextureMat * vec4(UV0, 0.0, 1.0);"), l.vertex());
        assertTrue(l.vertex().contains("gl_Position = ProjMat * lc_eye;"));
        assertTrue(l.fragment().contains("in vec4 lc_TexCoord[2];") || l.fragment().contains("in vec4 lc_TexCoord[1];"), l.fragment());
    }

    @Test
    void vertexOnlyProgramGetsAFixedFunctionFragmentStage() {
        var l = GlslTranslator.link(ALPHA_VERT, null);
        assertTrue(l.fixedFragment() && l.usesSampler0());
        assertTrue(l.fragment().contains("texture(Sampler0, lc_TexCoord[0].st)"));
        assertTrue(l.vertex().contains("out vec4 lc_TexCoord[1];"));
    }

    @Test
    void varyingsAndAttributesAndFtransform() {
        String vs = """
                #version 110
                attribute vec3 tangent;
                varying vec2 uv;
                varying vec3 lightDir;
                void main() {
                    gl_Position = ftransform();
                    uv = gl_MultiTexCoord0.st;
                    lightDir = normalize(gl_NormalMatrix * gl_Normal);
                    gl_FogFragCoord = length(gl_ModelViewMatrix * gl_Vertex);
                }
                """;
        String fs = """
                varying vec2 uv;
                varying vec3 lightDir;
                varying float neverWritten;
                uniform sampler2D diffuse;
                void main() {
                    float f = clamp((gl_Fog.end - gl_FogFragCoord) * gl_Fog.scale, 0.0, 1.0);
                    vec4 c = texture2DLod(diffuse, uv, 0.0) * max(dot(lightDir, vec3(0.0, 1.0, 0.0)), 0.0) * neverWritten;
                    gl_FragData[0] = mix(gl_Fog.color, c, f);
                    gl_FragData[1] = vec4(shadow2D(diffuse, vec3(uv, 0.5)).r);
                }
                """;
        var l = GlslTranslator.link(vs, fs);
        assertTrue(l.vertex().contains("in vec3 tangent;") && l.vertex().contains("out vec2 uv;") && l.vertex().contains("out vec3 lightDir;"), l.vertex());
        assertTrue(l.vertex().contains("vec4 lc_ftransform()"));
        assertTrue(l.vertex().contains("gl_Position = lc_ftransform();"));
        assertTrue(l.vertex().contains("transpose(inverse(mat3(ModelViewMat)))"));
        assertTrue(l.vertex().contains("out float lc_FogFragCoord;"));
        assertEquals(List.of("tangent"), l.userAttributes());
        assertTrue(l.fragment().contains("in vec2 uv;") && l.fragment().contains("in float lc_FogFragCoord;"), l.fragment());
        // the fragment input no vertex stage writes is an ordinary variable
        assertTrue(l.fragment().contains("float neverWritten = float(0);") && !l.fragment().contains("in float neverWritten"), l.fragment());
        assertTrue(l.fragment().contains("out vec4 lc_FragData[2];"));
        assertTrue(l.fragment().contains("textureLod(diffuse, uv, 0.0)"));
        assertTrue(l.fragment().contains("vec4(texture(diffuse, vec3(uv, 0.5)))"), l.fragment());
        assertTrue(l.fragment().contains("uniform lc_FogParameters lc_Fog;") && l.fragment().contains("lc_Fog.end"));
    }

    @Test
    void fragmentColorWithoutVertexWriteIsPassedThrough() {
        String vs = "void main() { gl_Position = ftransform(); }";
        String fs = "void main() { gl_FragColor = gl_Color; }";
        var l = GlslTranslator.link(vs, fs);
        assertTrue(l.vertex().contains("lc_FrontColor = Color;"), l.vertex());
        assertTrue(l.vertex().contains("in vec4 Color;"));
    }

    @Test
    void modernSourcesAndDirectives() {
        String fs = """
                #version 130
                #extension GL_EXT_gpu_shader4 : enable
                #define PI 3.14159
                #define SAMPLE(t, p) texture2D(t, p)
                in vec2 coord;
                uniform sampler2D t;
                void main() { gl_FragColor = SAMPLE(t, coord) * PI; }
                """;
        String vs = "#version 130\nout vec2 coord;\nvoid main() { coord = gl_MultiTexCoord0.xy; gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex; }";
        var l = GlslTranslator.link(vs, fs);
        assertFalse(l.fragment().contains("\n#extension"), l.fragment());
        assertTrue(l.fragment().contains("#define SAMPLE(t, p) texture(t, p)"), l.fragment());
        assertEquals(130, l.version());
    }

    @Test
    void postChainStagesKeepTheirOwnAttributesAndUniforms() {
        String vs = """
                #version 120
                attribute vec4 Position;
                uniform mat4 ProjMat;
                uniform vec2 OutSize;
                varying vec2 texCoord;
                void main() {
                    vec4 outPos = ProjMat * vec4(Position.xy, 0.0, 1.0);
                    gl_Position = vec4(outPos.xy, 0.2, 1.0);
                    texCoord = Position.xy / OutSize;
                }
                """;
        String fs = """
                #version 120
                uniform sampler2D DiffuseSampler;
                varying vec2 texCoord;
                void main() { gl_FragColor = texture2D(DiffuseSampler, texCoord); }
                """;
        String v = GlslTranslator.stage(GlslTranslator.Stage.VERTEX, vs);
        String f = GlslTranslator.stage(GlslTranslator.Stage.FRAGMENT, fs);
        assertEquals(1, count(v, "in vec4 Position;"), v);
        assertEquals(1, count(v, "uniform mat4 ProjMat;"), v);
        assertFalse(v.contains("in vec3 Position"));
        assertTrue(v.contains("out vec2 texCoord;"));
        assertTrue(f.contains("in vec2 texCoord;") && f.contains("out vec4 lc_FragColor;") && f.contains("texture(DiffuseSampler, texCoord)"), f);
        assertTrue(LegacyShaderSources.isLegacy(vs) && LegacyShaderSources.isLegacy(fs));
        assertFalse(LegacyShaderSources.isLegacy("#version 150\nout vec4 fragColor;\nvoid main() { fragColor = vec4(1.0); }"));
        assertTrue(LegacyShaderSources.isLegacy("#version 150\nout vec4 c;\nuniform sampler2D t;\nvoid main() { c = texture2D(t, vec2(0.0)); }"));
    }

    @Test
    void rejectsBrokenSource() {
        assertThrows(GlslTranslator.GlslException.class, () -> GlslTranslator.link("void main() { /* x", null));
        assertThrows(GlslTranslator.GlslException.class, () -> GlslTranslator.link("float f;", null));
        assertThrows(GlslTranslator.GlslException.class, () -> GlslTranslator.link(null, " "));
    }

    @Test
    void commentsAreNotRewritten() {
        String vs = "void main() { // gl_Vertex stays\n /* gl_Color */ gl_Position = ftransform(); }";
        var l = GlslTranslator.link(vs, null);
        assertTrue(l.vertex().contains("// gl_Vertex stays") && l.vertex().contains("/* gl_Color */"));
    }

    /** Real shader sources of mods, when their jars are around (never committed): everything must translate without a legacy name left. */
    @Test
    void translatesTheShadersOfLocalModJars() throws Exception {
        File root = new File(System.getProperty("user.dir"));
        List<File> jars = new ArrayList<>();
        for (File dir = root; dir != null && jars.isEmpty(); dir = dir.getParentFile()) {
            File issues = new File(dir, "test-mods-issues");
            if (issues.isDirectory()) collect(issues, jars);
            File mods = new File(dir, "test-mods");
            if (mods.isDirectory()) collect(mods, jars);
            if (dir.getParentFile() != null && dir.getParentFile().getName().equals("worktrees")) continue;
        }
        Pattern legacy = Pattern.compile("(?<![A-Za-z0-9_])(gl_(Vertex|Color|Normal|MultiTexCoord\\d|ModelView\\w*|Projection\\w*|NormalMatrix|TextureMatrix"
                + "|TexCoord|FrontColor|FogFragCoord|FragColor|FragData|Fog|LightSource)|texture2D\\w*|ftransform|varying|attribute)(?![A-Za-z0-9_])");
        int programs = 0;
        for (File jar : jars) {
            try (ZipFile z = new ZipFile(jar)) {
                List<String> names = new ArrayList<>();
                z.stream().map(ZipEntry::getName).filter(n -> n.matches("(?i).*/shaders?/.*\\.(vsh|fsh|vert|frag|vs|fs)$")).forEach(names::add);
                for (String name : names) {
                    String base = name.substring(0, name.lastIndexOf('.'));
                    boolean vertex = name.matches("(?i).*\\.(vsh|vert|vs)$");
                    String src = read(z, name);
                    // a mod's own template (Flywheel 0.2's #flwbeginbody / #FLWPrefixFields): GLSL only once the mod expands it at runtime, and that
                    // expanded source is what reaches the translator (its glShaderSource / nglShaderSource); the file itself is not a shader
                    if (TEMPLATE_DIRECTIVE.matcher(src).find()) continue;
                    // a mod's encrypted or packed asset under a shader name (decoded by the mod at runtime) is not GLSL source
                    if (!looksLikeText(src)) continue;
                    GlslTranslator.Linked l;
                    try {
                        l = vertex ? GlslTranslator.link(src, null) : GlslTranslator.link(null, src);
                    } catch (GlslTranslator.GlslException e) {
                        if (e.getMessage().contains("without main") || e.getMessage().contains("#include")) continue; // include libraries, shader packs
                        throw new AssertionError(jar.getName() + ": " + name + ": " + e.getMessage(), e);
                    }
                    String user = vertex ? l.vertex() : l.fragment();
                    for (String line : user.replaceAll("(?s)/\\*.*?\\*/", "").split("\n")) {
                        String code = line.replaceAll("//.*", "");
                        assertFalse(legacy.matcher(code).find(), jar.getName() + ": " + name + ": legacy name left in: " + line);
                    }
                    programs++;
                }
            }
        }
        System.out.println("translated " + programs + " shader stages of " + jars.size() + " local jars");
    }

    /** A preprocessor line GLSL does not have: a mod's template directive, expanded by the mod before compiling. */
    private static final Pattern TEMPLATE_DIRECTIVE = Pattern.compile("(?m)^\\s*#\\s*(?!(?:version|define|undef|if|ifdef|ifndef|else|elif|endif|error|pragma|extension|line|include)\\b)[A-Za-z_]");

    private static void collect(File dir, List<File> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) collect(f, out);
            else if (f.getName().endsWith(".jar")) out.add(f);
        }
    }

    private static boolean looksLikeText(String s) {
        int bad = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\uFFFD' || (c < 0x20 && c != '\n' && c != '\r' && c != '\t' && c != '\f')) bad++;
        }
        return bad * 100 <= s.length();
    }

    private static String read(ZipFile z, String name) throws Exception {
        try (InputStream in = z.getInputStream(z.getEntry(name))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
