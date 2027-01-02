package legacyconnector.v1_12_2.net.minecraft.client.shader;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;

/**
 * 1.12.2 framebuffer, backed by a modern {@link RenderTarget}: a mod's own framebuffer is a {@link org.kylebeep.legacyconnector.client.OwnedTarget} of its size, and
 * {@link #mcc$main()} ({@code Minecraft.getFramebuffer()}) is the game's main target. The public ids (framebuffer object, colour
 * texture, depth buffer) are the modern target's GL names, so mods that bind them with raw GL calls get the real objects. Unbinding
 * returns drawing to the main target, as binding framebuffer 0 returned it to the window in 1.12.
 */
public class Framebuffer {
    private static Framebuffer main;
    public int framebufferTextureWidth;
    public int framebufferTextureHeight;
    public int framebufferWidth;
    public int framebufferHeight;
    public boolean useDepth;
    public int framebufferObject = -1;
    public int framebufferTexture = -1;
    public int depthBuffer = -1;
    public float[] framebufferColor = new float[] {1.0F, 1.0F, 1.0F, 0.0F};
    public int framebufferFilter = 9728;
    private volatile RenderTarget mcc$target;
    private boolean mcc$isMain;
    private boolean mcc$isGameMain;
    private final DeferredStencilRequest mcc$stencilRequests = new DeferredStencilRequest();
    private static final java.util.concurrent.atomic.AtomicBoolean mcc$stencilFailureLogged = new java.util.concurrent.atomic.AtomicBoolean();

