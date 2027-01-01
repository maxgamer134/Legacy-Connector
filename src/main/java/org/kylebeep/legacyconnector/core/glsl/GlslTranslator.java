package org.kylebeep.legacyconnector.core.glsl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Translates the GLSL of legacy mods (GLSL 1.10 / 1.20 / 1.30 of the OpenGL compatibility profile, with or without a {@code #version}
 * line) to {@code #version 150} core, for the program of a vertex and a fragment stage together (the stages are linked, so built-in
 * varyings such as {@code gl_TexCoord} and {@code gl_FrontColor} must agree between them).
 *
 * <p>Pure Java, no Minecraft or GL types, so it is unit tested with plain strings. What the translated programs expect from the
 * host (the attributes and uniforms the layer feeds) is documented at {@link Linked}.
 *
 * <p>Mapping of the fixed-function built-ins: {@code gl_Vertex}, {@code gl_Color}, {@code gl_Normal} and {@code gl_MultiTexCoord0/1}
 * (1 = the lightmap coordinates) become the vertex attributes {@code Position}, {@code Color}, {@code Normal}, {@code UV0} and
 * {@code UV2} of the game's vertex formats; {@code gl_ModelViewMatrix}, {@code gl_ProjectionMatrix}, {@code gl_ModelViewProjectionMatrix},
 * {@code gl_NormalMatrix}, {@code gl_TextureMatrix[0]} and {@code ftransform()} use the game's {@code ModelViewMat}, {@code ProjMat}
 * and {@code TextureMat}; {@code gl_TexCoord[n]}, {@code gl_FrontColor}, {@code gl_FogFragCoord} become declared stage interfaces
 * ({@code lc_TexCoord}, {@code lc_FrontColor}, {@code lc_FogFragCoord}); {@code gl_FragColor} and {@code gl_FragData[n]} become declared
 * fragment outputs; {@code gl_Fog}, {@code gl_LightSource[]}, {@code gl_LightModel}, {@code gl_FrontMaterial} become uniforms ({@code lc_Fog}
 * ...) the host sets. The old texture functions ({@code texture2D}, {@code texture2DLod}, {@code textureCube}, {@code shadow2D} ...) map to
 * {@code texture*}; {@code attribute}/{@code varying} become {@code in}/{@code out}.
 */
public final class GlslTranslator {
    private GlslTranslator() {}

    public enum Stage { VERTEX, FRAGMENT }

    /** Thrown for source the translator cannot make sense of (the program then stays unshaded). */
    public static final class GlslException extends RuntimeException {
        public GlslException(String message) {
            super(message);
        }
    }

    /** A uniform of the translated program as declared by the mod's source (struct members and arrays by their base name). */
    public record UniformDecl(String type, String name, int arraySize) {
        public boolean isSampler() {
            return type.startsWith("sampler") || type.startsWith("isampler") || type.startsWith("usampler");
        }
    }

    /**
     * The translated program.
     *
     * <p>Attributes it reads (named as the game's vertex formats name their elements): {@code vec3 Position}, {@code vec4 Color},
     * {@code vec2 UV0}, {@code ivec2 UV1} (unused), {@code ivec2 UV2} (lightmap), {@code vec3 Normal}. Uniforms the host sets:
     * {@code mat4 ModelViewMat, ProjMat, TextureMat}, {@code sampler2D Sampler0} (only in generated fixed-function stages), the fog
     * ({@code lc_Fog} struct), light ({@code lc_LightSource[8]}, {@code lc_LightModel}, {@code lc_FrontMaterial}, products) structs, and
     * the mod's own uniforms by their names. {@code fixedVertex}/{@code fixedFragment} tell that a stage was generated.
     */
    public record Linked(String vertex, String fragment, List<UniformDecl> uniforms, List<String> userAttributes, boolean fixedVertex,
            boolean fixedFragment, boolean usesSampler0, int version) {}

    // ------------------------------------------------------------------ lexer

    private enum T { WS, COMMENT, PP, IDENT, NUMBER, PUNCT }

    private record Tok(T type, String text) {}

    private static List<Tok> lex(String s) {
        List<Tok> out = new ArrayList<>();
        int n = s.length(), i = 0;
        boolean lineStart = true;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\n') {
                out.add(new Tok(T.WS, "\n"));
                i++;
                lineStart = true;
            } else if (c == ' ' || c == '\t' || c == '\r' || c == '\f' || c == '\u000b' || c == '﻿') {
                int j = i + 1;
                while (j < n && (s.charAt(j) == ' ' || s.charAt(j) == '\t' || s.charAt(j) == '\r')) j++;
                out.add(new Tok(T.WS, s.substring(i, j)));
                i = j;
            } else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
                int j = s.indexOf('\n', i);
                if (j < 0) j = n;
                out.add(new Tok(T.COMMENT, s.substring(i, j)));
                i = j;
            } else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                int j = s.indexOf("*/", i + 2);
                if (j < 0) throw new GlslException("unterminated comment");
                out.add(new Tok(T.COMMENT, s.substring(i, j + 2)));
                i = j + 2;
            } else if (c == '#' && lineStart) {
                int j = i;
                while (j < n) {
                    char d = s.charAt(j);
                    if (d == '\\' && j + 1 < n && (s.charAt(j + 1) == '\n' || s.charAt(j + 1) == '\r')) {
                        j += (s.charAt(j + 1) == '\r' && j + 2 < n && s.charAt(j + 2) == '\n') ? 3 : 2;
                        continue;
                    }
                    if (d == '\n') break;
                    if (d == '/' && j + 1 < n && s.charAt(j + 1) == '*') {
                        // a block comment inside a directive line may span lines
                        int e = s.indexOf("*/", j + 2);
                        if (e < 0) throw new GlslException("unterminated comment");
                        j = e + 2;
                        continue;
                    }
                    j++;
                }
                out.add(new Tok(T.PP, s.substring(i, j)));
                i = j;
            } else if (Character.isLetter(c) || c == '_') {
                int j = i + 1;
                while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
                out.add(new Tok(T.IDENT, s.substring(i, j)));
                i = j;
                lineStart = false;
            } else if (Character.isDigit(c) || c == '.' && i + 1 < n && Character.isDigit(s.charAt(i + 1))) {
                int j = i + 1;
                boolean hex = c == '0' && j < n && (s.charAt(j) == 'x' || s.charAt(j) == 'X');
                while (j < n) {
                    char d = s.charAt(j);
                    if (Character.isLetterOrDigit(d) || d == '.' || d == '_') j++;
                    else if ((d == '+' || d == '-') && !hex && (s.charAt(j - 1) == 'e' || s.charAt(j - 1) == 'E')) j++;
                    else break;
                }
                out.add(new Tok(T.NUMBER, s.substring(i, j)));
                i = j;
                lineStart = false;
            } else {
                out.add(new Tok(T.PUNCT, String.valueOf(c)));
                i++;
                lineStart = false;
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ per stage analysis

    /** What one stage's source uses; collected while it is rewritten. */
    private static final class Info {
        final Stage stage;
        final StringBuilder body = new StringBuilder();
        final Set<String> needs = new LinkedHashSet<>();
        final Map<String, String> varyings = new LinkedHashMap<>(); // name -> declaration text without the qualifier: "vec2 name" / "float name[4]"
        final List<UniformDecl> uniforms = new ArrayList<>();
        final List<String> userAttributes = new ArrayList<>();
        /** Names the source declares itself as attributes or uniforms (not declared again for a built-in that needs them). */
        final Set<String> declared = new LinkedHashSet<>();
        int maxTexCoord = -1;
        int maxFragData = -1;
        boolean dynTexCoord, dynFragData;
        boolean usesFragColor, writesFrontColor, readsFrontColor, writesFogCoord, readsFogCoord, writesTexCoord, readsTexCoord;
        boolean hasMain;
        int version = 110;
        /** {@code #version 300 es}: no desktop version. */
        boolean es;
        /** The extensions the source switches on that its translation still needs, in order. */
        final Set<String> extensions = new LinkedHashSet<>();
        /** GL_EXT_gpu_shader4 or GL_EXT_texture_array is on: its function names are GLSL 1.50's under longer names. */
        boolean longNames;
        /** What {@code main} sets before the mod's code runs: the outputs the source declares. */
        final StringBuilder outputs = new StringBuilder();
        int macros;
        String location = "";

        Info(Stage stage) {
            this.stage = stage;
        }
    }

    private static final Pattern VERSION = Pattern.compile("^#\\s*version\\s+(\\d+)");
    private static final Pattern DEFINE = Pattern.compile("^(#\\s*define\\s+[A-Za-z_][A-Za-z0-9_]*(?:\\([^)]*\\))?)(.*)$", Pattern.DOTALL);

    private static final Map<String, String> RENAME_FUNCTIONS = Map.ofEntries(
            Map.entry("texture1D", "texture"), Map.entry("texture2D", "texture"), Map.entry("texture3D", "texture"),
            Map.entry("textureCube", "texture"), Map.entry("texture2DRect", "texture"),
            Map.entry("texture1DLod", "textureLod"), Map.entry("texture2DLod", "textureLod"), Map.entry("texture3DLod", "textureLod"),
            Map.entry("textureCubeLod", "textureLod"), Map.entry("texture2DRectLod", "textureLod"),
            Map.entry("texture1DProj", "textureProj"), Map.entry("texture2DProj", "textureProj"), Map.entry("texture3DProj", "textureProj"),
            Map.entry("texture2DRectProj", "textureProj"),
            Map.entry("texture1DProjLod", "textureProjLod"), Map.entry("texture2DProjLod", "textureProjLod"),
            Map.entry("texture3DProjLod", "textureProjLod"),
            Map.entry("texture2DLodOffset", "textureLodOffset"), Map.entry("texture2DProjOffset", "textureProjOffset"),
            Map.entry("texture2DGrad", "textureGrad"), Map.entry("texture2DProjGrad", "textureProjGrad"));

    private static final Map<String, String> SIMPLE = new LinkedHashMap<>();
    static {
        SIMPLE.put("gl_Normal", "Normal");
        SIMPLE.put("gl_Vertex", "(vec4(Position, 1.0))");
        SIMPLE.put("gl_MultiTexCoord0", "(vec4(UV0, 0.0, 1.0))");
        SIMPLE.put("gl_MultiTexCoord1", "(vec4(vec2(UV2), 0.0, 1.0))");
        for (int i = 2; i < 8; i++) SIMPLE.put("gl_MultiTexCoord" + i, "(vec4(0.0, 0.0, 0.0, 1.0))");
        SIMPLE.put("gl_SecondaryColor", "(vec4(0.0, 0.0, 0.0, 1.0))");
        SIMPLE.put("gl_FogCoord", "0.0");
        SIMPLE.put("gl_NormalScale", "1.0"); // GL_RESCALE_NORMAL's factor: 1 unless a mod rescales normals, which the core profile cannot
        SIMPLE.put("gl_ModelViewMatrix", "ModelViewMat");
        SIMPLE.put("gl_ProjectionMatrix", "ProjMat");
        SIMPLE.put("gl_ModelViewProjectionMatrix", "(ProjMat * ModelViewMat)");
        SIMPLE.put("gl_NormalMatrix", "(transpose(inverse(mat3(ModelViewMat))))");
        SIMPLE.put("gl_ModelViewMatrixInverse", "(inverse(ModelViewMat))");
        SIMPLE.put("gl_ProjectionMatrixInverse", "(inverse(ProjMat))");
        SIMPLE.put("gl_ModelViewProjectionMatrixInverse", "(inverse(ProjMat * ModelViewMat))");
        SIMPLE.put("gl_ModelViewMatrixTranspose", "(transpose(ModelViewMat))");
        SIMPLE.put("gl_ProjectionMatrixTranspose", "(transpose(ProjMat))");
        SIMPLE.put("gl_ModelViewProjectionMatrixTranspose", "(transpose(ProjMat * ModelViewMat))");
        SIMPLE.put("gl_ModelViewMatrixInverseTranspose", "(transpose(inverse(ModelViewMat)))");
        SIMPLE.put("gl_ProjectionMatrixInverseTranspose", "(transpose(inverse(ProjMat)))");
        SIMPLE.put("gl_MaxLights", "8");
        SIMPLE.put("gl_MaxTextureUnits", "8");
        SIMPLE.put("gl_MaxTextureCoords", "8");
        SIMPLE.put("gl_MaxClipPlanes", "6");
        SIMPLE.put("gl_MaxVaryingFloats", "60");
        SIMPLE.put("gl_BackColor", "lc_BackColor");
        SIMPLE.put("gl_BackSecondaryColor", "lc_BackColor");
        SIMPLE.put("gl_FrontSecondaryColor", "lc_BackColor");
        SIMPLE.put("gl_ClipVertex", "lc_ClipVertex");
    }

    /** The built-in each simple replacement needs declared (attributes, uniforms). */
    private static void needsOf(String builtin, Info in) {
        switch (builtin) {
            case "gl_Normal" -> in.needs.add("Normal");
            case "gl_Vertex" -> in.needs.add("Position");
            case "gl_MultiTexCoord0" -> in.needs.add("UV0");
            case "gl_MultiTexCoord1" -> in.needs.add("UV2");
            case "gl_ModelViewMatrix", "gl_ModelViewMatrixInverse", "gl_ModelViewMatrixTranspose", "gl_ModelViewMatrixInverseTranspose",
                    "gl_NormalMatrix" -> in.needs.add("ModelViewMat");
            case "gl_ProjectionMatrix", "gl_ProjectionMatrixInverse", "gl_ProjectionMatrixTranspose", "gl_ProjectionMatrixInverseTranspose" ->
                    in.needs.add("ProjMat");
            case "gl_ModelViewProjectionMatrix", "gl_ModelViewProjectionMatrixInverse", "gl_ModelViewProjectionMatrixTranspose" -> {
                in.needs.add("ModelViewMat");
                in.needs.add("ProjMat");
            }
            case "gl_BackColor", "gl_BackSecondaryColor", "gl_FrontSecondaryColor" -> in.needs.add("lc_BackColor");
            case "gl_ClipVertex" -> in.needs.add("lc_ClipVertex");
            default -> {
            }
        }
    }

    /** Prefix of a name the mod declared that GLSL 1.50 took for itself; uniforms keep their own name towards the mod ({@link UniformDecl}). */
    public static final String RENAMED = "lc_r_";
    /** Names 1.10/1.20 code could use for its variables that 1.50 made keywords, reserved words or (texture, inverse) built-in functions. */
    private static final Pattern TAKEN_NAME = Pattern.compile("\\b(?!return\\b|else\\b)[A-Za-z_]\\w*\\s+(texture|inverse|smooth|flat|noperspective|layout|common|"
            + "partition|active|filter|sample|precise|patch|subroutine)\\s*[;=,)\\[]");
    /** Those no member of a structure may have either: the keywords and reserved words. */
    private static final Pattern TAKEN_MEMBER = Pattern.compile("\\.(smooth|flat|noperspective|layout|common|partition|active|filter|sample|precise|patch|subroutine)\\b");

    /**
     * The location of a uniform under the name the mod gave it, or -1; {@code driver} looks a name of the translated source up. A variable and a
     * member have a name of their own there when GLSL 1.50 took the mod's ({@link #RENAMED}): {@code "sample"}, {@code "light[0].sample"}.
     */
    public static int location(String name, ToIntFunction<String> driver) {
        int l = driver.applyAsInt(name);
        if (l < 0) l = driver.applyAsInt(RENAMED + name);
        if (l >= 0) return l;
        String members = TAKEN_MEMBER.matcher(name).replaceAll("." + RENAMED + "$1");
        if (members.equals(name)) return l;
        l = driver.applyAsInt(members);
        return l >= 0 ? l : driver.applyAsInt(RENAMED + members);
    }
    private static final Pattern TEXCOORD_REDECLARED = Pattern.compile("\\bvarying\\s+vec4\\s+gl_TexCoord\\s*\\[\\s*\\w*\\s*\\]\\s*;");
    /** The compatibility profile let a stage declare {@code gl_FragColor} itself; the translation declares its output. */
    private static final Pattern FRAGCOLOR_REDECLARED = Pattern.compile("\\bout\\s+(?:(?:highp|mediump|lowp)\\s+)?vec4\\s+gl_FragColor\\s*;");
    private static final Pattern LOCATION = Pattern.compile("\\blayout\\s*\\([^)]*\\blocation\\b");
    private static final String VERSION_LINE = "#version 150\n";

    /**
     * The first lines of a translated stage. A source for GLSL 1.50 or older becomes 1.50; a later one keeps its version (only the removed names are
     * translated), since what it declares is allowed by that version: 1.50 has no {@code layout(location = n)} on a varying or a uniform, and a
     * compiler that keeps to the rules refuses it. The extensions the source switched on stay on, {@code enable} also for {@code require}: in the
     * game's context some are missing whose functions are part of the version, and a missing one is no error before something of it is used.
     * {@code layout(location = n)} on attributes and outputs came with GLSL 3.30: before, the extension allows it. A version the driver does not
     * offer (4.20 and later where OpenGL ends at 4.1) is refused whatever the source uses of it: such a stage is tried as the latest there is.
     */
    private static String withHead(String code, Info in) {
        if (!code.startsWith(VERSION_LINE)) return code;
        int version = in == null || in.es ? 150 : Math.max(150, Math.min(in.version, offered));
        StringBuilder head = new StringBuilder("#version ").append(version).append('\n');
        if (version < 330 && LOCATION.matcher(code).find() && (in == null || !in.extensions.contains(LOCATION_EXTENSION))) head.append(extension(LOCATION_EXTENSION));
        if (in != null) for (String e : in.extensions) head.append(extension(e));
        return head + code.substring(VERSION_LINE.length());
    }

    private static volatile int offered = Integer.MAX_VALUE;

    /** What the driver calls its GLSL version ({@code "4.10"}, {@code "4.60.5 ..."}); a text that says none changes nothing. */
    public static void offered(String shadingLanguageVersion) {
        Matcher m = shadingLanguageVersion == null ? null : OFFERED.matcher(shadingLanguageVersion);
        offered = m != null && m.find() ? Integer.parseInt(m.group(1)) * 100 + Integer.parseInt(m.group(2)) : Integer.MAX_VALUE;
    }

    private static final Pattern OFFERED = Pattern.compile("(\\d)\\.(\\d\\d)");

    private static String extension(String name) {
        return "#extension " + name + " : enable\n";
    }

    private static final String LOCATION_EXTENSION = "GL_ARB_explicit_attrib_location";
    private static final Pattern EXTENSION = Pattern.compile("^#\\s*extension\\s+(\\w+)\\s*:\\s*(\\w+)");
    /** Extensions GLSL 1.50 took in whole; the first two under shorter function names ({@link #shortName}). */
    private static final Set<String> TAKEN_IN = Set.of("GL_EXT_gpu_shader4", "GL_EXT_texture_array", "GL_ARB_texture_rectangle");
    /** The lookups of GL_EXT_gpu_shader4 and GL_EXT_texture_array named by their sampler. */
    private static final Pattern LONG_NAME = Pattern.compile("(texelFetch|textureSize|texture)(?:1DArray|2DArray|2DRect|1D|2D|3D|Cube|Buffer)"
            + "((?:Proj)?(?:Lod|Grad)?(?:Offset)?)");

    /**
     * GLSL 1.50's name of a function of GL_EXT_gpu_shader4 or GL_EXT_texture_array, or null. The size of a rectangle or buffer texture had a level
     * there that 1.50's has not, and the shadow lookups gave a vec4: not translated.
     */
    private static String shortName(String id) {
        if (id.equals("textureSize2DRect") || id.equals("textureSizeBuffer")) return null;
        Matcher m = LONG_NAME.matcher(id);
        return m.matches() ? m.group(1) + m.group(2) : null;
    }

    private static final Pattern SOURCE_VERSION = Pattern.compile("(?m)^\\s*#\\s*version\\s+(\\d+)");
    /** The old lookups that become {@code texture}, and the matrices that become a call of {@code inverse}. */
    private static final Pattern BECOMES_TEXTURE = Pattern.compile("\\b(?:texture(?:1D|2D|3D|Cube|2DRect)|shadow(?:1D|2D|2DRect))\\b");
    private static final Pattern BECOMES_INVERSE = Pattern.compile("\\bgl_(?:NormalMatrix|\\w*MatrixInverse\\w*)\\b");

    private static String withoutComments(String s) {
        return s.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\\n]*", " ");
    }

    /**
     * The source with what only its own version allowed taken out: a redeclared {@code gl_TexCoord[n]} (the translation declares it) and variables
     * with names the translation needs for something else, renamed wherever the source itself declares them. Before GLSL 1.30 those are all names
     * 1.50 took ({@code uniform sampler2D texture;}). Later sources could not use the keywords, but a variable may hide a function
     * there: {@code texture} beside {@code texture2D}, which becomes {@code texture}; a call of that name is the function. {@code own}: names the
     * translation gives its attributes that the program has for other things. A member of a structure hides nothing and keeps its name, unless the
     * name is a keyword now: the mod asks for {@code light.Position}.
     */
    private static String prepare(String source, Set<String> own) {
        String s = TEXCOORD_REDECLARED.matcher(source).replaceAll("");
        s = FRAGCOLOR_REDECLARED.matcher(s).replaceAll("");
        Matcher v = SOURCE_VERSION.matcher(s);
        boolean functions = v.find() && Integer.parseInt(v.group(1)) >= 130;
        Set<String> names = new LinkedHashSet<>(own);
        List<Tok> toks = lex(s);
        java.util.BitSet members = members(toks);
        String code = withoutComments(s);
        Matcher m = TAKEN_NAME.matcher(code);
        while (m.find()) {
            String name = m.group(1);
            if (!functions || name.equals("texture") && BECOMES_TEXTURE.matcher(code).find() || name.equals("inverse") && BECOMES_INVERSE.matcher(code).find()) names.add(name);
        }
        if (names.isEmpty()) return s;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < toks.size(); i++) {
            Tok t = toks.get(i);
            String text = t.text;
            if (t.type == T.IDENT && names.contains(text) && (!members.get(i) || keyword(text))) {
                int next = nextSig(toks, i);
                if (!functions || next >= toks.size() || !toks.get(next).text.equals("(")) out.append(RENAMED);
            }
            if (t.type == T.PP) for (String n : names) text = text.replaceAll((keyword(n) ? "" : "(?<!\\.\\s{0,9})") + "\\b" + n + "\\b" + (functions ? "(?!\\s*\\()" : ""), RENAMED + n);
            out.append(text);
        }
        return out.toString();
    }

    private static boolean keyword(String name) {
        return TAKEN_MEMBER.matcher("." + name).matches();
    }

    /**
     * The tokens that name a member: after a dot, and declared in a structure or in a block with a name of its own ({@code uniform Lights { vec3
     * Position; } lights;}). Without one the members of a block are variables.
     */
    private static java.util.BitSet members(List<Tok> toks) {
        java.util.BitSet out = new java.util.BitSet();
        for (int i = 0; i < toks.size(); i++) {
            Tok t = toks.get(i);
            if (t.type == T.IDENT) {
                int before = prevSig(toks, i);
                if (before >= 0 && toks.get(before).text.equals(".")) out.set(i);
            }
            if (!t.text.equals("{")) continue;
            int name = prevSig(toks, i), word = name < 0 ? -1 : prevSig(toks, name);
            boolean struct = name >= 0 && toks.get(name).text.equals("struct") || word >= 0 && toks.get(word).text.equals("struct");
            boolean block = word >= 0 && Set.of("uniform", "in", "out", "buffer").contains(toks.get(word).text);
            if (!struct && !block) continue;
            int end = i + 1;
            while (end < toks.size() && !toks.get(end).text.equals("}")) end++;
            int after = nextSig(toks, end);
            if (!struct && (after >= toks.size() || toks.get(after).type != T.IDENT)) continue;
            // the name before ; , or [ is the member's, the one before that its type
            for (int k = i + 1; k < end; k++) {
                int next = nextSig(toks, k);
                if (toks.get(k).type == T.IDENT && next <= end && next < toks.size() && Set.of(";", ",", "[").contains(toks.get(next).text)) out.set(k);
            }
        }
        return out;
    }

    /** The names the translation gives the game's vertex attributes. */
    private static final Pattern ATTRIBUTE_NAME = Pattern.compile("(?:\\b(attribute|in)\\s+)?(?:\\b(?:highp|mediump|lowp)\\s+)?\\b(?!return\\b|else\\b)[A-Za-z_]\\w*\\s+"
            + "(Position|Color|Normal|UV0|UV2)\\s*[;=,)\\[]");

    /**
     * The attribute names a vertex stage uses for something else ({@code uniform vec4 Position;}, {@code varying vec3 Normal;} beside
     * {@code gl_Normal}): declared as the attribute and as that, the stage does not compile. An attribute it declares itself is the game's.
     */
    private static Set<String> ownMeaning(String vertexSource) {
        Set<String> names = new LinkedHashSet<>(), attributes = new LinkedHashSet<>();
        Matcher m = ATTRIBUTE_NAME.matcher(withoutComments(vertexSource));
        while (m.find()) (m.group(1) == null ? names : attributes).add(m.group(2));
        names.removeAll(attributes);
        return names;
    }

    private static Info rewrite(Stage stage, String source, Set<String> own) {
        Info in = new Info(stage);
        List<Tok> toks = lex(prepare(source, own));
        StringBuilder out = in.body;
        int n = toks.size();
        Map<Integer, String> values = firstValues(in, toks);
        // identifiers declared by the mod itself must not be replaced (a local named like a built-in is invalid in GLSL anyway)
        for (int i = 0; i < n; i++) {
            Tok t = toks.get(i);
            String value = values.get(i);
            switch (t.type) {
                case PP -> out.append(directive(in, t.text));
                case IDENT -> i = ident(in, toks, i, out);
                default -> out.append(t.text);
            }
            if (value != null) out.append(value);
        }
        // 'void main' rename happens in link(); remember whether it exists
        return in;
    }

    private static final Set<String> PRECISION = Set.of("highp", "mediump", "lowp");
    private static final Set<String> OUTPUT_QUALIFIERS = Set.of("flat", "smooth", "noperspective", "centroid", "invariant");

    /**
     * What goes behind the tokens of {@code toks} so that nothing is read before it was set: a value for each variable declared without one
     * ({@code vec4 Ambient;}, then {@code Ambient += ...} in a loop over the lights). The language leaves such a value open, and a driver may give
     * any; 0 is what the drivers give that clear their registers. The declared outputs are noted in {@link Info#outputs}: one a path of the source
     * leaves out is open as well, for the next stage or the picture. Arrays and structures of the mod's own are left as they are.
     */
    private static Map<Integer, String> firstValues(Info in, List<Tok> toks) {
        Map<Integer, String> out = new HashMap<>();
        java.util.ArrayDeque<Boolean> blocks = new java.util.ArrayDeque<>(); // true: statements, false: the members of a structure or block
        int parens = 0, conditions = 0;
        for (int i = 0; i < toks.size(); i++) {
            Tok t = toks.get(i);
            if (t.type == T.PP) {
                String d = t.text.substring(1).stripLeading();
                if (d.startsWith("if")) conditions++;
                else if (d.startsWith("endif")) conditions--;
                continue;
            }
            switch (t.text) {
                case "(" -> parens++;
                case ")" -> parens--;
                case "{" -> {
                    String before = codeBefore(toks, i);
                    blocks.push(before.equals(")") || before.equals("else") || before.equals("do")
                            || !blocks.isEmpty() && blocks.peek() && (before.equals(";") || before.equals("{") || before.equals("}")));
                }
                case "}" -> {
                    if (!blocks.isEmpty()) blocks.pop();
                }
                default -> {
                }
            }
            if (t.type != T.IDENT || parens != 0) continue;
            boolean varying = t.text.equals("varying") && in.stage == Stage.VERTEX;
            if (blocks.isEmpty() && (varying || t.text.equals("out") && startsOutput(toks, i))) {
                noteOutputs(in, toks, i, conditions > 0, out);
            } else if (TYPE_WORDS.contains(t.text) && (blocks.isEmpty() || blocks.peek()) && startsDeclaration(toks, i)) {
                unset(toks, i, out);
            }
        }
        return out;
    }

    /** The index of the last token of code before {@code i} (no space, comment or directive), or -1. */
    private static int codeIndexBefore(List<Tok> toks, int i) {
        int j = prevSig(toks, i);
        while (j >= 0 && toks.get(j).type == T.PP) j = prevSig(toks, j);
        return j;
    }

    private static String codeBefore(List<Tok> toks, int i) {
        int j = codeIndexBefore(toks, i);
        return j < 0 ? ";" : toks.get(j).text;
    }

    private static boolean startsDeclaration(List<Tok> toks, int i) {
        int j = codeIndexBefore(toks, i);
        String before = j < 0 ? ";" : toks.get(j).text;
        if (PRECISION.contains(before)) before = codeBefore(toks, j);
        return before.equals(";") || before.equals("{") || before.equals("}");
    }

    /** Whether the {@code out} at {@code i} declares an output of the stage: after a statement's end, a {@code layout(...)} or other qualifiers. */
    private static boolean startsOutput(List<Tok> toks, int i) {
        int j = codeIndexBefore(toks, i);
        while (j >= 0 && OUTPUT_QUALIFIERS.contains(toks.get(j).text)) j = codeIndexBefore(toks, j);
        if (j < 0) return true;
        String before = toks.get(j).text;
        if (!before.equals(")")) return before.equals(";") || before.equals("}");
        for (int depth = 0; j >= 0; j--) {
            String s = toks.get(j).text;
            if (s.equals(")")) depth++;
            else if (s.equals("(") && --depth == 0) return codeBefore(toks, j).equals("layout");
        }
        return false;
    }

    /** Values for the variables declared without one in the declaration whose type stands at {@code i}. */
    private static void unset(List<Tok> toks, int i, Map<Integer, String> out) {
        List<Integer> names = new ArrayList<>();
        int name = nextSig(toks, i), depth = 0;
        boolean plain = true;
        if (name >= toks.size() || toks.get(name).type != T.IDENT) return;
        for (int k = name + 1; k < toks.size(); k++) {
            Tok t = toks.get(k);
            if (t.type == T.PP) return; // put together by directives
            if (depth == 0 && (t.text.equals(",") || t.text.equals(";"))) {
                if (plain) names.add(name);
                if (t.text.equals(";")) {
                    for (int at : names) out.put(at, " = " + toks.get(i).text + "(0)");
                    return;
                }
                name = nextSig(toks, k);
                if (name >= toks.size() || toks.get(name).type != T.IDENT) return;
                k = name;
                plain = true;
            } else if (t.type != T.WS && t.type != T.COMMENT) {
                if (depth == 0 && t.text.equals("(") && plain) return; // a function
                plain = false;
                if (t.text.equals("(") || t.text.equals("[") || t.text.equals("{")) depth++;
                else if (t.text.equals(")") || t.text.equals("]") || t.text.equals("}")) depth--;
            }
        }
    }

    /** The outputs declared from {@code i} ({@code varying}, {@code out}) on. In a part the preprocessor may take out, a macro says whether they are there. */
    private static void noteOutputs(Info in, List<Tok> toks, int i, boolean conditional, Map<Integer, String> out) {
        int end = i;
        while (end < toks.size() && !toks.get(end).text.equals(";")) {
            if (toks.get(end).type == T.PP || toks.get(end).text.equals("{")) return;
            end++;
        }
        StringBuilder set = new StringBuilder();
        for (Map.Entry<String, String> e : declared(toks, i).entrySet()) set.append(zero(e.getKey(), e.getValue()));
        if (end >= toks.size() || set.isEmpty()) return;
        if (!conditional) {
            in.outputs.append(set);
            return;
        }
        String macro = "lc_set" + in.macros++;
        out.put(end, "\n#define " + macro + "\n");
        in.outputs.append("#ifdef ").append(macro).append('\n').append(set).append("#endif\n");
    }

    /** The statement that sets {@code name} to 0; nothing for a structure or an array without a size. */
    private static String zero(String name, String type) {
        int b = type.indexOf('[');
        String one = (b < 0 ? type : type.substring(0, b)).strip();
        if (!TYPE_WORDS.contains(one)) return "";
        if (b < 0) return "    " + name + " = " + one + "(0);\n";
        String size = type.substring(b + 1, type.length() - 1).strip();
        if (size.isEmpty() || size.indexOf(']') >= 0) return "";
        return "    for (int lc_i = 0; lc_i < " + size + "; lc_i++) " + name + "[lc_i] = " + one + "(0);\n";
    }

    private static String directive(Info in, String line) {
        Matcher v = VERSION.matcher(line);
        if (v.find()) {
            in.version = Integer.parseInt(v.group(1));
            in.es = line.substring(v.end()).strip().startsWith("es");
            return "// " + line.replace("\n", " ");
        }
        String body = line.substring(1).stripLeading();
        if (body.startsWith("extension")) {
            Matcher e = EXTENSION.matcher(line);
            if (e.find() && !e.group(2).equals("disable") && !e.group(1).equals("all")) {
                if (!TAKEN_IN.contains(e.group(1))) in.extensions.add(e.group(1));
                else if (e.group(1).startsWith("GL_EXT_")) in.longNames = true;
            }
            return "// " + line.replace("\n", " ");
        }
        if (body.startsWith("define")) {
            Matcher m = DEFINE.matcher(line);
            if (m.matches()) {
                Info scratch = in; // macro bodies use the same built-ins
                return m.group(1) + rewriteInline(scratch, m.group(2));
            }
        }
        if (body.startsWith("include")) throw new GlslException("#include is not supported");
        return line;
    }

    private static String rewriteInline(Info in, String text) {
        List<Tok> toks = lex(text);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < toks.size(); i++) {
            Tok t = toks.get(i);
            if (t.type == T.IDENT) i = ident(in, toks, i, sb);
            else sb.append(t.text);
        }
        return sb.toString();
    }

    private static int nextSig(List<Tok> toks, int i) {
        int j = i + 1;
        while (j < toks.size() && (toks.get(j).type == T.WS || toks.get(j).type == T.COMMENT)) j++;
        return j;
    }

    private static int prevSig(List<Tok> toks, int i) {
        int j = i - 1;
        while (j >= 0 && (toks.get(j).type == T.WS || toks.get(j).type == T.COMMENT)) j--;
        return j;
    }

    /** Captures the text of a {@code [...]} that follows token i, returns {indexOfClosingBracket, text} or null. */
    private static Object[] bracket(List<Tok> toks, int i) {
        int j = nextSig(toks, i);
        if (j >= toks.size() || !toks.get(j).text.equals("[")) return null;
        int depth = 0;
        StringBuilder sb = new StringBuilder();
        for (int k = j; k < toks.size(); k++) {
            String s = toks.get(k).text;
            if (s.equals("[")) {
                depth++;
                if (depth == 1) continue;
            } else if (s.equals("]")) {
                depth--;
                if (depth == 0) return new Object[] {k, sb.toString()};
            }
            sb.append(s);
        }
        throw new GlslException("unterminated [");
    }

    private static Integer constIndex(String inner) {
        String t = inner.strip();
        if (t.matches("\\d+")) return Integer.parseInt(t);
        return null;
    }

    /** Handles the identifier at index i; returns the index of the last token consumed. */
    private static int ident(Info in, List<Tok> toks, int i, StringBuilder out) {
        String id = toks.get(i).text;
        boolean fs = in.stage == Stage.FRAGMENT;
        switch (id) {
            case "attribute" -> {
                if (!fs) {
                    recordAttribute(in, toks, i);
                    out.append("in");
                    return i;
                }
            }
            case "varying" -> {
                recordVarying(in, toks, i);
                out.append(fs ? "in" : "out");
                return i;
            }
            case "main" -> {
                int p = prevSig(toks, i);
                int nx = nextSig(toks, i);
                if (p >= 0 && toks.get(p).text.equals("void") && nx < toks.size() && toks.get(nx).text.equals("(")) {
                    in.hasMain = true;
                    out.append("lc_user_main");
                    return i;
                }
            }
            case "uniform" -> recordUniform(in, toks, i);
            case "gl_Color" -> {
                if (fs) {
                    in.readsFrontColor = true;
                    in.needs.add("lc_FrontColorIn");
                    out.append("lc_FrontColor");
                } else {
                    in.needs.add("Color");
                    out.append("Color");
                }
                return i;
            }
            case "gl_FrontColor" -> {
                in.writesFrontColor = true;
                out.append("lc_FrontColor");
                return i;
            }
            case "gl_FogFragCoord" -> {
                if (fs) in.readsFogCoord = true;
                else in.writesFogCoord = true;
                out.append("lc_FogFragCoord");
                return i;
            }
            case "gl_FragColor" -> {
                in.usesFragColor = true;
                out.append("lc_FragColor");
                return i;
            }
            case "gl_TexCoord" -> {
                Object[] b = bracket(toks, i);
                if (b == null) {
                    in.dynTexCoord = true;
                    out.append("lc_TexCoord");
                    return i;
                }
                Integer c = constIndex((String) b[1]);
                if (c == null) in.dynTexCoord = true;
                else in.maxTexCoord = Math.max(in.maxTexCoord, c);
                if (fs) in.readsTexCoord = true;
                else in.writesTexCoord = true;
                out.append("lc_TexCoord[").append(b[1]).append(']');
                return (Integer) b[0];
            }
            case "gl_FragData" -> {
                Object[] b = bracket(toks, i);
                if (b == null) throw new GlslException("gl_FragData without an index");
                Integer c = constIndex((String) b[1]);
                if (c == null) in.dynFragData = true;
                else in.maxFragData = Math.max(in.maxFragData, c);
                out.append("lc_FragData[").append(b[1]).append(']');
                return (Integer) b[0];
            }
            case "gl_TextureMatrix" -> {
                Object[] b = bracket(toks, i);
                if (b == null) throw new GlslException("gl_TextureMatrix without an index");
                in.needs.add("lc_textureMatrix");
                out.append("lc_textureMatrix(").append(b[1]).append(')');
                return (Integer) b[0];
            }
            case "ftransform" -> {
                in.needs.add("lc_ftransform");
                out.append("lc_ftransform");
                return i;
            }
            case "gl_Fog" -> {
                in.needs.add("lc_Fog");
                out.append("lc_Fog");
                return i;
            }
            case "gl_LightSource" -> {
                in.needs.add("lc_LightSource");
                out.append("lc_LightSource");
                return i;
            }
            case "gl_LightModel" -> {
                in.needs.add("lc_LightModel");
                out.append("lc_LightModel");
                return i;
            }
            case "gl_FrontMaterial", "gl_BackMaterial" -> {
                in.needs.add("lc_FrontMaterial");
                out.append("lc_FrontMaterial");
                return i;
            }
            case "gl_FrontLightProduct", "gl_BackLightProduct" -> {
                in.needs.add("lc_LightProduct");
                out.append("lc_LightProduct");
                return i;
            }
            case "gl_FrontLightModelProduct", "gl_BackLightModelProduct" -> {
                in.needs.add("lc_LightModelProduct");
                out.append("lc_LightModelProduct");
                return i;
            }
            case "shadow2D", "shadow2DProj", "shadow2DLod", "shadow1D", "shadow2DRect" -> {
                // the sampler2DShadow of GLSL 1.50 returns a float, the old function a vec4
                int nx = nextSig(toks, i);
                if (nx < toks.size() && toks.get(nx).text.equals("(")) {
                    out.append("vec4(").append(id.equals("shadow2DProj") ? "textureProj" : id.equals("shadow2DLod") ? "textureLod" : "texture");
                    return wrapCall(toks, nx, out);
                }
            }
            default -> {
            }
        }
        String fn = RENAME_FUNCTIONS.get(id);
        if (fn != null) {
            out.append(fn);
            return i;
        }
        if (in.longNames) {
            String name = shortName(id);
            if (name != null) {
                out.append(name);
                return i;
            }
            int next = nextSig(toks, i);
            if (id.equals("unsigned") && next < toks.size() && toks.get(next).text.equals("int")) {
                out.append("uint");
                return next;
            }
        }
        String simple = SIMPLE.get(id);
        if (simple != null) {
            needsOf(id, in);
            out.append(simple);
            return i;
        }
        if (id.equals("attribute") && fs) throw new GlslException("attribute in a fragment shader");
        out.append(id);
        return i;
    }

    /** Emits {@code vec4(texture(args))}-style wrapping: the opening paren was emitted by the caller. */
    private static int wrapCall(List<Tok> toks, int parenIdx, StringBuilder out) {
        int depth = 0;
        for (int k = parenIdx; k < toks.size(); k++) {
            String s = toks.get(k).text;
            if (k == parenIdx) {
                out.append('(');
                depth = 1;
                continue;
            }
            if (s.equals("(")) depth++;
            if (s.equals(")")) {
                depth--;
                if (depth == 0) {
                    out.append("))");
                    return k;
                }
            }
            out.append(s);
        }
        throw new GlslException("unterminated call");
    }

    private static final Set<String> TYPE_WORDS = Set.of("float", "int", "uint", "bool", "vec2", "vec3", "vec4", "ivec2", "ivec3", "ivec4",
            "uvec2", "uvec3", "uvec4", "bvec2", "bvec3", "bvec4", "mat2", "mat3", "mat4", "mat2x2", "mat3x3", "mat4x4", "mat2x3", "mat3x2",
            "mat2x4", "mat4x2", "mat3x4", "mat4x3");

    private static void recordVarying(Info in, List<Tok> toks, int i) {
        in.varyings.putAll(declared(toks, i));
    }

    /** The names a declaration {@code varying [centroid] [invariant] [precision] type name[, name]... ;} has behind its first word, with their types. */
    private static Map<String, String> declared(List<Tok> toks, int i) {
        Map<String, String> found = new LinkedHashMap<>();
        int k = i + 1;
        StringBuilder rest = new StringBuilder();
        for (; k < toks.size(); k++) {
            Tok t = toks.get(k);
            if (t.text.equals(";")) break;
            if (t.type == T.WS || t.type == T.COMMENT) {
                rest.append(' ');
                continue;
            }
            rest.append(t.text);
        }
        String decl = rest.toString().strip();
        // strip qualifiers
        String type = null;
        String names = null;
        Matcher m = Pattern.compile("^(?:(?:centroid|invariant|flat|smooth|noperspective|highp|mediump|lowp)\\s+)*([A-Za-z_][A-Za-z0-9_]*)\\s+(.*)$").matcher(decl);
        if (m.matches()) {
            type = m.group(1);
            names = m.group(2);
        }
        if (type == null) return found;
        for (String part : splitTop(names)) {
            String p = part.strip();
            Matcher nm = Pattern.compile("^([A-Za-z_][A-Za-z0-9_]*)\\s*(\\[.*\\])?$").matcher(p);
            if (nm.matches()) found.put(nm.group(1), type + (nm.group(2) == null ? "" : nm.group(2)));
        }
        return found;
    }

    private static List<String> splitTop(String s) {
        List<String> out = new ArrayList<>();
        int depth = 0, start = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '[' || c == '(') depth++;
            else if (c == ']' || c == ')') depth--;
            else if (c == ',' && depth == 0) {
                out.add(s.substring(start, i));
                start = i + 1;
            }
        }
        out.add(s.substring(start));
        return out;
    }

    private static void recordAttribute(Info in, List<Tok> toks, int i) {
        String last = null;
        for (int k = i + 1; k < toks.size(); k++) {
            Tok t = toks.get(k);
            if (t.text.equals(";")) break;
            if (t.type == T.IDENT) last = t.text;
            else if (t.text.equals("[")) break;
        }
        if (last != null) in.declared.add(last);
    }

    private static void recordUniform(Info in, List<Tok> toks, int i) {
        StringBuilder rest = new StringBuilder();
        for (int k = i + 1; k < toks.size(); k++) {
            Tok t = toks.get(k);
            if (t.text.equals(";")) break;
            if (t.type == T.WS || t.type == T.COMMENT) {
                rest.append(' ');
                continue;
            }
            if (t.text.equals("{")) return; // uniform block: not a legacy form
            rest.append(t.text);
        }
        Matcher m = Pattern.compile("^(?:(?:highp|mediump|lowp|invariant)\\s+)*([A-Za-z_][A-Za-z0-9_]*)\\s+(.*)$").matcher(rest.toString().strip());
        if (!m.matches()) return;
        String type = m.group(1);
        for (String part : splitTop(m.group(2))) {
            String p = part.strip();
            int eq = p.indexOf('=');
            if (eq >= 0) p = p.substring(0, eq).strip();
            Matcher nm = Pattern.compile("^([A-Za-z_][A-Za-z0-9_]*)\\s*(?:\\[\\s*(\\d+)\\s*\\])?$").matcher(p);
            if (nm.matches()) {
                in.uniforms.add(new UniformDecl(type, nm.group(1).startsWith(RENAMED) ? nm.group(1).substring(RENAMED.length()) : nm.group(1), nm.group(2) == null ? 0 : Integer.parseInt(nm.group(2))));
                in.declared.add(nm.group(1));
            }
        }
    }

    // ------------------------------------------------------------------ link

    /**
     * One stage on its own (the programs of the vanilla-style post-processing chains, whose stages the game compiles one at a time):
     * the stage as it comes out of {@link #link}, without the generated partner.
     */
    public static String stage(Stage stage, String source) {
        Linked l = stage == Stage.VERTEX ? link(source, null, true) : link(null, source, true);
        return stage == Stage.VERTEX ? l.vertex() : l.fragment();
    }

    /** 1.7.10's lightmap texture matrix (unit 1): lightmap coordinates 0..240 to texture space, the centre of each texel. */
    private static final String LIGHTMAP_MATRIX = "mat4(vec4(0.00390625, 0.0, 0.0, 0.0), vec4(0.0, 0.00390625, 0.0, 0.0),"
            + " vec4(0.0, 0.0, 0.00390625, 0.0), vec4(0.03125, 0.03125, 0.03125, 1.0))";

    /**
     * The fragment stage with the fixed-function alpha test, which ran after a mod's fragment shader in a compatibility context: fragments
     * not above {@code lc_AlphaRef} are discarded, a negative reference turns the test off. A stage that declares its own output (GLSL 1.30)
     * is returned as it is.
     */
    public static String withAlphaTest(String fragment) {
        return withDiscard(fragment, "lc_AlphaRef", "lc_AlphaRef >= 0.0", "lc_AlphaRef");
    }

    /** The uniform of {@link #withRawAlphaTest}. */
    public static final String RAW_ALPHA = "lc_RawAlpha";

    /**
     * {@link #withAlphaTest} for a program the mod owns and draws with itself: {@link #RAW_ALPHA} is the reference plus one, so that the value GL
     * gives a uniform nobody sets (0) is no test.
     */
    public static String withRawAlphaTest(String fragment) {
        return withDiscard(fragment, RAW_ALPHA, RAW_ALPHA + " > 0.0", RAW_ALPHA + " - 1.0");
    }

    private static final Pattern HEAD = Pattern.compile("\\A#version[^\\n]*\\n(?:#extension[^\\n]*\\n)*");

    private static String withDiscard(String fragment, String uniform, String on, String ref) {
        String out = fragment.contains("out vec4 lc_FragColor;") ? "lc_FragColor" : fragment.contains("out vec4 lc_FragData[") ? "lc_FragData[0]" : null;
        int end = fragment.lastIndexOf('}');
        if (out == null || end < 0) return fragment;
        Matcher head = HEAD.matcher(fragment);
        int code = head.find() ? head.end() : 0;
        return fragment.substring(0, code) + "uniform float " + uniform + ";\n" + fragment.substring(code, end)
                + "    if (" + on + " && !(" + out + ".a > " + ref + ")) discard;\n}\n";
    }

    private static final String FIXED_VERTEX = """
            void main() {
                vec4 lc_eye = ModelViewMat * vec4(Position, 1.0);
                gl_Position = ProjMat * lc_eye;
                lc_FrontColor = Color;
            %s    lc_FogFragCoord = abs(lc_eye.z);
            }
            """;

    /**
     * Translates a program. Either source may be null or blank: that stage is then generated as the fixed-function pipeline would have
     * done it (a vertex stage that transforms and passes colour, coordinates and fog; a fragment stage that modulates the texture with the
     * colour).
     */
    public static Linked link(String vertexSource, String fragmentSource) {
        return link(vertexSource, fragmentSource, false);
    }

    private static Linked link(String vertexSource, String fragmentSource, boolean stageMode) {
        boolean noVs = vertexSource == null || vertexSource.isBlank();
        boolean noFs = fragmentSource == null || fragmentSource.isBlank();
        if (noVs && noFs) throw new GlslException("no shader source");
        // one stage alone: who asks for its names (a program definition of the game, a partner that is not translated) knows the mod's
        Set<String> own = noVs || stageMode ? Set.of() : ownMeaning(vertexSource);
        Info vs = noVs ? null : rewrite(Stage.VERTEX, vertexSource, own);
        Info fs = noFs ? null : rewrite(Stage.FRAGMENT, fragmentSource, own);
        if (vs != null && !vs.hasMain) throw new GlslException("vertex shader without main()");
        if (fs != null && !fs.hasMain) throw new GlslException("fragment shader without main()");

        // built-in interface sizes and presence across both stages
        int texCoords = Math.max(vs == null ? -1 : vs.maxTexCoord, fs == null ? -1 : fs.maxTexCoord) + 1;
        boolean dynTex = vs != null && vs.dynTexCoord || fs != null && fs.dynTexCoord;
        if (dynTex) texCoords = 8;
        boolean fsReadsTex = fs != null && (fs.readsTexCoord || fs.dynTexCoord);
        boolean fsReadsColor = fs != null && fs.readsFrontColor;
        boolean fsReadsFog = fs != null && fs.readsFogCoord;

        // user varyings: a fragment input the vertex stage does not have becomes an ordinary variable
        Set<String> vsVaryings = vs == null ? Set.of() : vs.varyings.keySet();
        StringBuilder vsOut = new StringBuilder();
        StringBuilder fsOut = new StringBuilder();
        List<UniformDecl> uniforms = new ArrayList<>();
        List<String> userAttrs = new ArrayList<>();
        boolean usesSampler0 = false;

        String vsCode = null;
        if (vs != null) {
            vsCode = vs.body.toString();
            // varying keyword replaced during rewrite: 'out' for every varying; nothing else to do
            StringBuilder pre = new StringBuilder("#version 150\n// legacyconnector:translated\n");
            appendAttributes(pre, vs);
            appendUniformSupport(pre, vs);
            // the outputs the fragment stage (or the mod) wants
            boolean needFront = vs.writesFrontColor || fsReadsColor;
            boolean needFog = vs.writesFogCoord || fsReadsFog;
            boolean needTex = vs.writesTexCoord || vs.dynTexCoord || fsReadsTex;
            if (needFront) pre.append("out vec4 lc_FrontColor;\n");
            if (needFog) pre.append("out float lc_FogFragCoord;\n");
            if (needTex) pre.append("out vec4 lc_TexCoord[").append(Math.max(1, texCoords)).append("];\n");
            if (vs.needs.contains("lc_BackColor")) pre.append("vec4 lc_BackColor = vec4(0);\n");
            if (vs.needs.contains("lc_ClipVertex")) pre.append("vec4 lc_ClipVertex;\n");
            String wrapper = vs.outputs.toString();
            if (needFront && vs.writesFrontColor) wrapper += "    lc_FrontColor = vec4(0);\n";
            if (needFog && vs.writesFogCoord) wrapper += "    lc_FogFragCoord = 0.0;\n";
            if (needTex) wrapper += "    for (int lc_i = 0; lc_i < " + Math.max(1, texCoords) + "; lc_i++) lc_TexCoord[lc_i] = vec4(0);\n";
            if (needFront && !vs.writesFrontColor) wrapper += "    lc_FrontColor = Color;\n";
            if (needTex && !vs.writesTexCoord && !vs.dynTexCoord) wrapper += "    lc_TexCoord[0] = vec4(UV0, 0.0, 1.0);\n";
            if (needFog && !vs.writesFogCoord) wrapper += "    lc_FogFragCoord = 0.0;\n";
            if (!wrapper.isEmpty()) {
                if (needFront && !vs.writesFrontColor) ensure(pre, "in vec4 Color;");
                if (needTex && !vs.writesTexCoord && !vs.dynTexCoord) ensure(pre, "in vec2 UV0;");
            }
            vsCode = pre + vsCode + "\nvoid main() {\n" + wrapper + "    lc_user_main();\n}\n";
            uniforms.addAll(vs.uniforms);
            userAttrs.addAll(userAttributes(vs));
        } else {
            StringBuilder pre = new StringBuilder("#version 150\n// legacyconnector:translated\nin vec3 Position;\nin vec4 Color;\nin vec2 UV0;\nin ivec2 UV2;\n"
                    + "uniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\nuniform mat4 TextureMat;\n"
                    + "out vec4 lc_FrontColor;\nout float lc_FogFragCoord;\nout vec4 lc_TexCoord[" + Math.max(1, texCoords) + "];\n");
            StringBuilder extra = new StringBuilder("    lc_TexCoord[0] = TextureMat * vec4(UV0, 0.0, 1.0);\n");
            if (texCoords > 1) extra.append("    lc_TexCoord[1] = " + LIGHTMAP_MATRIX + " * vec4(vec2(UV2), 0.0, 1.0);\n");
            for (int i = 2; i < texCoords; i++) extra.append("    lc_TexCoord[").append(i).append("] = vec4(0.0, 0.0, 0.0, 1.0);\n");
            vsCode = pre + FIXED_VERTEX.formatted(extra);
        }

        String fsCode;
        if (fs != null) {
            StringBuilder pre = new StringBuilder("#version 150\n// legacyconnector:translated\n");
            appendUniformSupport(pre, fs);
            if (fsReadsColor) pre.append("in vec4 lc_FrontColor;\n");
            if (fsReadsFog) pre.append("in float lc_FogFragCoord;\n");
            if (fsReadsTex) pre.append("in vec4 lc_TexCoord[").append(Math.max(1, texCoords)).append("];\n");
            if (fs.usesFragColor) pre.append("out vec4 lc_FragColor;\n");
            if (fs.maxFragData >= 0 || fs.dynFragData) {
                pre.append("out vec4 lc_FragData[").append(fs.dynFragData ? 8 : fs.maxFragData + 1).append("];\n");
                if (fs.usesFragColor) throw new GlslException("gl_FragColor and gl_FragData together");
            }
            if (fs.needs.contains("lc_BackColor")) pre.append("vec4 lc_BackColor = vec4(0);\n");
            // fragment varyings without a vertex counterpart are plain variables (the replaced keyword was 'in')
            String code = fs.body.toString();
            for (Map.Entry<String, String> e : fs.varyings.entrySet()) {
                if (!stageMode && !vsVaryings.contains(e.getKey())) code = demoteVarying(code, e.getKey());
            }
            String before = fs.outputs.toString();
            if (fs.usesFragColor) before += "    lc_FragColor = vec4(0);\n";
            else if (fs.maxFragData >= 0 || fs.dynFragData) for (int i = 0; i < (fs.dynFragData ? 8 : fs.maxFragData + 1); i++) before += "    lc_FragData[" + i + "] = vec4(0);\n";
            fsCode = pre + code + "\nvoid main() {\n" + before + "    lc_user_main();\n}\n";
            uniforms.addAll(fs.uniforms);
        } else {
            fsCode = "#version 150\n// legacyconnector:translated\nin vec4 lc_FrontColor;\nin vec4 lc_TexCoord[" + Math.max(1, texCoords) + "];\nuniform sampler2D Sampler0;\n"
                    + "out vec4 lc_FragColor;\nvoid main() {\n    lc_FragColor = lc_FrontColor * texture(Sampler0, lc_TexCoord[0].st);\n}\n";
            usesSampler0 = true;
        }
        // a fixed-function fragment stage after a mod vertex stage reads colour and coordinates the vertex stage may not have declared
        if (fs == null && vs != null) {
            if (!vsCode.contains("out vec4 lc_FrontColor;")) vsCode = vsCode.replace("#version 150\n// legacyconnector:translated\n", "#version 150\n// legacyconnector:translated\nout vec4 lc_FrontColor;\n");
            if (!vsCode.contains("out vec4 lc_TexCoord[")) {
                vsCode = vsCode.replace("#version 150\n// legacyconnector:translated\n", "#version 150\n// legacyconnector:translated\nout vec4 lc_TexCoord[" + Math.max(1, texCoords) + "];\n");
            }
        }
        // dedupe uniforms by name
        Map<String, UniformDecl> dedup = new LinkedHashMap<>();
        for (UniformDecl u : uniforms) dedup.putIfAbsent(u.name(), u);
        int version = Math.max(vs == null ? 0 : vs.version, fs == null ? 0 : fs.version);
        return new Linked(withHead(vsCode, vs), withHead(fsCode, fs), new ArrayList<>(dedup.values()), userAttrs, noVs, noFs, usesSampler0, version);
    }

    /** {@code in type a, name;} becomes {@code in type a; type name = type(0);}: the others of the declaration stay inputs. */
    private static String demoteVarying(String code, String name) {
        Matcher m = Pattern.compile("\\bin\\s+((?:(?:centroid|invariant|flat|smooth|noperspective|highp|mediump|lowp)\\s+)*)([A-Za-z_][A-Za-z0-9_]*)\\s+([^;(){}]*?\\b"
                + Pattern.quote(name) + "\\b[^;]*);").matcher(code);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            List<String> stay = new ArrayList<>();
            String gone = "";
            for (String part : splitTop(m.group(3))) {
                String p = part.strip();
                if (!p.equals(name) && !p.matches(Pattern.quote(name) + "\\s*\\[.*")) stay.add(p);
                else gone = m.group(2) + " " + p + (TYPE_WORDS.contains(m.group(2)) && p.equals(name) ? " = " + m.group(2) + "(0)" : "") + ";";
            }
            m.appendReplacement(out, Matcher.quoteReplacement(gone.isEmpty() ? m.group()
                    : (stay.isEmpty() ? "" : "in " + m.group(1) + m.group(2) + " " + String.join(", ", stay) + "; ") + gone));
        }
        return m.appendTail(out).toString();
    }

    private static void ensure(StringBuilder pre, String decl) {
        if (pre.indexOf(decl) < 0) pre.append(decl).append('\n');
    }

    private static List<String> userAttributes(Info vs) {
        // 'in' declarations that are not the layer's own: found by scanning the rewritten body for attribute-turned-in lines
        List<String> names = new ArrayList<>();
        Matcher m = Pattern.compile("(?m)^\\s*in\\s+(?:(?:highp|mediump|lowp)\\s+)?[A-Za-z0-9_]+\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*(?:\\[[^\\]]*\\])?\\s*;").matcher(vs.body);
        while (m.find()) names.add(m.group(1));
        return names;
    }

    private static void appendAttributes(StringBuilder pre, Info in) {
        if (in.needs.contains("lc_ftransform")) in.needs.add("Position");
        if (in.needs.contains("Position") && !in.declared.contains("Position")) pre.append("in vec3 Position;\n");
        if (in.needs.contains("Color") && !in.declared.contains("Color")) pre.append("in vec4 Color;\n");
        if (in.needs.contains("Normal") && !in.declared.contains("Normal")) pre.append("in vec3 Normal;\n");
        if (in.needs.contains("UV0") && !in.declared.contains("UV0")) pre.append("in vec2 UV0;\n");
        if (in.needs.contains("UV2") && !in.declared.contains("UV2")) pre.append("in ivec2 UV2;\n");
        if (in.needs.contains("lc_textureMatrix")) {
            // nothing: uses uniforms only
        }
    }

    private static void appendUniformSupport(StringBuilder pre, Info in) {
        Set<String> n = in.needs;
        boolean ft = n.contains("lc_ftransform");
        if ((n.contains("ModelViewMat") || ft) && !in.declared.contains("ModelViewMat")) pre.append("uniform mat4 ModelViewMat;\n");
        if ((n.contains("ProjMat") || ft) && !in.declared.contains("ProjMat")) pre.append("uniform mat4 ProjMat;\n");
        if (n.contains("lc_textureMatrix")) {
            pre.append("uniform mat4 TextureMat;\n");
            pre.append("mat4 lc_textureMatrix(int i) { return i == 0 ? TextureMat : i == 1 ? " + LIGHTMAP_MATRIX + " : mat4(1.0); }\n");
        }
        if (ft) pre.append("vec4 lc_ftransform() { return ProjMat * ModelViewMat * vec4(Position, 1.0); }\n");
        if (n.contains("lc_Fog")) {
            pre.append("struct lc_FogParameters { vec4 color; float density; float start; float end; float scale; };\n");
            pre.append("uniform lc_FogParameters lc_Fog;\n");
        }
        if (n.contains("lc_LightSource")) {
            pre.append("struct lc_LightSourceParameters { vec4 ambient; vec4 diffuse; vec4 specular; vec4 position; vec4 halfVector;"
                    + " vec3 spotDirection; float spotExponent; float spotCutoff; float spotCosCutoff; float constantAttenuation;"
                    + " float linearAttenuation; float quadraticAttenuation; };\n");
            pre.append("uniform lc_LightSourceParameters lc_LightSource[8];\n");
        }
        if (n.contains("lc_LightModel")) {
            pre.append("struct lc_LightModelParameters { vec4 ambient; };\nuniform lc_LightModelParameters lc_LightModel;\n");
        }
        if (n.contains("lc_FrontMaterial")) {
            pre.append("struct lc_MaterialParameters { vec4 emission; vec4 ambient; vec4 diffuse; vec4 specular; float shininess; };\n");
            pre.append("uniform lc_MaterialParameters lc_FrontMaterial;\n");
        }
        if (n.contains("lc_LightProduct")) {
            pre.append("struct lc_LightProductParameters { vec4 ambient; vec4 diffuse; vec4 specular; };\n");
            pre.append("uniform lc_LightProductParameters lc_LightProduct[8];\n");
        }
        if (n.contains("lc_LightModelProduct")) {
            pre.append("struct lc_LightModelProductParameters { vec4 sceneColor; };\nuniform lc_LightModelProductParameters lc_LightModelProduct;\n");
        }
    }
}
