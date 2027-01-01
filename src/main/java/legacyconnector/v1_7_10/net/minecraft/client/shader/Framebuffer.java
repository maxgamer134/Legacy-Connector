package legacyconnector.v1_7_10.net.minecraft.client.shader;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;

/**
 * 1.7.10 framebuffer, backed by a modern {@link RenderTarget}: a mod's own framebuffer is a {@link org.kylebeep.legacyconnector.client.OwnedTarget} of its size, and
 * {@link #mcc$main()} ({@code Minecraft.getFramebuffer()}) is the game's main target. The public ids (framebuffer object, colour texture,
 * depth buffer) are the real GL ids, so legacy code that binds them itself ({@code OpenGlHelper.func_153171_g}) reaches the right target.
 * {@link #framebufferRender} draws the colour texture over the bound target; with a legacy shader program bound it draws through that program
 * (post-processing passes, see LegacyProgramDraw).
 */
public class Framebuffer {
    private static Framebuffer main;

    public int framebufferTextureWidth;
    public int framebufferTextureHeight;
    public int framebufferWidth;
    public int framebufferHeight;
    public boolean useDepth = true;
    public int framebufferObject = -1;
    public int framebufferTexture = -1;
    public int depthBuffer = -1;
    public float[] framebufferColor = {1.0F, 1.0F, 1.0F, 0.0F};
    public int framebufferFilter = 9728;
    private RenderTarget mcc$target;
    private boolean mcc$isMain;

    public Framebuffer() {
        this.mcc$isMain = false;
    }

