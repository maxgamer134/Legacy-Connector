package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * What a program's own GLSL version and extensions allow it has after the translation too, and a name the translation uses does not meet the
 * program's own. Compilers that keep to the rules refused each of these.
 */
class GlslVersionAndNamesTest {
    private static final String PLAIN_VERTEX = "void main() { gl_Position = ftransform(); }\n";

    @Test
    void aLaterVersionStaysAndItsExtensionsStayOn() {
        var l = GlslTranslator.link("#version 330\n#extension GL_ARB_separate_shader_objects : require\nlayout(location = 0) in vec2 p;\n"
                + "layout(location = 0) out vec2 uv;\nvoid main() { gl_Position = vec4(p, 1.0, 1.0); uv = p; }\n",
                "#version 450 core\n#extension GL_ARB_derivative_control : enable\nlayout(location = 0) in vec2 uv;\nlayout(location = 0) out vec4 c;\n"
                + "void main() { c = vec4(dFdxFine(uv), 0.0, 1.0); }\n");
        // a missing extension is no error by itself: enable, also where the source said require
        assertTrue(l.vertex().startsWith("#version 330\n#extension GL_ARB_separate_shader_objects : enable\n"), l.vertex());
        assertTrue(l.vertex().contains("\n#extension GL_ARB_separate_shader_objects : enable\n"), l.vertex());
        assertFalse(l.vertex().contains("\n#extension GL_ARB_separate_shader_objects : require"), l.vertex());
        assertTrue(l.fragment().startsWith("#version 450\n#extension GL_ARB_derivative_control : enable\n"), l.fragment());
    }

    /** An old-style vertex stage without a fragment stage, and a storage block: GLSL 4.30 has them, 1.50 refuses the block. */
    @Test
    void aStorageBlockKeepsTheVersionThatHasIt() {
        String v = GlslTranslator.link("#version 430\nlayout(location = 0) in vec3 point;\nlayout(std430, binding = 2) buffer Moved {\n    writeonly float moved[];\n};\n"
                + "out vec3 kept;\nvoid main() { kept = point; moved[gl_VertexID] = point.x; gl_Position = vec4(point, 1.0); }\n", null).vertex();
        assertTrue(v.startsWith("#version 430\n"), v);
        assertTrue(v.contains("layout(std430, binding = 2) buffer Moved {") && v.contains("writeonly float moved[];"), v);
        assertFalse(v.contains("\n#extension"), v);
    }

    @Test
    void theFineDerivativesStayOnBesideVersion330() {
        String f = GlslTranslator.withAlphaTest(GlslTranslator.link("#version 330 core\nin vec2 p;\nout vec2 uv;\nvoid main() { uv = p; gl_Position = vec4(p, 0.0, 1.0); }\n",
                "#version 330 core\n#extension GL_ARB_derivative_control : enable\nin vec2 uv;\nout vec4 c;\nvoid main() { c = vec4(dFdxFine(uv.x)); }\n").fragment());
        assertTrue(f.startsWith("#version 330\n#extension GL_ARB_derivative_control : enable\n"), f);
    }

    @Test
    void anOlderVersionBecomes150() {
        for (String version : new String[] {"", "#version 110\n", "#version 120\n", "#version 140\n", "#version 150 compatibility\n", "#version 300 es\n"}) {
            String v = GlslTranslator.link(version + PLAIN_VERTEX, null).vertex();
            assertTrue(v.startsWith("#version 150\n"), version + v);
        }
    }

    @Test
    void anExtensionSwitchedOffOrTakenInIsNotAskedFor() {
        String f = GlslTranslator.link(null, "#version 120\n#extension all : warn\n#extension GL_ARB_gpu_shader5 : disable\n#extension GL_ARB_texture_rectangle : enable\n"
                + "#extension GL_EXT_gpu_shader4 : enable\nvoid main() { gl_FragColor = vec4(1.0); }\n").fragment();
        assertFalse(f.contains("\n#extension"), f);
    }

    @Test
    void theAlphaTestStandsAfterTheExtensions() {
        String f = GlslTranslator.withAlphaTest(GlslTranslator.link(null,
                "#version 120\n#extension GL_ARB_gpu_shader5 : enable\n#extension GL_ARB_shading_language_packing : enable\nvoid main() { gl_FragColor = vec4(1.0); }\n").fragment());
        assertTrue(f.startsWith("#version 150\n#extension GL_ARB_gpu_shader5 : enable\n#extension GL_ARB_shading_language_packing : enable\nuniform float lc_AlphaRef;\n"), f);
    }

    @Test
    void aSamplerNamedTextureDoesNotHideTheLookup() {
        String fs = "#version 130\nuniform sampler2D texture;\nvoid main() { gl_FragColor = texture2D(texture, vec2(textureSize(texture, 0))); }\n";
        var l = GlslTranslator.link(null, fs);
        assertTrue(l.fragment().contains("uniform sampler2D lc_r_texture;"), l.fragment());
        assertTrue(l.fragment().contains("lc_FragColor = texture(lc_r_texture, vec2(textureSize(lc_r_texture, 0)))"), l.fragment());
        assertEquals("texture", l.uniforms().get(0).name()); // the mod asks for its own name
    }