    public Framebuffer(int width, int height, boolean useDepthIn) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.<init>", this, width, height, useDepthIn);
        this.useDepth = useDepthIn;
        this.mcc$isMain = false;
        this.mcc$isGameMain = false;
        createBindFramebuffer(width, height);
    }

    private Framebuffer(RenderTarget target, boolean gameMain) {
        this.useDepth = target.useDepth;
        this.mcc$isMain = true;
        this.mcc$isGameMain = gameMain;
        this.mcc$target = target;
        mcc$sync();
    }

    /** The game's main framebuffer ({@code Minecraft.getFramebuffer()}). */
    public static synchronized Framebuffer mcc$main() {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        if (main == null) main = new Framebuffer(target, true);
        main.mcc$target = target;
        main.mcc$sync();
        return main;
    }

    /**
     * A mod puts a framebuffer of its own in place of the game's ({@code Minecraft.framebuffer}). The game drew into that one from then on and {@code getFramebuffer}
     * answered it; here the game keeps its target, and the mod's framebuffer stands for it. A mod that asks in every frame whether it is still there, and
     * found the game's again, made one after the other until the memory was full.
     */
    public static synchronized void mcc$replaceMain(Framebuffer value) {
        if (value == null || value.mcc$isMain || !renderThread()) return;
        value.deleteFramebuffer(); // the picture it had room for is the game's
        value.mcc$isMain = value.mcc$isGameMain = true;
        value.mcc$target = Minecraft.getInstance().getMainRenderTarget();
        value.useDepth = value.mcc$target.useDepth;
        value.mcc$target.bindWrite(false); // deleting left the window bound
        main = value;
        value.mcc$sync();
    }

    /** A view of a target the shim does not own (a post chain's temporary target): never resized or deleted through it. */
    public static Framebuffer mcc$wrap(RenderTarget target) {
        return target == null ? null : new Framebuffer(target, false);
    }

    /** The modern target (null before it was created). */
    public RenderTarget mcc$target() {
        return mcc$target;
    }

    private void mcc$sync() {
        if (mcc$target == null) return;
        framebufferWidth = mcc$target.viewWidth;
        framebufferHeight = mcc$target.viewHeight;
        framebufferTextureWidth = mcc$target.width;
        framebufferTextureHeight = mcc$target.height;
        framebufferObject = mcc$target.frameBufferId;
        framebufferTexture = mcc$target.getColorTextureId();
        depthBuffer = useDepth ? org.kylebeep.legacyconnector.client.SharedDepth.number(mcc$target.getDepthTextureId()) : -1;
        framebufferFilter = mcc$target.filterMode;
    }

    private static boolean renderThread() {
        return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
    }

    public void createBindFramebuffer(int width, int height) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.createBindFramebuffer", this, width, height);
        framebufferWidth = framebufferTextureWidth = width;
        framebufferHeight = framebufferTextureHeight = height;
        if (mcc$isMain || !renderThread() || width <= 0 || height <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getMainRenderTarget() == null) return;
        // creating or resizing a target clears it and leaves framebuffer 0 (the window) bound: what was batched is drawn first, and the main
        // target is bound again after (1.12 left its own default bound; draws that followed went to the window and were lost)
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeTargetChange();
        if (mcc$target == null) mcc$target = org.kylebeep.legacyconnector.client.OwnedTarget.make(width, height, useDepth);
        else if (org.kylebeep.legacyconnector.client.OwnedTarget.letGo(mcc$target, framebufferObject, framebufferTexture, depthBuffer)
                || mcc$target.width != width || mcc$target.height != height) mcc$target.resize(width, height, Minecraft.ON_OSX);
        mcc$target.setClearColor(framebufferColor[0], framebufferColor[1], framebufferColor[2], framebufferColor[3]);
        mcc$sync();
        mc.getMainRenderTarget().bindWrite(false);
        mcc$bound = null;
    }

    public void createFramebuffer(int width, int height) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.createFramebuffer", this, width, height);
        createBindFramebuffer(width, height);
    }

    public void deleteFramebuffer() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.deleteFramebuffer", this);
        if (mcc$isMain || mcc$target == null || !renderThread()) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeTargetChange();
        org.kylebeep.legacyconnector.client.OwnedTarget.delete(mcc$target, framebufferObject, framebufferTexture, depthBuffer);
        mcc$bound = null; // whichever was bound: this ends on framebuffer 0, as making and clearing one do
        mcc$target = null;
        framebufferObject = framebufferTexture = depthBuffer = -1;
    }

    public boolean enableStencil() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.enableStencil", this);
        RenderTarget target = mcc$target;
        if (target == null) return false;
        if (!target.isStencilEnabled()) {
            if (renderThread()) {
                target.enableStencil();
                mcc$sync();
            } else {
                // Registration runs on a worker while the render thread waits inside client loading.
                // Waiting here would deadlock: the render queue is drained only after loading ends.
                // The caller reads the answer once (iChunUtil caches "stencils available" at init): report the pending enable as done.
                mcc$stencilPending = true;
                mcc$stencilRequests.submit(target, () -> mcc$isGameMain
                                ? Minecraft.getInstance().getMainRenderTarget() : mcc$target,
                        call -> com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(call::run),
                        () -> {
                        if (!target.isStencilEnabled()) {
                            target.enableStencil();
                            mcc$sync();
                        }
                    }, t -> {
                        mcc$stencilPending = false;
                        if (mcc$stencilFailureLogged.compareAndSet(false, true))
                            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Framebuffer")
                                    .warn("Could not enable the requested legacy stencil buffer", t);
                });
            }
        }
        return target.isStencilEnabled() || mcc$stencilPending;
    }

    private volatile boolean mcc$stencilPending;

    /** Phantom: {@link #isStencilEnabled}. */
    @Deprecated
    public boolean stencilEnabled;

    public static boolean mcc$get$stencilEnabled(Framebuffer f) {
        return f.isStencilEnabled();
    }

    /** Switching it on adds the stencil at once (1.12.2 did with the next createFramebuffer); a target's stencil is never taken away again. */
    public static void mcc$set$stencilEnabled(Framebuffer f, boolean value) {
        if (value) f.enableStencil();
    }

    public boolean isStencilEnabled() {
        return mcc$target != null && (mcc$target.isStencilEnabled() || mcc$stencilPending);
    }

    public void checkFramebufferComplete() {
        if (mcc$target != null) mcc$target.checkStatus();
    }

    public void setFramebufferFilter(int framebufferFilterIn) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.setFramebufferFilter", this, framebufferFilterIn);
        framebufferFilter = framebufferFilterIn;
        if (mcc$target != null && renderThread()) mcc$target.setFilterMode(framebufferFilterIn);
    }

    public void bindFramebufferTexture() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.bindFramebufferTexture", this);
        // through the game's texture state, which the render context reads: a raw bind left legacy draws on the texture bound before
        if (mcc$target != null && renderThread()) legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.bindTexture(mcc$target.getColorTextureId());
    }

    public void unbindFramebufferTexture() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.unbindFramebufferTexture", this);
        if (renderThread()) legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.bindTexture(0);
    }

    public void bindFramebuffer(boolean setViewport) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.bindFramebuffer", this, setViewport);
        if (!renderThread()) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeTargetChange();
        if (mcc$target != null) mcc$target.bindWrite(setViewport);
        if (mcc$target != null && !mcc$isMain) org.kylebeep.legacyconnector.v1_7_10.client.TickDrawing.ownTarget();
        mcc$bound = this;
    }

    /** The framebuffer legacy code bound last (null after it unbound one: drawing went back to the game's target). */
    private static volatile Framebuffer mcc$bound;

    /** The target legacy drawing goes to now: the framebuffer bound last, else the game's main target. */
    public static RenderTarget mcc$boundTarget() {
        Framebuffer fb = mcc$bound;
        return fb != null && fb.mcc$target != null ? fb.mcc$target : Minecraft.getInstance().getMainRenderTarget();
    }

    public void unbindFramebuffer() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.unbindFramebuffer", this);
        if (!renderThread()) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeTargetChange();
        if (mcc$target != null) mcc$target.unbindWrite();
        mcc$bound = null;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    public void setFramebufferColor(float red, float green, float blue, float alpha) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.setFramebufferColor", this, red, green, blue, alpha);
        framebufferColor[0] = red;
        framebufferColor[1] = green;
        framebufferColor[2] = blue;
        framebufferColor[3] = alpha;
        if (mcc$target != null) mcc$target.setClearColor(red, green, blue, alpha);
    }

    public void framebufferClear() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.framebufferClear", this);
        if (mcc$target == null || !renderThread()) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeTargetChange();
        mcc$target.setClearColor(framebufferColor[0], framebufferColor[1], framebufferColor[2], framebufferColor[3]);
        mcc$target.clear(Minecraft.ON_OSX);
        mcc$bound = null;
        if (!mcc$isMain) Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    public void framebufferRender(int width, int height) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.framebufferRender", this, width, height);
        framebufferRenderExt(width, height, true);
    }

    /** Draws the colour texture over the whole window (a mod's loading screen, a blurred copy). */
    public void framebufferRenderExt(int width, int height, boolean disableBlend) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB12.framebufferRenderExt", this, width, height, disableBlend);
        if (mcc$target == null || !renderThread()) return;
        // with a legacy shader program bound: drawn through it (post-processing passes), see LegacyProgramDraw
        float u = framebufferTextureWidth > 0 ? (float) framebufferWidth / framebufferTextureWidth : 1.0F;
        float v = framebufferTextureHeight > 0 ? (float) framebufferHeight / framebufferTextureHeight : 1.0F;
        if (org.kylebeep.legacyconnector.v1_7_10.client.LegacyProgramDraw.fullscreen(mcc$target.getColorTextureId(), width, height, u, v)) return;
        mcc$target.blitToScreen(width, height, disableBlend);
    }
}
