package legacyconnector.v1_12_2.net.minecraft.client.shader;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntSupplier;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.renderer.EffectInstance;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;

/**
 * 1.12.2 shader program ({@code shaders/program/<name>.json} with its vertex and fragment shaders), run as a modern
 * {@link EffectInstance}. A program the modern game cannot compile (GLSL the core profile rejects) logs once and draws nothing.
 */
public class ShaderManager {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Shaders");
    private static final ShaderDefault DEFAULT_SHADER_UNIFORM = new ShaderDefault();
    private final String programFilename;
    private final EffectInstance mcc$effect;
    /** A program that draws with the fixed-function matrices, bound around the mod's own draws; the effect is null then. */
    private final org.kylebeep.legacyconnector.core.glsl.JsonProgram mcc$program;
    private final Map<String, IntSupplier> mcc$textures = new HashMap<>();
    private final Map<String, ShaderUniform> mcc$uniforms = new HashMap<>();

    public ShaderManager(IResourceManager resourceManager, String programName) {
        this.programFilename = programName;
        EffectInstance effect = null;
        org.kylebeep.legacyconnector.core.glsl.JsonProgram program = null;
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            try {
                program = org.kylebeep.legacyconnector.core.glsl.JsonProgram.load(ShaderManager::mcc$read, programName);
                if (program == null) effect = new EffectInstance(net.minecraft.client.Minecraft.getInstance().getResourceManager(), programName);
            } catch (Exception | LinkageError e) {
                LOG.warn("The shader program {} could not be loaded: {}", programName, e.toString());
            }
        } else {
            LOG.warn("The shader program {} was made off the render thread and is not loaded", programName);
        }
        this.mcc$effect = effect;
        this.mcc$program = program;
    }

    private static String mcc$read(String namespace, String path) throws java.io.IOException {
        var id = net.minecraft.resources.Identifier.fromNamespaceAndPath(UnitIds1122.namespace(namespace),
                org.kylebeep.legacyconnector.core.Ids.normalizePath(path));
        try (var in = net.minecraft.client.Minecraft.getInstance().getResourceManager().getResourceOrThrow(id).open()) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    ShaderManager(EffectInstance effect) {
        this.programFilename = effect == null ? "" : effect.getName();
        this.mcc$effect = effect;
        this.mcc$program = null;
    }

    public void deleteShader() {
        if (mcc$effect != null) mcc$effect.close();
        if (mcc$program != null) mcc$program.delete();
    }

    public void endShader() {
        if (mcc$effect != null) mcc$effect.clear();
        if (mcc$program == null) return;
        mcc$program.end();
        for (int i = 0; i < mcc$program.samplers().size(); i++) {
            if (!mcc$textures.containsKey(mcc$program.samplers().get(i))) continue;
            legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.setActiveTexture(legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit + i);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.bindTexture(0);
        }
        legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.setActiveTexture(legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit);
    }

    /** The blending calls of this version, for a program file's {@code blend}. */
    private static final org.kylebeep.legacyconnector.core.glsl.JsonBlend.Gl MCC_BLEND = new org.kylebeep.legacyconnector.core.glsl.JsonBlend.Gl() {
        @Override
        public void blend(boolean on) {
            if (on) legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableBlend();
            else legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.disableBlend();
        }

        @Override
        public void equation(int equation) {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.glBlendEquation(equation);
        }

        @Override
        public void function(int src, int dst) {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.blendFunc(src, dst);
        }

        @Override
        public void functions(int src, int dst, int srcAlpha, int dstAlpha) {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.tryBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
        }
    };

    public void useShader() {
        if (mcc$effect != null) {
            mcc$effect.apply();
            org.kylebeep.legacyconnector.core.glsl.JsonBlend.forget();
        }
        if (mcc$program == null) return;
        mcc$program.blend(MCC_BLEND);
        if (mcc$program.cull()) legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableCull();
        else legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.disableCull();
        for (int i = 0; i < mcc$program.samplers().size(); i++) {
            IntSupplier texture = mcc$textures.get(mcc$program.samplers().get(i));
            if (texture == null) continue;
            legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.setActiveTexture(legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit + i);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.enableTexture2D();
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.bindTexture(texture.getAsInt());
        }
        mcc$program.use();
    }

    /** A texture for a sampler: a texture id (Integer), a Framebuffer (its colour texture) or a texture object. */
    public void addSamplerTexture(String samplerName, Object samplerTexture) {
        if ((mcc$effect == null && mcc$program == null) || samplerTexture == null) return;
        IntSupplier id;
        if (samplerTexture instanceof Integer i) id = () -> i;
        else if (samplerTexture instanceof Framebuffer fb) id = () -> fb.mcc$target() == null ? fb.framebufferTexture : fb.mcc$target().getColorTextureId();
        else if (samplerTexture instanceof legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.ITextureObject t) id = t::getGlTextureId;
        else return;
        if (mcc$program != null) mcc$textures.put(samplerName, id);
        else mcc$effect.setSampler(samplerName, id);
    }

    /** Two returns: where the two client types met in one variable the verifier would look for what they share. */
    private Object mcc$uniform(String name) {
        if (mcc$program != null) return mcc$program.uniform(name);
        return mcc$effect.getUniform(name);
    }

    public ShaderUniform getShaderUniform(String name) {
        if (mcc$effect == null && mcc$program == null) return null;
        ShaderUniform u = mcc$uniforms.get(name);
        if (u == null) {
            Object modern = mcc$uniform(name);
            if (modern == null) return null;
            // through Object: the verifier would load both client classes to check the argument (a dedicated server refuses that)
            u = new ShaderUniform(name, 4, 1, this, (com.mojang.blaze3d.shaders.AbstractUniform) modern);
            mcc$uniforms.put(name, u);
        }
        return u;
    }

    public ShaderUniform getShaderUniformOrDefault(String name) {
        ShaderUniform u = getShaderUniform(name);
        return u == null ? DEFAULT_SHADER_UNIFORM : u;
    }

    public int getProgram() {
        return mcc$program != null ? mcc$program.id() : mcc$effect == null ? 0 : mcc$effect.getId();
    }

    public String getProgramFilename() {
        return programFilename;
    }
}