    @Test
    void aCallOfTextureStaysTheFunctionInLaterSources() {
        String f = GlslTranslator.link(null, "#version 130\nuniform sampler2D a;\n#define LOOK(p) texture(a, p)\nvec4 first(sampler2D texture) { return texture2D(texture, vec2(0.0)); }\n"
                + "void main() { gl_FragColor = first(a) + texture(a, vec2(1.0)) + LOOK(vec2(0.5)); }\n").fragment();
        assertTrue(f.contains("vec4 first(sampler2D lc_r_texture) { return texture(lc_r_texture, vec2(0.0)); }"), f);
        assertTrue(f.contains("first(a) + texture(a, vec2(1.0)) + LOOK(vec2(0.5))") && f.contains("#define LOOK(p) texture(a, p)"), f);
        // without an old lookup nothing is hidden: a definition of the game may name the sampler
        String same = GlslTranslator.link(null, "#version 130\nuniform sampler2D texture;\nvoid main() { gl_FragColor = texelFetch(texture, ivec2(0), 0); }\n").fragment();
        assertFalse(same.contains("lc_r_"), same);
    }

    @Test
    void functionsOfGpuShader4HaveTheirLaterNames() {
        String f = GlslTranslator.link(null, "#version 120\n#extension GL_EXT_gpu_shader4 : enable\nuniform sampler2D s;\nvarying vec2 t;\nvoid main() {\n"
                + "  ivec2 n = textureSize2D(s, 0);\n  unsigned int u = 1u;\n"
                + "  gl_FragData[0] = texelFetch2D(s, ivec2(t * vec2(n)), 0) + texture2DOffset(s, t, ivec2(1)) + texture2DLodOffset(s, t, 0.0, ivec2(1));\n}\n").fragment();
        assertTrue(f.contains("ivec2 n = textureSize(s, 0);") && f.contains("uint u = 1u;"), f);
        assertTrue(f.contains("texelFetch(s, ivec2(t * vec2(n)), 0) + textureOffset(s, t, ivec2(1)) + textureLodOffset(s, t, 0.0, ivec2(1))"), f);
        // a function of the mod with such a name, where the extension is not on
        String own = GlslTranslator.link(null, "ivec2 textureSize2D(int a) { return ivec2(a); }\nvoid main() { gl_FragColor = vec4(textureSize2D(1).x); }\n").fragment();
        assertTrue(own.contains("ivec2 textureSize2D(int a)") && own.contains("vec4(textureSize2D(1).x)"), own);
    }

    @Test
    void aProgramsOwnPositionIsNotTheAttribute() {
        var l = GlslTranslator.link("uniform vec4 Position;\nvarying vec3 Normal;\nvoid main() { Normal = gl_Normal + Position.xyz; gl_Position = ftransform(); }\n",
                "varying vec3 Normal;\nvoid main() { gl_FragColor = vec4(Normal, 1.0); }\n");
        assertTrue(l.vertex().contains("in vec3 Position;") && l.vertex().contains("uniform vec4 lc_r_Position;"), l.vertex());
        assertTrue(l.vertex().contains("in vec3 Normal;") && l.vertex().contains("out vec3 lc_r_Normal;") && l.vertex().contains("lc_r_Normal = Normal + lc_r_Position.xyz;"), l.vertex());
        assertTrue(l.fragment().contains("in vec3 lc_r_Normal;") && l.fragment().contains("vec4(lc_r_Normal, 1.0)"), l.fragment());
        assertEquals("Position", l.uniforms().get(0).name());
    }

    @Test
    void anAttributeTheProgramDeclaresIsTheGames() {
        String v = GlslTranslator.link("attribute vec4 Position;\nvoid main() { gl_Position = Position; }\n", null).vertex();
        assertTrue(v.contains("in vec4 Position;") && !v.contains("lc_r_"), v);
        // one stage alone keeps its names: the partner and the definition of the program name them
        String alone = GlslTranslator.stage(GlslTranslator.Stage.VERTEX, "#version 120\nvarying vec4 Color;\nvoid main() { Color = vec4(1.0); gl_Position = ftransform(); }\n");
        assertTrue(alone.contains("out vec4 Color;") && !alone.contains("lc_r_"), alone);
    }

    /** What a driver answers that knows the uniforms with these names only. */
    private static int asked(String name, String... there) {
        return GlslTranslator.location(name, n -> java.util.List.of(there).indexOf(n));
    }

