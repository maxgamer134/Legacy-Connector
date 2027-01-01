package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Nothing in a translated program is read before it was set: GLSL leaves such a value open, and a driver may give any. */
class GlslFirstValuesTest {
    private static String vertex(String source) {
        return GlslTranslator.link(source, null).vertex();
    }

    private static String fragment(String source) {
        return GlslTranslator.link(null, source).fragment();
    }

    /** The code of the {@code main} the translation adds. */
    private static String main(String code) {
        return code.substring(code.indexOf("\nvoid main() {\n"));
    }

    @Test
    void variablesWithoutAValueStartAtZero() {
        String v = vertex("vec4 Ambient;\nvec4 a, b = vec4(1.0), c;\nvoid main() {\n  highp float s;\n  bool on;\n  mat3 m;\n  for (int i = 0; i < 8; i++) { vec2 inner; Ambient += vec4(inner, s, 1.0); }\n"
                + "  gl_Position = Ambient + a + b + c;\n}\n");
        assertTrue(v.contains("vec4 Ambient = vec4(0);"), v);
        assertTrue(v.contains("vec4 a = vec4(0), b = vec4(1.0), c = vec4(0);"), v);
        assertTrue(v.contains("highp float s = float(0);") && v.contains("bool on = bool(0);") && v.contains("mat3 m = mat3(0);") && v.contains("vec2 inner = vec2(0);"), v);
        assertTrue(v.contains("for (int i = 0; i < 8; i++)"), v);
    }

    /** {@code float pa, a = pa = 0.0;} sets pa itself. */
    @Test
    void aValueSetInTheSameDeclarationStays() {
        String f = fragment("void main() { float pa, a = pa = 0.5; gl_FragColor = vec4(pa + a); }\n");
        assertTrue(f.contains("float pa = float(0), a = pa = 0.5;"), f);
    }

    @Test
    void whatIsNoVariableStaysAsItIs() {
        String f = fragment("#version 130\nprecision highp float;\nstruct Ray { vec3 from; vec3 to; };\nuniform vec4 tint;\nconst float k = 2.0;\nfloat list[3];\nfloat twice(float x);\n"
                + "float twice(in float x) { return x * k; }\nvoid split(vec2 p, out vec2 q) { q = p; }\nvoid main() { Ray r; vec2 o; split(vec2(1.0), o); gl_FragColor = tint * twice(o.x) + list[0] + r.from.x; }\n");
        assertTrue(f.contains("precision highp float;") && f.contains("struct Ray { vec3 from; vec3 to; };") && f.contains("uniform vec4 tint;"), f);
        assertTrue(f.contains("float list[3];") && f.contains("float twice(float x);") && f.contains("void split(vec2 p, out vec2 q) { q = p; }"), f);
        assertTrue(f.contains("vec2 o = vec2(0);"), f);
        assertFalse(main(f).contains("q = "), f);
    }

    @Test
    void outputsAreSetBeforeTheModsCode() {
        var l = GlslTranslator.link("varying vec3 normal;\nvarying float parts[4];\nvoid main() { gl_Position = ftransform(); gl_TexCoord[1] = gl_MultiTexCoord1; gl_FrontColor.rgb = vec3(1.0); }\n",
                "varying vec3 normal;\nvarying float parts[4];\nvoid main() { if (normal.x > 2.0) gl_FragColor = vec4(parts[0]); }\n");
        String v = main(l.vertex()), f = main(l.fragment());
        int code = v.indexOf("lc_user_main();");
        for (String s : new String[] {"normal = vec3(0);", "for (int lc_i = 0; lc_i < 4; lc_i++) parts[lc_i] = float(0);", "lc_FrontColor = vec4(0);", "lc_TexCoord[lc_i] = vec4(0);"})
            assertTrue(v.contains(s) && v.indexOf(s) < code, s + v);
        assertTrue(f.contains("lc_FragColor = vec4(0);\n    lc_user_main();"), f);
    }

    @Test
    void everyFragDataAndEveryOwnOutputIsSet() {
        String f = main(fragment("void main() { gl_FragData[2] = vec4(1.0); }\n"));
        for (int i = 0; i < 3; i++) assertTrue(f.contains("lc_FragData[" + i + "] = vec4(0);"), f);
        f = main(fragment("#version 330 compatibility\nlayout(location = 0) out vec4 first;\nflat in int kind;\nout vec2 second;\nvoid main() { if (kind == 1) first = vec4(1.0); }\n"));
        assertTrue(f.contains("first = vec4(0);") && f.contains("second = vec2(0);") && !f.contains("kind"), f);
    }

    /** An output only one branch of the preprocessor declares is set only there. */
    @Test
    void anOutputThePreprocessorTakesOutIsNotSet() {
        String v = vertex("#ifdef WAVES\nvarying vec2 wave;\n#endif\nvarying vec2 uv;\nvoid main() { gl_Position = ftransform(); }\n");
        assertTrue(v.contains("varying vec2 wave;".replace("varying", "out") + "\n#define lc_set0\n"), v);
        assertTrue(main(v).contains("#ifdef lc_set0\n    wave = vec2(0);\n#endif\n    uv = vec2(0);\n"), v);
    }

    @Test
    void anInputWithoutAWriterBecomesAVariableAndItsNeighboursStay() {
        var l = GlslTranslator.link("varying vec3 a;\nvoid main() { a = vec3(1.0); gl_Position = ftransform(); }\n",
                "varying vec3 a, b;\nvarying float d;\nvoid main() { gl_FragColor = vec4(a + b, d); }\n");
        assertTrue(l.fragment().contains("in vec3 a; vec3 b = vec3(0);"), l.fragment());
        assertTrue(l.fragment().contains("float d = float(0);") && !l.fragment().contains("in float d"), l.fragment());
        assertEquals(1, l.fragment().split("\\bin vec3 a\\b", -1).length - 1, l.fragment());
    }
}
