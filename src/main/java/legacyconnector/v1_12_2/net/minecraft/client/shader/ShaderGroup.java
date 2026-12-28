package legacyconnector.v1_12_2.net.minecraft.client.shader;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;

/**
 * 1.12.2 post-processing chain ({@code shaders/post/<name>.json}), run by a modern {@link PostChain} over a framebuffer (normally the
 * main one). {@code EntityRenderer.getShaderGroup()} returns a view of the game's active chain. Mods tune its passes through
 * {@link #listShaders} and their uniforms. A chain the modern game cannot load logs once and does nothing.
 */
public class ShaderGroup {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Shaders");
    private final Framebuffer mainFramebuffer;
    private final String shaderGroupName;
    /** The passes (Shader views of the chain's passes, then those added with addShader). */
    public final List<Shader> listShaders = new ArrayList<>();
    private PostChain mcc$chain;
    private final boolean mcc$owned;
    private float time;
    private float lastStamp;

    public ShaderGroup(TextureManager textureManagerIn, IResourceManager resourceManagerIn, Framebuffer mainFramebufferIn, ResourceLocation resourceLocationIn) {
        this.mainFramebuffer = mainFramebufferIn;
        this.shaderGroupName = resourceLocationIn == null ? "" : resourceLocationIn.toString();
        this.mcc$owned = true;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var target = mainFramebufferIn != null && mainFramebufferIn.mcc$target() != null ? mainFramebufferIn.mcc$target() : mc.getMainRenderTarget();
        if (resourceLocationIn == null) return;
        if (!org.kylebeep.legacyconnector.v1_12_2.client.PostShaders1122.usable(resourceLocationIn.mcc$modern())) return;
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            LOG.warn("The post shader {} was made off the render thread and is not loaded", resourceLocationIn);
            return;
        }
        try {
            // through Object: the verifier would load both client classes to check the assignment (a dedicated server refuses that)
            mcc$chain = (PostChain) (Object) new Chain(mc, target, resourceLocationIn.mcc$modern());
            mcc$chain.resize(target.width, target.height);
        } catch (Exception | LinkageError e) {
            LOG.warn("The post shader {} could not be loaded: {}", resourceLocationIn, e.toString());
            mcc$chain = null;
            listShaders.clear();
        }
    }

    private ShaderGroup(PostChain chain) {
        this.mainFramebuffer = Framebuffer.mcc$main();
        this.shaderGroupName = chain.getName();
        this.mcc$chain = chain;
        this.mcc$owned = false;
        mcc$loadPasses();
    }

    private static ShaderGroup current;

    /** A view of the game's active post chain (EntityRenderer.getShaderGroup), or null. */
    public static synchronized ShaderGroup mcc$of(PostChain chain) {
        if (chain == null) return null;
        if (current == null || current.mcc$chain != chain) current = new ShaderGroup(chain);
        return current;
    }

    private void mcc$loadPasses() {
        List<PostPass> passes = mcc$passes(mcc$chain);
        if (passes != null) for (PostPass pass : passes) listShaders.add(new Shader(pass));
    }

    /**
     * The chain of a group legacy code made. The group makes every pass of the file through {@link #addShader}, as legacy Minecraft's did while its
     * constructor read the file, so a mod's group makes passes of its own (for its own uniforms) there.
     */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private final class Chain extends PostChain {
        Chain(net.minecraft.client.Minecraft mc, com.mojang.blaze3d.pipeline.RenderTarget target, net.minecraft.resources.Identifier file)
                throws java.io.IOException {
            super(mc.getTextureManager(), mc.getResourceManager(), target, file);
        }

        // called from the super constructor: the enclosing instance is there already, fields of this class are not
        @Override
        public PostPass addPass(String name, com.mojang.blaze3d.pipeline.RenderTarget in, com.mojang.blaze3d.pipeline.RenderTarget out, boolean linear)
                throws java.io.IOException {
            mcc$chain = this;
            mcc$linear = linear;
            try {
                Shader shader = ShaderGroup.this.addShader(name, mcc$view(in), mcc$view(out));
                mcc$syncPasses();
                return shader == null ? null : shader.mcc$pass();
            } finally {
                mcc$linear = false;
            }
        }
    }

    /** The filter of the pass being read from the file (legacy files have none). */
    private boolean mcc$linear;

    private Framebuffer mcc$view(com.mojang.blaze3d.pipeline.RenderTarget target) {
        return target != null && mainFramebuffer != null && mainFramebuffer.mcc$target() == target ? mainFramebuffer : Framebuffer.mcc$wrap(target);
    }

    /** The chain runs what {@link #listShaders} holds: legacy Minecraft ran that list, and mods change it. */
    private void mcc$syncPasses() {
        List<PostPass> passes = mcc$passes(mcc$chain);
        List<PostPass> now = new ArrayList<>();
        for (Shader shader : listShaders) if (shader != null) now.add(shader.mcc$pass());
        if (passes == null || passes.equals(now)) return;
        passes.clear();
        passes.addAll(now);
    }

    @SuppressWarnings("unchecked")
    private static List<PostPass> mcc$passes(PostChain chain) {
        try {
            var f = PostChain.class.getDeclaredField("passes");
            f.setAccessible(true);
            return (List<PostPass>) f.get(chain);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("The passes of a post shader cannot be listed: {}", e.toString());
            return null;
        }
    }

    public void deleteShaderGroup() {
        if (mcc$chain != null && mcc$owned) mcc$chain.close();
        mcc$chain = null;
        listShaders.clear();
    }

    public Shader addShader(String programName, Framebuffer framebufferIn, Framebuffer framebufferOut) throws java.io.IOException {
        if (mcc$chain == null || framebufferIn == null || framebufferOut == null) return null;
        Shader shader = mcc$owned ? new Shader(programName, framebufferIn, framebufferOut, mcc$linear)
                : new Shader(mcc$chain.addPass(programName, framebufferIn.mcc$target(), framebufferOut.mcc$target(), false));
        listShaders.add(shader);
        return shader;
    }

    public Framebuffer getFramebufferRaw(String attributeName) {
        if (mcc$chain == null) return null;
        try {
            return Framebuffer.mcc$wrap(mcc$chain.getTempTarget(attributeName));
        } catch (RuntimeException e) {
            return null;
        }
    }

    public void createBindFramebuffers(int width, int height) {
        if (mcc$chain != null) mcc$chain.resize(width, height);
    }

    public void render(float partialTicks) {
        float delta = partialTicks < lastStamp ? 1.0F - lastStamp + partialTicks : partialTicks - lastStamp;
        lastStamp = partialTicks;
        time += delta;
        while (time > 20.0F) time -= 20.0F;
        if (mcc$chain == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        try {
            if (mcc$owned) mcc$syncPasses();
            mcc$chain.process(delta);
            net.minecraft.client.Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        } catch (RuntimeException e) {
            LOG.warn("The post shader {} failed and is turned off: {}", shaderGroupName, e.toString());
            deleteShaderGroup();
        }
    }

    public final String getShaderGroupName() {
        return mcc$chain != null ? mcc$chain.getName() : shaderGroupName;
    }
}