    @Test
    void aMemberOfAStructureKeepsItsName() {
        var l = GlslTranslator.link("struct Light { vec3 Position; vec3 Color, Normal[2]; };\nuniform Light light;\nuniform vec4 Position;\n#define AT light . Position\n"
                + "void main() { gl_Position = ftransform() + Position + vec4(light.Position + AT + light.Normal[1], 0.0); gl_FrontColor = vec4(light.Color, 1.0); }\n", null);
        assertTrue(l.vertex().contains("struct Light { vec3 Position; vec3 Color, Normal[2]; };"), l.vertex());
        assertTrue(l.vertex().contains("uniform vec4 lc_r_Position;") && l.vertex().contains("+ lc_r_Position + vec4(light.Position + AT + light.Normal[1], 0.0)"), l.vertex());
        assertTrue(l.vertex().contains("#define AT light . Position"), l.vertex());
        assertEquals(0, asked("light.Position", "light.Position", "lc_r_Position"));
        assertEquals(1, asked("Position", "light.Position", "lc_r_Position"));
    }

    @Test
    void aSamplerInAStructureKeepsItsName() {
        for (String version : new String[] {"", "#version 130\n"}) {
            String f = GlslTranslator.link(null, version + "struct Material { sampler2D texture; float inverse; };\nuniform Material material;\n"
                    + "void main() { gl_FragColor = texture2D(material.texture, vec2(0.0)) * material.inverse; }\n").fragment();
            assertTrue(f.contains("struct Material { sampler2D texture; float inverse; };") && f.contains("texture(material.texture, vec2(0.0)) * material.inverse"), f);
        }
    }

    /** A keyword of 1.50 is none for a member either: it is renamed, and found by the mod's name. */
    @Test
    void aMemberNamedLikeAKeywordIsFoundByItsOldName() {
        String f = GlslTranslator.link(null, "struct Noise { float sample; };\nuniform Noise noise[2];\nvoid main() { gl_FragColor = vec4(noise[1].sample); }\n").fragment();
        assertTrue(f.contains("float lc_r_sample;") && f.contains("noise[1].lc_r_sample"), f);
        assertEquals(0, asked("noise[1].sample", "noise[1].lc_r_sample"));
        assertEquals(0, asked("texture.sample", "lc_r_texture.lc_r_sample"));
        assertEquals(-1, asked("noise[1].other", "noise[1].lc_r_sample"));
    }

    @Test
    void theMembersOfABlockAreVariablesUnlessItHasAName() {
        String main = "void main() { gl_Position = ftransform() + ";
        String open = GlslTranslator.link("#version 140\nuniform Block { vec4 Position; };\nuniform vec4 a;\nin vec4 b;\n" + main + "Position; }\n", null).vertex();
        assertTrue(open.contains("{ vec4 lc_r_Position; };") && open.contains("+ lc_r_Position;"), open);
        String named = GlslTranslator.link("#version 140\nuniform Block { vec4 Position; } block;\n" + main + "block.Position; }\n", null).vertex();
        assertTrue(named.contains("{ vec4 Position; } block;") && named.contains("+ block.Position;"), named);
    }

    /** OpenGL ends at 4.1 on one system: a stage that names 4.60 is tried as 4.10 there, and was tried as 1.50 before. */
    @Test
    void aVersionTheDriverHasNotBecomesItsLatest() {
        String source = "#version 460\nvoid main() { gl_Position = vec4(0.0); }\n";
        try {
            GlslTranslator.offered("4.10");
            assertTrue(GlslTranslator.link(source, null).vertex().startsWith("#version 410\n"));
            assertTrue(GlslTranslator.link(source.replace("460", "330"), null).vertex().startsWith("#version 330\n"));
            GlslTranslator.offered("4.60.0 some driver 26.8.1");
            assertTrue(GlslTranslator.link(source, null).vertex().startsWith("#version 460\n"));
            GlslTranslator.offered("1.40");
            assertTrue(GlslTranslator.link(source, null).vertex().startsWith("#version 150\n"));
        } finally {
            GlslTranslator.offered(null);
        }
        assertTrue(GlslTranslator.link(source, null).vertex().startsWith("#version 460\n"));
    }

    /** Both places that look a mod's uniform up on the driver ask through that one method, for every name. */
    @Test
    void theLookupsOfBothLayersGoThroughIt() throws Exception {
        for (String[] place : new String[][] {{"core/glsl/LegacyProgramShader", "real"}, {"v1_16_5/client/RawPrograms1165", "glGetUniformLocation"},
                {"v1_16_5/client/RawPrograms1165", "glGetUniformLocationARB"}}) {
            var node = new org.objectweb.asm.tree.ClassNode();
            try (var in = GlslVersionAndNamesTest.class.getResourceAsStream("/org/kylebeep/legacyconnector/" + place[0] + ".class")) {
                new org.objectweb.asm.ClassReader(in).accept(node, 0);
            }
            int calls = 0;
            for (var m : node.methods) {
                if (!m.name.equals(place[1])) continue;
                for (var i : m.instructions) {
                    if (i instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.endsWith("/GlslTranslator") && call.name.equals("location")) calls++;
                }
            }
            assertEquals(1, calls, place[0] + "." + place[1]);
        }
    }
}
