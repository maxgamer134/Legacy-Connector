package legacyconnector.v1_7_10.net.minecraft.client.shader;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;

/**
 * A post-processing chain read from {@code shaders/post/<name>.json} (Thaumcraft's warp desaturation and blur), run by the
 * modern {@link PostChain} over the framebuffer it was made for. A chain the modern game cannot load (a program in a GLSL
 * version the core profile rejects) logs once and does nothing.
 */
public class ShaderGroup {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Shaders");

    private final Framebuffer mainFramebuffer;
    private final String shaderGroupName;
    /** The passes in the order they run. */
    public final List<Shader> listShaders = new ArrayList<>();
    private PostChain mcc$chain;
    private int mainFramebufferWidth;
    private int mainFramebufferHeight;
    private float field_148036_j;
    private float field_148037_k;
    /** The frame this chain last ran in (see {@link #loadShaderGroup}). */
    private long mcc$drawnFrame = -1L;
    private static long mcc$frame;

    /** A new frame starts (RenderFrameEvent.Pre, also in menus). */
    public static void mcc$newFrame() {
        mcc$frame++;
    }

    /** How many frames ago the chain last ran (-1: never); for client checks. */
    public long mcc$framesSinceDrawn() {
        return mcc$drawnFrame < 0 ? -1L : mcc$frame - mcc$drawnFrame;
    }

    /** Whether a modern chain was loaded (false when the program could not be compiled). */
    public boolean mcc$loaded() {
        return mcc$chain != null;
    }

    public ShaderGroup(TextureManager textures, IResourceManager resources, Framebuffer main, ResourceLocation location) {
        this.mainFramebuffer = main;
        this.shaderGroupName = location == null ? "" : location.toString();
        var mc = net.minecraft.client.Minecraft.getInstance();
        var target = mcc$target();
        this.mainFramebufferWidth = target.width;
        this.mainFramebufferHeight = target.height;
        if (location == null) return;
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            // GL objects can only be made on the render thread (a driver call elsewhere aborts the JVM)
            LOG.warn("The post shader {} was made off the render thread and is not loaded", location);
            return;
        }
        try {
            var modern = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    org.kylebeep.legacyconnector.core.Ids.namespace(location.getResourceDomain()),
                    org.kylebeep.legacyconnector.core.Ids.normalizePath(location.getResourcePath()));
            // through Object: the verifier would load both client classes to check the assignment (a dedicated server refuses that)
            mcc$chain = (PostChain) (Object) new Chain(mc, target, modern);
            mcc$chain.resize(target.width, target.height);
        } catch (Exception | LinkageError e) {
            LOG.warn("The post shader {} could not be loaded: {}", location, e.toString());
            mcc$chain = null;
            listShaders.clear();
        }
    }

    /** What the chain reads and writes as {@code minecraft:main}: the framebuffer the group was made with, the game's when that is none. */
    private com.mojang.blaze3d.pipeline.RenderTarget mcc$target() {
        var own = mainFramebuffer == null ? null : mainFramebuffer.mcc$target();
        return own != null ? own : net.minecraft.client.Minecraft.getInstance().getMainRenderTarget();
    }

    /** Whether it draws over a framebuffer of the mod's: the game never runs such a group, so the mod runs it as often as it likes. */
    private boolean mcc$offScreen() {
        return mainFramebuffer != null && mainFramebuffer.mcc$target() != null && !mainFramebuffer.mcc$isMain();
    }

    /**
     * The chain of a group legacy code made. The group makes every pass of the file through {@link #addShader}, as legacy Minecraft's did while its
     * constructor read the file, so a mod's group makes passes of its own (for its own uniforms) there.
     */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private final class Chain extends PostChain {
        Chain(net.minecraft.client.Minecraft mc, com.mojang.blaze3d.pipeline.RenderTarget target, net.minecraft.resources.ResourceLocation file)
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

    /** Adds a pass; the chain's file is read through here too. */
    public Shader addShader(String programName, Framebuffer in, Framebuffer out) throws java.io.IOException {
        if (mcc$chain == null || in == null || out == null) return null;
        Shader shader = new Shader(programName, in, out, mcc$linear);
        listShaders.add(shader);
        return shader;
    }

    /** Frees the chain's framebuffers and programs. */
    public void deleteShaderGroup() {
        if (mcc$chain != null) {
            mcc$chain.close();
            mcc$chain = null;
            listShaders.clear();
        }
    }

    /** Sizes the chain's framebuffers to the window. */
    public void createBindFramebuffers(int width, int height) {
        mainFramebufferWidth = width;
        mainFramebufferHeight = height;
        if (mcc$chain != null) mcc$chain.resize(width, height);
    }

    /** Runs the chain over its framebuffer; {@code partialTicks} advances the chain's clock as in 1.7.10. */
    public void loadShaderGroup(float partialTicks) {
        // once per frame: 1.7.10's EntityRenderer.updateCameraAndRender ran the renderer's chain after the world every frame; here the world
        // render's end runs it (RenderEvents1710), and a mod that also runs it itself (a renderer subclass calling super.updateCameraAndRender,
        // a render tick handler calling this) does not run it a second time
        if (mcc$drawnFrame == mcc$frame && !mcc$offScreen()) return;
        mcc$drawnFrame = mcc$frame;
        float delta = partialTicks < field_148037_k ? 1.0F - field_148037_k + partialTicks : partialTicks - field_148037_k;
        field_148037_k = partialTicks;
        field_148036_j += delta;
        while (field_148036_j > 20.0F) field_148036_j -= 20.0F;
        if (mcc$chain == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        try {
            var target = mcc$target();
            if (target.width != mainFramebufferWidth || target.height != mainFramebufferHeight) createBindFramebuffers(target.width, target.height);
            mcc$syncPasses();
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
