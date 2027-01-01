package org.kylebeep.legacyconnector.loader.resource;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Shader source fixes for the modern core-profile pipeline: the small GLSL 1.20 subset of legacy post-processing programs
 * ({@link #toCoreProfile}), {@code texture2D} in shaders that declare GLSL 150, and the 1.20.1 {@code fog_distance(mat4, vec3, int)}
 * overload for Forge 1.20.1 core shaders. Ported from the paojiao-connector fork (Paojiao134).
 */
public final class LegacyShaderConverter {
    private static final Pattern VERSION_120 = Pattern.compile("(?m)^[\\t ]*#version[\\t ]+120[\\t ]*$");
    private static final Pattern VERSION_150_CORE = Pattern.compile("(?m)^\\h*#version\\h+150(?:\\h+core)?\\h*$");
    private static final Pattern TEXTURE_2D_CALL = Pattern.compile("\\btexture2D(?=\\s*\\()");
    private static final Pattern TEXTURE_2D_DEFINITION = Pattern.compile("(?m)^\\h*(?:#\\h*define|[A-Za-z_][A-Za-z0-9_]*)\\h+texture2D\\b");
    private static final Pattern UNSUPPORTED = Pattern.compile("#\\s*extension|\\b(?:texture1D|texture3D|textureCube|texture2DProj|texture2DLod|texture2DGrad)\\b");
    private static final Pattern BUILTIN = Pattern.compile("\\bgl_[A-Za-z0-9_]+\\b");
    private static final Pattern FRAGMENT_OUTPUT = Pattern.compile("\\bgl_FragColor\\b");
    private static final Pattern ATTRIBUTE = Pattern.compile("\\battribute\\b");
    private static final Pattern FRAG_COLOR_NAME = Pattern.compile("\\bfragColor\\b");
    private static final Pattern VANILLA_FOG_IMPORT = Pattern.compile("(?m)^(\\h*#moj_import\\h+<(?:minecraft:)?fog\\.glsl>\\h*)$");
    private static final Pattern LEGACY_FOG_DEFINITION = Pattern.compile("\\bfloat\\s+fog_distance\\s*\\(\\s*mat4\\b");
    private static final String LEGACY_FOG_OVERLOAD = """
            #ifndef LEGACYCONNECTOR_FOG_DISTANCE_1201
            #define LEGACYCONNECTOR_FOG_DISTANCE_1201
            float fog_distance(mat4 view, vec3 point, int shape) {
                if (shape == 0) return fog_distance((view * vec4(point, 1.0)).xyz, shape);
                vec3 origin = view[3].xyz;
                vec3 horizontal = mat3(view) * vec3(point.x, 0.0, point.z) + origin;
                vec3 vertical = view[1].xyz * point.y + origin;
                return max(length(horizontal), length(vertical));
            }
            #endif
            """;

    private LegacyShaderConverter() {}

    private static boolean usesOnlySupportedBuiltins(String source, String stage) {
        var matcher = BUILTIN.matcher(source);
        while (matcher.find()) {
            String name = matcher.group();
            boolean supported = stage.equals("vertex")
                    ? name.equals("gl_Position") || name.equals("gl_PointSize")
                    : name.equals("gl_FragColor") || name.equals("gl_FragCoord") || name.equals("gl_FrontFacing") || name.equals("gl_PointCoord");
            if (!supported) return false;
        }
        return true;
    }

    /**
     * Vanilla core shader programs of 1.20.1 that 1.21.1 no longer ships (the list is the mechanical diff of both versions' {@code shaders/core}:
     * position_color_normal, position_color_tex, position_tex_color_normal, position_tex_lightmap_color, rendertype_armor_glint,
     * rendertype_glint_direct, rendertype_translucent_no_crumbling; sources as in 1.20.1; the 1.21.1 renamed counterparts have another
     * attribute order, so aliasing is not possible). A mod program naming one as its {@code vertex} or {@code fragment} stage (as Botania's halo
     * does, a "VanillaCopy" of position_color_tex.json) failed with "File not found" and the whole shader reload with it.
     * {@code block} and {@code new_entity} went earlier, in 1.20 (read from the 1.18.2 and 1.19.2 clients): programs of 1.18.2 and 1.19.2 mods
     * use the vertex stage with a fragment stage of their own, which reads the outputs the old stage had.
     */
    private static final java.util.Map<String, String[]> REMOVED_VANILLA_PROGRAMS = java.util.Map.of(
            "block", new String[] {
                    "#version 150\n\n// Legacy Connector: stands in for the block vertex stage 1.20 removed; written for the layer, same inputs and outputs.\nin vec3 Position;\nin vec4 Color;\nin vec2 UV0;\nin vec2 UV2;\nin vec3 Normal;\n\nuniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\n\nout vec4 vertexColor;\nout vec2 texCoord0;\nout vec2 texCoord2;\nout vec4 normal;\n\nvoid main() {\n    mat4 toClip = ProjMat * ModelViewMat;\n    gl_Position = toClip * vec4(Position, 1.0);\n    normal = toClip * vec4(Normal, 0.0);\n    vertexColor = Color;\n    texCoord0 = UV0;\n    texCoord2 = UV2;\n}\n",
                    "#version 150\n\n// Legacy Connector: stands in for the block fragment stage 1.20 removed; written for the layer, no alpha cutoff as there.\nuniform sampler2D Sampler0;\nuniform vec4 ColorModulator;\n\nin vec4 vertexColor;\nin vec2 texCoord0;\nin vec2 texCoord2;\nin vec4 normal;\n\nout vec4 fragColor;\n\nvoid main() {\n    fragColor = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;\n}\n"},
            "new_entity", new String[] {
                    "#version 150\n\n// Legacy Connector: stands in for the new_entity vertex stage 1.20 removed; written for the layer, same inputs and outputs.\nin vec3 Position;\nin vec4 Color;\nin vec2 UV0;\nin vec2 UV1;\nin vec2 UV2;\nin vec3 Normal;\n\nuniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\n\nout vec4 vertexColor;\nout vec2 texCoord0;\nout vec2 texCoord1;\nout vec2 texCoord2;\nout vec4 normal;\n\nvoid main() {\n    mat4 toClip = ProjMat * ModelViewMat;\n    gl_Position = toClip * vec4(Position, 1.0);\n    normal = toClip * vec4(Normal, 0.0);\n    vertexColor = Color;\n    texCoord0 = UV0;\n    texCoord1 = UV1;\n    texCoord2 = UV2;\n}\n",
                    "#version 150\n\n// Legacy Connector: stands in for the new_entity fragment stage 1.20 removed; written for the layer, no alpha cutoff as there.\nuniform sampler2D Sampler0;\nuniform vec4 ColorModulator;\n\nin vec4 vertexColor;\nin vec2 texCoord0;\nin vec2 texCoord1;\nin vec2 texCoord2;\nin vec4 normal;\n\nout vec4 fragColor;\n\nvoid main() {\n    fragColor = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;\n}\n"},
            "position_color_normal", new String[] {
                    "#version 150\n\n#moj_import <fog.glsl>\n\nin vec3 Position;\nin vec4 Color;\nin vec3 Normal;\n\nuniform mat4 ModelViewMat;\nuniform mat4 ModelViewProjMat;\nuniform int FogShape;\n\nout float vertexDistance;\nout vec4 vertexColor;\nout vec4 normal;\n\nvoid main() {\n    gl_Position = ModelViewProjMat * vec4(Position, 1.0);\n\n    vertexDistance = fog_distance(ModelViewMat, Position, FogShape);\n    vertexColor = Color;\n    normal = ModelViewProjMat * vec4(Normal, 0.0);\n}\n",
                    "#version 150\n\n#moj_import <fog.glsl>\n\nuniform vec4 ColorModulator;\nuniform float FogStart;\nuniform float FogEnd;\nuniform vec4 FogColor;\n\nin float vertexDistance;\nin vec4 vertexColor;\nin vec4 normal;\n\nout vec4 fragColor;\n\nvoid main() {\n    vec4 color = vertexColor * ColorModulator;\n    if (color.a < 0.1) {\n        discard;\n    }\n    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);\n}\n"},
            "position_color_tex", new String[] {
                    "#version 150\n\nin vec3 Position;\nin vec4 Color;\nin vec2 UV0;\n\nuniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\n\nout vec4 vertexColor;\nout vec2 texCoord0;\n\nvoid main() {\n    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);\n\n    vertexColor = Color;\n    texCoord0 = UV0;\n}\n",
                    "#version 150\n\nuniform sampler2D Sampler0;\n\nuniform vec4 ColorModulator;\n\nin vec4 vertexColor;\nin vec2 texCoord0;\n\nout vec4 fragColor;\n\nvoid main() {\n    vec4 color = texture(Sampler0, texCoord0) * vertexColor;\n    if (color.a < 0.1) {\n        discard;\n    }\n    fragColor = color * ColorModulator;\n}\n"},
            "position_tex_color_normal", new String[] {
                    "#version 150\n\n#moj_import <fog.glsl>\n\nin vec3 Position;\nin vec2 UV0;\nin vec4 Color;\nin vec3 Normal;\n\nuniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\nuniform int FogShape;\n\nout vec2 texCoord0;\nout float vertexDistance;\nout vec4 vertexColor;\nout vec4 normal;\n\nvoid main() {\n    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);\n\n    texCoord0 = UV0;\n    vertexDistance = fog_distance(ModelViewMat, Position, FogShape);\n    vertexColor = Color;\n    normal = ProjMat * ModelViewMat * vec4(Normal, 0.0);\n}\n",
                    "#version 150\n\n#moj_import <fog.glsl>\n\nuniform sampler2D Sampler0;\n\nuniform vec4 ColorModulator;\nuniform float FogStart;\nuniform float FogEnd;\nuniform vec4 FogColor;\n\nin vec2 texCoord0;\nin float vertexDistance;\nin vec4 vertexColor;\nin vec4 normal;\n\nout vec4 fragColor;\n\nvoid main() {\n    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;\n    if (color.a < 0.1) {\n        discard;\n    }\n    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);\n}\n"},
            "position_tex_lightmap_color", new String[] {
                    "#version 150\n\nin vec3 Position;\nin vec2 UV0;\nin vec2 UV2;\nin vec4 Color;\n\nuniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\n\nout vec2 texCoord0;\nout vec2 texCoord2;\nout vec4 vertexColor;\n\nvoid main() {\n    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);\n\n    texCoord0 = UV0;\n    texCoord2 = UV2;\n    vertexColor = Color;\n}\n",
                    "#version 150\n\nuniform sampler2D Sampler0;\n\nuniform vec4 ColorModulator;\n\nin vec2 texCoord0;\nin vec2 texCoord2;\nin vec4 vertexColor;\n\nout vec4 fragColor;\n\nvoid main() {\n    vec4 color = texture(Sampler0, texCoord0) * vertexColor;\n    if (color.a < 0.1) {\n        discard;\n    }\n    fragColor = color * ColorModulator;\n}\n"},
            "rendertype_armor_glint", new String[] {
                    "#version 150\n\n#moj_import <fog.glsl>\n\nin vec3 Position;\nin vec2 UV0;\n\nuniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\nuniform mat4 TextureMat;\nuniform int FogShape;\n\nout float vertexDistance;\nout vec2 texCoord0;\n\nvoid main() {\n    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);\n\n    vertexDistance = fog_distance(ModelViewMat, Position, FogShape);\n    texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;\n}\n",
                    "#version 150\n\n#moj_import <fog.glsl>\n\nuniform sampler2D Sampler0;\n\nuniform vec4 ColorModulator;\nuniform float FogStart;\nuniform float FogEnd;\nuniform float GlintAlpha;\n\nin float vertexDistance;\nin vec2 texCoord0;\n\nout vec4 fragColor;\n\nvoid main() {\n    vec4 color = texture(Sampler0, texCoord0) * ColorModulator;\n    if (color.a < 0.1) {\n        discard;\n    }\n    float fade = linear_fog_fade(vertexDistance, FogStart, FogEnd) * GlintAlpha;\n    fragColor = vec4(color.rgb * fade, color.a);\n}\n"},
            "rendertype_glint_direct", new String[] {
                    "#version 150\n\n#moj_import <fog.glsl>\n\nin vec3 Position;\nin vec2 UV0;\n\nuniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\nuniform mat3 IViewRotMat;\nuniform mat4 TextureMat;\nuniform int FogShape;\n\nout float vertexDistance;\nout vec2 texCoord0;\n\nvoid main() {\n    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);\n\n    vertexDistance = fog_distance(ModelViewMat, IViewRotMat * Position, FogShape);\n    texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;\n}\n",
                    "#version 150\n\n#moj_import <fog.glsl>\n\nuniform sampler2D Sampler0;\n\nuniform vec4 ColorModulator;\nuniform float FogStart;\nuniform float FogEnd;\nuniform float GlintAlpha;\n\nin float vertexDistance;\nin vec2 texCoord0;\n\nout vec4 fragColor;\n\nvoid main() {\n    vec4 color = texture(Sampler0, texCoord0) * ColorModulator;\n    if (color.a < 0.1) {\n        discard;\n    }\n    float fade = linear_fog_fade(vertexDistance, FogStart, FogEnd) * GlintAlpha;\n    fragColor = vec4(color.rgb * fade, color.a);\n}\n"},
            "rendertype_translucent_no_crumbling", new String[] {
                    "#version 150\n\nin vec3 Position;\nin vec4 Color;\nin vec2 UV0;\nin vec2 UV2;\nin vec3 Normal;\n\nuniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\n\nout vec4 vertexColor;\nout vec2 texCoord0;\nout vec2 texCoord2;\nout vec4 normal;\n\nvoid main() {\n    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);\n\n    vertexColor = Color;\n    texCoord0 = UV0;\n    texCoord2 = UV2;\n    normal = ProjMat * ModelViewMat * vec4(Normal, 0.0);\n}\n",
                    "#version 150\n\nuniform sampler2D Sampler0;\n\nuniform vec4 ColorModulator;\n\nin vec4 vertexColor;\nin vec2 texCoord0;\nin vec2 texCoord2;\nin vec4 normal;\n\nout vec4 fragColor;\n\nvoid main() {\n    vec4 color = texture(Sampler0, texCoord0) * vertexColor;\n    fragColor = color * ColorModulator;\n}\n"});
    private static final Pattern PROGRAM_STAGE = Pattern.compile("\"(vertex|fragment)\"\\s*:\\s*\"(?:minecraft:)?([a-z0-9_]+)\"");

    /**
     * For a mod's {@code assets/<ns>/shaders/core/x.json} whose stages name a removed vanilla program: the JSON pointing at a copy of that
     * program inside the mod's own namespace, plus the copy's sources. Null when the JSON names none.
     */
    public static java.util.List<DataConverter1201.Out> restoreRemovedVanillaPrograms(String namespace, String mappedPath, byte[] json) {
        String text = new String(json, StandardCharsets.UTF_8);
        var m = PROGRAM_STAGE.matcher(text);
        java.util.Map<String, String[]> used = new java.util.LinkedHashMap<>();
        StringBuilder rewritten = new StringBuilder();
        while (m.find()) {
            String[] src = REMOVED_VANILLA_PROGRAMS.get(m.group(2));
            if (src == null) continue;
            used.put(m.group(2), src);
            m.appendReplacement(rewritten, java.util.regex.Matcher.quoteReplacement("\"" + m.group(1) + "\": \"" + namespace + ":" + m.group(2) + "\""));
        }
        if (used.isEmpty()) return null;
        m.appendTail(rewritten);
        java.util.List<DataConverter1201.Out> out = new java.util.ArrayList<>();
        out.add(new DataConverter1201.Out(mappedPath, rewritten.toString().getBytes(StandardCharsets.UTF_8)));
        for (var e : used.entrySet()) {
            String base = "assets/" + namespace + "/shaders/core/" + e.getKey();
            // the copies call the 1.20.1 fog_distance(mat4, vec3, int) of the include
            out.add(new DataConverter1201.Out(base + ".vsh", restoreLegacyFog(e.getValue()[0].getBytes(StandardCharsets.UTF_8))));
            out.add(new DataConverter1201.Out(base + ".fsh", restoreLegacyFog(e.getValue()[1].getBytes(StandardCharsets.UTF_8))));
        }
        return out;
    }

    private static final String BUMPY_JSON = "{\n    \"blend\": { \"func\": \"add\", \"srcrgb\": \"one\", \"dstrgb\": \"zero\" },\n    \"vertex\": \"%1$s:bumpy\",\n    \"fragment\": \"%1$s:bumpy\",\n"
            + "    \"attributes\": [ \"Position\" ],\n    \"samplers\": [ { \"name\": \"DiffuseSampler\" } ],\n    \"uniforms\": [\n"
            + "        { \"name\": \"ProjMat\", \"type\": \"matrix4x4\", \"count\": 16, \"values\": [ 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0 ] },\n"
            + "        { \"name\": \"InSize\", \"type\": \"float\", \"count\": 2, \"values\": [ 1.0, 1.0 ] },\n        { \"name\": \"OutSize\", \"type\": \"float\", \"count\": 2, \"values\": [ 1.0, 1.0 ] }\n    ]\n}\n";
    private static final String BUMPY_VSH = "#version 150\n\nin vec4 Position;\n\nuniform mat4 ProjMat;\nuniform vec2 InSize;\n\nout vec2 texCoord;\nout vec2 oneTexel;\n\nvoid main(){\n"
            + "    vec4 outPos = ProjMat * vec4(Position.xy, 0.0, 1.0);\n    gl_Position = vec4(outPos.xy, 0.2, 1.0);\n\n    oneTexel = 1.0 / InSize;\n    texCoord = outPos.xy * 0.5 + 0.5;\n}\n";
    private static final String BUMPY_FSH = "#version 150\n\nuniform sampler2D DiffuseSampler;\n\nin vec2 texCoord;\nin vec2 oneTexel;\n\nout vec4 fragColor;\n\nvoid main(){\n"
            + "    vec4 c = texture(DiffuseSampler, texCoord);\n    vec4 u = texture(DiffuseSampler, texCoord + vec2(0.0, -oneTexel.y));\n    vec4 d = texture(DiffuseSampler, texCoord + vec2(0.0, oneTexel.y));\n"
            + "    vec4 l = texture(DiffuseSampler, texCoord + vec2(-oneTexel.x, 0.0));\n    vec4 r = texture(DiffuseSampler, texCoord + vec2(oneTexel.x, 0.0));\n\n"
            + "    float du = dot(normalize(c), normalize(u));\n    float dd = dot(normalize(c), normalize(d));\n    float dl = dot(normalize(c), normalize(l));\n    float dr = dot(normalize(c), normalize(r));\n\n"
            + "    float i = 64.0;\n    float f = 1.0;\n    f += (du * i) - (dd * i);\n    f += (dr * i) - (dl * i);\n\n    vec4 color = c * clamp(f, 0.5, 2.0);\n    fragColor = vec4(color.rgb, 1.0);\n}\n";

    /**
     * A mod's {@code assets/<ns>/shaders/post/x.json} (1.20.1) whose passes name a vanilla program 1.21.1 dropped or renamed: {@code blur} is now
     * {@code minecraft:box_blur} (same uniforms), {@code bumpy} is shipped as a copy in the mod's namespace. Null when no pass names one.
     * Other removed programs (sobel, phosphor, ntsc, ...) are not restored: the chain still fails to load, as before.
     */
    public static java.util.List<DataConverter1201.Out> restoreRemovedPostPrograms(String namespace, String mappedPath, byte[] json) {
        com.google.gson.JsonObject root;
        try {
            root = com.google.gson.JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            return null;
        }
        if (!root.has("passes") || !root.get("passes").isJsonArray()) return null;
        boolean changed = false, bumpy = false;
        for (var pass : root.getAsJsonArray("passes")) {
            if (!pass.isJsonObject() || !pass.getAsJsonObject().has("name") || !pass.getAsJsonObject().get("name").isJsonPrimitive()) continue;
            String name = pass.getAsJsonObject().get("name").getAsString();
            if (name.equals("blur") || name.equals("minecraft:blur")) {
                pass.getAsJsonObject().addProperty("name", "minecraft:box_blur");
                changed = true;
            } else if (name.equals("bumpy") || name.equals("minecraft:bumpy")) {
                pass.getAsJsonObject().addProperty("name", namespace + ":bumpy");
                changed = bumpy = true;
            }
        }
        if (!changed) return null;
        java.util.List<DataConverter1201.Out> out = new java.util.ArrayList<>();
        out.add(new DataConverter1201.Out(mappedPath, root.toString().getBytes(StandardCharsets.UTF_8)));
        if (bumpy) {
            String base = "assets/" + namespace + "/shaders/program/bumpy";
            out.add(new DataConverter1201.Out(base + ".json", String.format(BUMPY_JSON, namespace).getBytes(StandardCharsets.UTF_8)));
            out.add(new DataConverter1201.Out(base + ".vsh", BUMPY_VSH.getBytes(StandardCharsets.UTF_8)));
            out.add(new DataConverter1201.Out(base + ".fsh", BUMPY_FSH.getBytes(StandardCharsets.UTF_8)));
        }
        return out;
    }

    /** Keep legacy callers of the vanilla fog include working without replacing that include for native shaders. */
    static byte[] restoreLegacyFog(byte[] sourceBytes) {
        String source = new String(sourceBytes, StandardCharsets.UTF_8);
        if (!source.contains("fog_distance") || LEGACY_FOG_DEFINITION.matcher(source).find()) return sourceBytes;
        var include = VANILLA_FOG_IMPORT.matcher(source);
        if (!include.find()) return sourceBytes;
        return (source.substring(0, include.end()) + "\n" + LEGACY_FOG_OVERLOAD + source.substring(include.end()))
                .getBytes(StandardCharsets.UTF_8);
    }

    /** Some legacy mods declare GLSL 150 but still use the old sampler2D function. */
    static byte[] replaceRemovedTexture2D(byte[] sourceBytes) {
        String source = new String(sourceBytes, StandardCharsets.UTF_8);
        if (!source.contains("texture2D") || !VERSION_150_CORE.matcher(source).find() || TEXTURE_2D_DEFINITION.matcher(source).find()) return sourceBytes;
        var call = TEXTURE_2D_CALL.matcher(source);
        return call.find() ? call.replaceAll("texture").getBytes(StandardCharsets.UTF_8) : sourceBytes;
    }

    /**
     * A legacy (1.12 and older) post chain or post program JSON with its resource names lowercased: the program's {@code vertex} and
     * {@code fragment} stages, a chain's pass {@code name}s and auxiliary texture {@code id}s. 1.7.10-1.12's ResourceLocation lowercased
     * every path, so {@code "vertex": "bloomVertexBase"} found {@code bloomvertexbase.vsh} (Thaumcraft 6's sunscorned chain); 1.21.1 refuses
     * the capitals and the whole chain failed. Target names are plain strings and stay as written. Unchanged bytes when nothing changes
     * or the JSON does not parse.
     */
    public static byte[] lowercaseShaderRefs(String path, byte[] json) {
        boolean program = path.matches("assets/[^/]+/shaders/program/[^/]+\\.json");
        if (!program && !path.matches("assets/[^/]+/shaders/post/[^/]+\\.json")) return json;
        com.google.gson.JsonObject root;
        try {
            root = com.google.gson.JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            return json;
        }
        boolean[] changed = {false};
        if (program) {
            lower(root, "vertex", changed);
            lower(root, "fragment", changed);
        } else if (root.has("passes") && root.get("passes").isJsonArray()) {
            for (var pass : root.getAsJsonArray("passes")) {
                if (!pass.isJsonObject()) continue;
                lower(pass.getAsJsonObject(), "name", changed);
                var aux = pass.getAsJsonObject().get("auxtargets");
                if (aux != null && aux.isJsonArray()) {
                    for (var a : aux.getAsJsonArray()) {
                        // an auxiliary target names a texture (textures/effect/<id>.png) when it has a size, else one of the chain's targets
                        if (a.isJsonObject() && a.getAsJsonObject().has("width")) lower(a.getAsJsonObject(), "id", changed);
                    }
                }
            }
        }
        return changed[0] ? root.toString().getBytes(StandardCharsets.UTF_8) : json;
    }

    private static void lower(com.google.gson.JsonObject o, String key, boolean[] changed) {
        var v = o.get(key);
        if (v == null || !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isString()) return;
        String s = v.getAsString(), l = s.toLowerCase(java.util.Locale.ROOT);
        if (s.equals(l)) return;
        o.addProperty(key, l);
        changed[0] = true;
    }

    /** Returns unchanged source when it is outside the supported core-profile subset. */
    public static byte[] toCoreProfile(String path, byte[] sourceBytes) {
        String stage;
        if (path.matches("assets/[^/]+/shaders/program/[^/]+\\.vsh")) stage = "vertex";
        else if (path.matches("assets/[^/]+/shaders/program/[^/]+\\.fsh")) stage = "fragment";
        else return sourceBytes;

        String source = new String(sourceBytes, StandardCharsets.UTF_8).replace("\r\n", "\n");
        var version = VERSION_120.matcher(source);
        if (!version.find()) return sourceBytes;
        int versionStart = version.start();
        int versionEnd = version.end();
        if (version.find() || UNSUPPORTED.matcher(source).find()) return sourceBytes;
        boolean writesFragmentColor = FRAGMENT_OUTPUT.matcher(source).find();
        if (!usesOnlySupportedBuiltins(source, stage)) return sourceBytes;
        if (stage.equals("fragment") && ATTRIBUTE.matcher(source).find()) return sourceBytes;
        if (stage.equals("fragment") && writesFragmentColor && FRAG_COLOR_NAME.matcher(source).find()) return sourceBytes;

        String converted = source.substring(0, versionStart) + "#version 150" + source.substring(versionEnd);
        converted = converted.replaceAll("\\btexture2D\\b", "texture");
        converted = converted.replaceAll("\\bvarying\\b", stage.equals("vertex") ? "out" : "in");
        if (stage.equals("vertex")) converted = converted.replaceAll("\\battribute\\b", "in");
        if (stage.equals("fragment") && writesFragmentColor) {
            converted = converted.replaceAll("\\bgl_FragColor\\b", "fragColor");
            int lineEnd = converted.indexOf('\n', versionStart);
            int insertAt = lineEnd < 0 ? converted.length() : lineEnd + 1;
            converted = converted.substring(0, insertAt) + "out vec4 fragColor;\n" + converted.substring(insertAt);
        }
        return converted.getBytes(StandardCharsets.UTF_8);
    }
}