    public Framebuffer(int width, int height, boolean useDepth) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.<init>", this, width, height, useDepth);
        this.useDepth = useDepth;
        this.mcc$isMain = false;
        createBindFramebuffer(width, height);
    }

    private Framebuffer(RenderTarget target) {
        this.useDepth = target.useDepth;
        this.mcc$isMain = true;
        this.mcc$target = target;
        mcc$sync();
    }

    /** The game's main framebuffer ({@code Minecraft.getFramebuffer()}). */
    public static synchronized Framebuffer mcc$main() {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        if (main == null) main = new Framebuffer(target);
        main.mcc$target = target;
        main.mcc$sync();
        return main;
    }

    /**
     * A mod puts a framebuffer of its own in place of the game's ({@code Minecraft.framebufferMc}). The game drew into that one from then on and {@code getFramebuffer}
     * answered it; here the game keeps its target, and the mod's framebuffer stands for it. A mod that asks in every frame whether it is still there, and
     * found the game's again, made one after the other until the memory was full.
     */
    public static synchronized void mcc$replaceMain(Framebuffer value) {
        if (value == null || value.mcc$isMain || !renderThread()) return;
        value.deleteFramebuffer(); // the picture it had room for is the game's
        value.mcc$isMain = true;
        value.mcc$target = Minecraft.getInstance().getMainRenderTarget();
        value.useDepth = value.mcc$target.useDepth;
        value.mcc$target.bindWrite(false); // deleting left the window bound
        main = value;
        value.mcc$sync();
    }

    /** A view of a target the shim does not own (a post chain's temporary target): never resized or deleted through it. */
    static Framebuffer mcc$wrap(RenderTarget target) {
        return target == null ? null : new Framebuffer(target);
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
        return RenderSystem.isOnRenderThread();
    }

    /** Creates (or resizes) the target; like 1.7.10 it leaves no framebuffer of its own bound (binding "0" is the main target here). */
    public void createBindFramebuffer(int width, int height) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.createBindFramebuffer", this, width, height);
        framebufferWidth = framebufferTextureWidth = width;
        framebufferHeight = framebufferTextureHeight = height;
        if (mcc$isMain || !renderThread() || width <= 0 || height <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getMainRenderTarget() == null) return;
        if (mcc$target == null) mcc$target = org.kylebeep.legacyconnector.client.OwnedTarget.make(width, height, useDepth);
        else if (org.kylebeep.legacyconnector.client.OwnedTarget.letGo(mcc$target, framebufferObject, framebufferTexture, depthBuffer)
                || mcc$target.width != width || mcc$target.height != height) mcc$target.resize(width, height, Minecraft.ON_OSX);
        mcc$target.setClearColor(framebufferColor[0], framebufferColor[1], framebufferColor[2], framebufferColor[3]);
        mcc$sync();
        mc.getMainRenderTarget().bindWrite(false);
    }

    public void createFramebuffer(int width, int height) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.createFramebuffer", this, width, height);
        createBindFramebuffer(width, height);
    }

    public void deleteFramebuffer() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.deleteFramebuffer", this);
        if (mcc$isMain || mcc$target == null || !renderThread()) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeTargetChange();
        org.kylebeep.legacyconnector.client.OwnedTarget.delete(mcc$target, framebufferObject, framebufferTexture, depthBuffer);
        mcc$target = null;
        framebufferObject = framebufferTexture = depthBuffer = -1;
    }

    public void checkFramebufferComplete() {
        if (mcc$target != null && renderThread()) mcc$target.checkStatus();
    }

    public void setFramebufferFilter(int filter) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.setFramebufferFilter", this, filter);
        framebufferFilter = filter;
        if (mcc$target != null && renderThread()) mcc$target.setFilterMode(filter);
    }

    public void bindFramebufferTexture() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.bindFramebufferTexture", this);
        // through the legacy GL the render context tracks: a raw bind left the next legacy draws on the texture bound before
        if (mcc$target != null && renderThread()) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBindTexture(3553, mcc$target.getColorTextureId());
    }

    public void unbindFramebufferTexture() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.unbindFramebufferTexture", this);
        if (renderThread()) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBindTexture(3553, 0);
    }

    public void bindFramebuffer(boolean setViewport) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.bindFramebuffer", this, setViewport);
        if (!renderThread()) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeTargetChange();
        if (mcc$target != null) mcc$target.bindWrite(setViewport);
        if (mcc$target != null && !mcc$isMain) org.kylebeep.legacyconnector.v1_7_10.client.TickDrawing.ownTarget();
    }

    public void unbindFramebuffer() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.unbindFramebuffer", this);
        if (!renderThread()) return;
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeTargetChange();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    public void setFramebufferColor(float r, float g, float b, float a) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.setFramebufferColor", this, r, g, b, a);
        framebufferColor = new float[] {r, g, b, a};
        if (mcc$target != null) mcc$target.setClearColor(r, g, b, a);
    }

    public void framebufferClear() {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.framebufferClear", this);
        if (mcc$target == null || !renderThread()) return;
        // the clear binds this target and ends on framebuffer 0: what was batched is drawn first, and the main target is bound again
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$beforeTargetChange();
        mcc$target.setClearColor(framebufferColor[0], framebufferColor[1], framebufferColor[2], framebufferColor[3]);
        mcc$target.clear(Minecraft.ON_OSX);
        if (!mcc$isMain) Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /**
     * Draws the colour texture over the bound framebuffer (1.7.10 drew it to whatever was bound). A framebuffer drawn onto itself is a draw to
     * the window: legacy code binds "framebuffer 0" for the window, which here is the main target, so the game's final draw of the main target
     * to the screen arrives as one.
     */
    public void framebufferRender(int width, int height) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("FB7.framebufferRender", this, width, height);
        if (mcc$target == null || !renderThread()) return;
        float u = framebufferTextureWidth > 0 ? (float) framebufferWidth / framebufferTextureWidth : 1.0F;
        float v = framebufferTextureHeight > 0 ? (float) framebufferHeight / framebufferTextureHeight : 1.0F;
        if (GlStateManager._getInteger(0x8CA6) == mcc$target.frameBufferId) GlStateManager._glBindFramebuffer(36160, 0); // GL_DRAW_FRAMEBUFFER_BINDING
        if (org.kylebeep.legacyconnector.v1_7_10.client.LegacyProgramDraw.fullscreen(mcc$target.getColorTextureId(), width, height, u, v)) return;
        mcc$target.blitToScreen(width, height, true);
    }
}
