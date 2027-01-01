package org.kylebeep.legacyconnector.core.glsl;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * The real shader of a legacy mod program for one vertex format: the translated stages compiled as a core shader, drawn through the
 * game's own {@code BufferUploader} (so the draw, its vertex array and the ModelViewMat/ProjMat/TextureMat uniforms are the game's).
 * On top of what {@link ShaderInstance#apply} does it uploads the uniforms the mod set, the fog and light structs the old built-ins
 * stood for, binds the textures behind the mod's sampler uniforms (units 0 to n) and gives vertex elements the format lacks GL's current
 * values, which a draw without that array had: the current colour, the last texture and light coordinates.
 */
public final class LegacyProgramShader extends ShaderInstance {
    private static final java.util.concurrent.atomic.AtomicInteger COUNTER = new java.util.concurrent.atomic.AtomicInteger();
    private static final String IDENTITY = "[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1]";

    private final LegacyPrograms.Program program;
    private final GlslTranslator.Linked linked;
    private final VertexFormat format;
    private final Map<String, Integer> realLocations = new HashMap<>();
    private final boolean usesFog, usesLights, usesSamplerUnits;
    private int colorAttribute, normalAttribute, textureAttribute, lightAttribute;
    /** The light coordinates are integers in the translated stage; a mod that declares the attribute itself may have floats. */
    private final boolean wholeLight;
    /** The GL program the locations belong to. */
    private int located;
    private float alphaRef = -1.0F;
    private final TreeSet<Integer> boundUnits = new TreeSet<>();
    /** The texture units of the mod's sampler uniforms. */
    private final Map<String, Integer> samplerUnits = new HashMap<>();

    private LegacyProgramShader(ResourceProvider provider, ResourceLocation name, VertexFormat format, LegacyPrograms.Program program,
            GlslTranslator.Linked linked) throws IOException {
        super(provider, name, format);
        this.program = program;
        this.linked = linked;
        this.format = format;
        String all = linked.vertex() + linked.fragment();
        this.wholeLight = linked.vertex().contains("in ivec2 UV2;");
        this.usesFog = all.contains("lc_Fog");
        this.usesLights = all.contains("lc_LightSource") || all.contains("lc_LightModel") || all.contains("lc_FrontMaterial") || all.contains("lc_LightProduct");
        boolean units = false;
        for (GlslTranslator.UniformDecl u : linked.uniforms()) units |= u.isSampler();
        this.usesSamplerUnits = units;
        locate();
    }

    /** Another mod may put a program of its own making behind a shader of the game (one that compiles shaders again): its locations are others. */
    private void locate() {
        located = getId();
        realLocations.clear();
        this.colorAttribute = missing("Color");
        this.normalAttribute = missing("Normal");
        this.textureAttribute = missing("UV0");
        this.lightAttribute = missing("UV2");
    }

    /** The attributes a format may lack and the program still reads. */
    private static final List<String> LACKED = List.of("Color", "Normal", "UV0", "UV2");

    /**
     * Places for the attributes {@code format} lacks, from the last one every driver has downwards. The game gives places only to the names of the format; the
     * linker put the others on the first place no input of the program took, which could be one the format's own array feeds: a program reading position and
     * light alone, drawn with texture and colour, read the texture coordinates as its light. An array that is on comes before the current value.
     */
    static Map<String, Integer> placesOfLacked(List<String> format) {
        Map<String, Integer> places = new java.util.LinkedHashMap<>();
        int place = 15;
        for (String attribute : LACKED) {
            if (!format.contains(attribute) && place >= format.size()) places.put(attribute, place--);
        }
        return places;
    }

    /** Called between the game's own places and the link, from the constructor of the game's class: only its fields are set. */
    @Override
    public void attachToProgram() {
        super.attachToProgram();
        placesOfLacked(getVertexFormat().getElementAttributeNames()).forEach((attribute, place) -> com.mojang.blaze3d.shaders.Uniform.glBindAttribLocation(getId(), place, attribute));
    }

    /** The location of an attribute the program reads and the format does not have, or -1. */
    private int missing(String attribute) {
        return format.getElementAttributeNames().contains(attribute) ? -1 : GL20.glGetAttribLocation(getId(), attribute);
    }

    static LegacyProgramShader create(LegacyPrograms.Program p, GlslTranslator.Linked l, VertexFormat format) throws IOException {
        RenderSystem.assertOnRenderThread();
        String name = "lcprog" + p.id + "_" + COUNTER.incrementAndGet();
        String vs = l.vertex(), fs = GlslTranslator.withAlphaTest(l.fragment());
        String all = vs + fs;
        StringBuilder uniforms = new StringBuilder();
        for (String m : new String[] {"ModelViewMat", "ProjMat", "TextureMat"}) {
            if (all.contains("uniform mat4 " + m + ";")) {
                if (uniforms.length() > 0) uniforms.append(',');
                uniforms.append("{\"name\":\"").append(m).append("\",\"type\":\"matrix4x4\",\"count\":16,\"values\":").append(IDENTITY).append('}');
            }
        }
        String samplers = l.usesSampler0() ? "[{\"name\":\"Sampler0\"}]" : "[]";
        String json = "{\"vertex\":\"legacyconnector:" + name + "\",\"fragment\":\"legacyconnector:" + name + "\",\"samplers\":" + samplers
                + ",\"uniforms\":[" + uniforms + "]}";
        Map<ResourceLocation, byte[]> files = new HashMap<>();
        files.put(ResourceLocation.fromNamespaceAndPath("legacyconnector", "shaders/core/" + name + ".json"), json.getBytes(StandardCharsets.UTF_8));
        files.put(ResourceLocation.fromNamespaceAndPath("legacyconnector", "shaders/core/" + name + ".vsh"), vs.getBytes(StandardCharsets.UTF_8));
        files.put(ResourceLocation.fromNamespaceAndPath("legacyconnector", "shaders/core/" + name + ".fsh"), fs.getBytes(StandardCharsets.UTF_8));
        var pack = Minecraft.getInstance().getVanillaPackResources();
        ResourceProvider provider = rl -> {
            byte[] b = files.get(rl);
            return b == null ? Optional.empty() : Optional.of(new Resource(pack, () -> new ByteArrayInputStream(b)));
        };
        return new LegacyProgramShader(provider, ResourceLocation.fromNamespaceAndPath("legacyconnector", name), format, p, l);
    }

    /** The fixed-function alpha test of the next draws: the reference alpha has to be above, negative for no test. */
    public void alphaRef(float ref) {
        alphaRef = ref;
    }

    /**
     * Overrides the method Iris (1.8, optional) adds to {@code ShaderInstance}: while a shader pack renders the level Iris drops every draw of a
     * shader that is not one of its own, so a mod's program vanished under a pack. A legacy mod's program drew into the pack's buffers under
     * OptiFine, as it does here; never into the shadow map. Without Iris nothing calls this.
     */
    public boolean iris$shouldSkipThis() {
        return org.kylebeep.legacyconnector.compat.IrisState.compatShadowPass();
    }

    @Override
    public void apply() {
        super.apply();
        try {
            upload();
        } catch (RuntimeException e) {
            // a bad uniform must not break the frame; the draw goes on with what was set
        }
    }

    @Override
    public void clear() {
        for (int i = 0; i < read.size(); i++) OldTextures.forProgram(read.getInt(i), false);
        read.clear();
        for (int unit : boundUnits) {
            RenderSystem.activeTexture(33984 + unit);
            RenderSystem.bindTexture(0);
        }
        if (!boundUnits.isEmpty()) RenderSystem.activeTexture(33984);
        boundUnits.clear();
        super.clear();
    }

    private int real(String name) {
        Integer l = realLocations.get(name);
        if (l == null) {
            l = GlslTranslator.location(name, n -> GL20.glGetUniformLocation(getId(), n));
            realLocations.put(name, l);
        }
        return l;
    }

    /**
     * Sends all values with every draw, as the game does for its own shaders. What the program was sent before says nothing: another mod may write to
     * the uniforms of any shader of the game (one keeps values for all of them and sends its own, zero at first, at the end of the game's apply()).
     */
    private void upload() {
        if (getId() != located) locate();
        if (colorAttribute >= 0) {
            float[] c = GlCurrentColour.get();
            GL30.glVertexAttrib4f(colorAttribute, c[0], c[1], c[2], c[3]);
        }
        if (normalAttribute >= 0) GL30.glVertexAttrib4f(normalAttribute, 0f, 0f, 1f, 0f);
        if (textureAttribute >= 0 || lightAttribute >= 0) currentCoordinates();
        set("lc_AlphaRef", alphaRef);
        if (usesFog) uploadFog();
        if (usesLights) uploadLights();
        sendValues();
        if (usesSamplerUnits && !linked.usesSampler0()) bindSamplers(samplerUnits);
        else readByProgram(RenderSystem.getShaderTexture(0));
    }

    /** The textures whose reading {@link #clear} gives back to the game's shaders. */
    private final it.unimi.dsi.fastutil.ints.IntArrayList read = new it.unimi.dsi.fastutil.ints.IntArrayList();

    private void readByProgram(int texture) {
        OldTextures.forProgram(texture, true);
        read.add(texture);
    }

    private void currentCoordinates() {
        LegacyGlCoordinates.Current now = LegacyGlCoordinates.of(program.drawsThroughUploader);
        if (textureAttribute >= 0) GL30.glVertexAttrib4f(textureAttribute, now.u(), now.v(), 0f, 1f);
        if (lightAttribute < 0) return;
        // an integer attribute has no value the float call could set
        if (wholeLight) GL30.glVertexAttribI4i(lightAttribute, (int) now.block(), (int) now.sky(), 0, 1);
        else GL30.glVertexAttrib4f(lightAttribute, now.block(), now.sky(), 0f, 1f);
    }

    /** The mod's uniform values. */
    private void sendValues() {
        for (Map.Entry<Integer, LegacyPrograms.Val> e : program.values.entrySet()) {
            LegacyPrograms.Val v = e.getValue();
            int loc = real(v.name);
            if (loc < 0) continue;
            switch (v.kind) {
                case 0 -> {
                    switch (v.n) {
                        case 1 -> GL20.glUniform1f(loc, v.f[0]);
                        case 2 -> GL20.glUniform2f(loc, v.f[0], v.f[1]);
                        case 3 -> GL20.glUniform3f(loc, v.f[0], v.f[1], v.f[2]);
                        default -> GL20.glUniform4f(loc, v.f[0], v.f[1], v.f[2], v.f[3]);
                    }
                }
                case 1 -> {
                    switch (v.n) {
                        case 1 -> GL20.glUniform1i(loc, v.i[0]);
                        case 2 -> GL20.glUniform2i(loc, v.i[0], v.i[1]);
                        case 3 -> GL20.glUniform3i(loc, v.i[0], v.i[1], v.i[2]);
                        default -> GL20.glUniform4i(loc, v.i[0], v.i[1], v.i[2], v.i[3]);
                    }
                    if (usesSamplerUnits && v.n == 1) samplerUnits.put(baseName(v.name), v.i[0]);
                }
                default -> {
                    try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
                        java.nio.FloatBuffer b = stack.mallocFloat(v.n * v.n);
                        b.put(v.f, 0, v.n * v.n).flip();
                        switch (v.n) {
                            case 2 -> GL20.glUniformMatrix2fv(loc, v.transpose, b);
                            case 3 -> GL20.glUniformMatrix3fv(loc, v.transpose, b);
                            default -> GL20.glUniformMatrix4fv(loc, v.transpose, b);
                        }
                    }
                }
            }
        }
    }

    private static String baseName(String n) {
        int b = n.indexOf('[');
        return b > 0 ? n.substring(0, b) : n;
    }

    private void bindSamplers(Map<String, Integer> set) {
        List<Integer> units = new ArrayList<>();
        for (GlslTranslator.UniformDecl u : linked.uniforms()) {
            if (!u.isSampler()) continue;
            int unit = set.getOrDefault(u.name(), 0);
            if (!units.contains(unit)) units.add(unit);
        }
        bindUnits(units, unit -> unit == 0 ? RenderSystem.getShaderTexture(0) : textureId(LegacyPrograms.unitTexture(unit), unit),
                (unit, id) -> {
            RenderSystem.activeTexture(33984 + unit);
            RenderSystem.bindTexture(id);
            readByProgram(id);
            boundUnits.add(unit);
        });
        RenderSystem.activeTexture(33984);
        boundUnits.remove(0);
        boundUnits.addAll(units.stream().filter(u -> u != 0).toList());
    }

    /** Takes a unit and the texture for it. */
    interface UnitBinding {
        void bind(int unit, int texture);
    }

    /**
     * All textures are found before one is bound: to find one may bind it to the unit in use (the game's lightmap, a texture loaded now), and the
     * program read the lightmap in place of the texture bound just before. One the draw also writes to is read from a copy ({@link ReadWhileDrawn}).
     */
    static void bindUnits(List<Integer> units, java.util.function.IntUnaryOperator textures, UnitBinding binding) {
        int[] own = new int[units.size()], ids = new int[own.length];
        for (int i = 0; i < ids.length; i++) own[i] = textures.applyAsInt(units.get(i));
        for (int i = 0; i < ids.length; i++) {
            int same = 0;
            while (own[same] != own[i]) same++;
            // nothing is drawn between two units of one draw, so the second reads the copy made for the first
            ids[i] = same < i ? ids[same] : ReadWhileDrawn.toRead(own[i]);
        }
        for (int i = 0; i < ids.length; i++) binding.bind(units.get(i), ids[i]);
    }

    private static int textureId(Object tex, int unit) {
        // a name that is no texture (deleted since) is an error to bind on the core profile
        if (tex instanceof Integer i) return i != 0 && org.lwjgl.opengl.GL11.glIsTexture(i) ? i : 0;
        if (tex instanceof ResourceLocation rl) {
            var t = Minecraft.getInstance().getTextureManager().getTexture(rl);
            return t == null ? 0 : t.getId();
        }
        if (unit == 1) {
            // the lightmap unit of the old pipeline: the game's lightmap
            try {
                var gr = Minecraft.getInstance().gameRenderer;
                int before = RenderSystem.getShaderTexture(2);
                gr.lightTexture().turnOnLightLayer();
                int id = RenderSystem.getShaderTexture(2);
                RenderSystem.setShaderTexture(2, before); // on or off as the draw around this one has it
                return id;
            } catch (RuntimeException e) {
                return 0;
            }
        }
        return 0;
    }

    private void set(String name, float... v) {
        int loc = real(name);
        if (loc < 0) return;
        switch (v.length) {
            case 1 -> GL20.glUniform1f(loc, v[0]);
            case 3 -> GL20.glUniform3f(loc, v[0], v[1], v[2]);
            default -> GL20.glUniform4f(loc, v[0], v[1], v[2], v[3]);
        }
    }

    /** {@code gl_Fog}: GL's fog parameters as the mod's version layer keeps them ({@link LegacyGlFog}), the shader fog colour. */
    private void uploadFog() {
        float[] c = RenderSystem.getShaderFogColor();
        LegacyGlFog.Params fog = LegacyGlFog.of(program.drawsThroughUploader, RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd());
        float start = fog.start(), end = fog.end();
        set("lc_Fog.color", c[0], c[1], c[2], c[3]);
        set("lc_Fog.start", start);
        set("lc_Fog.end", end);
        set("lc_Fog.density", fog.density());
        set("lc_Fog.scale", end > start ? 1f / (end - start) : 0f);
    }

    /**
     * The lighting state: for an older mod's program what its GL calls set (glLight, glMaterial, glLightModel; GL's initial values until then); for a
     * 1.16 mod's program the game's two diffuse lights, which 1.16 set as GL lights ({@link LegacyFixedState#gameLighting}), in the eye space of the
     * draw's model-view matrix.
     */
    private void uploadLights() {
        if (!program.drawsThroughUploader) {
            LegacyFixedState.followCurrentColor();
            LegacyFixedState.current().forEachUniform(this::set);
            return;
        }
        org.joml.Vector3f[] dirs = shaderLights();
        LegacyFixedState.gameLighting(dirs == null || dirs[0] == null ? null : new float[] {dirs[0].x, dirs[0].y, dirs[0].z},
                dirs == null || dirs[1] == null ? null : new float[] {dirs[1].x, dirs[1].y, dirs[1].z}, RenderSystem.getModelViewMatrix())
                .forEachUniform(this::set);
    }

    private static volatile java.lang.reflect.Field shaderLightDirections;
    private static volatile boolean shaderLightsFailed;

    /** {@code RenderSystem}'s shader light directions (private; the game sets them with {@code setShaderLights}), or null when they cannot be read. */
    private static org.joml.Vector3f[] shaderLights() {
        if (shaderLightsFailed) return null;
        try {
            java.lang.reflect.Field f = shaderLightDirections;
            if (f == null) {
                f = RenderSystem.class.getDeclaredField("shaderLightDirections");
                f.setAccessible(true);
                shaderLightDirections = f;
            }
            return (org.joml.Vector3f[]) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            shaderLightsFailed = true;
            return null;
        }
    }
}
