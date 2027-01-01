package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.common.NeoForgeConfig;
import org.kylebeep.legacyconnector.compat.IrisState;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The depth that RenderWorldLastEvent handlers draw against. 1.7.10 to 1.14.4 drew the translucent block layer with depth writes off
 * ({@code glDepthMask(false)} around the pass), so what a mod drew at the end of the world (particles, beams) showed through translucent blocks. The
 * modern layer writes depth, and a beam inside or behind a mod's translucent barrier was gone. The depth buffer is copied right before that
 * layer, and while legacy handlers draw the main target has that copy's texture as its depth, and its own again after: one full-screen copy a frame.
 * The layer itself and everything modern keep their depth. Frames in which no handler draws copy nothing ({@link DepthStandIn}). The main target
 * still names its own depth texture meanwhile ({@code getDepthTextureId}): a mod that hangs that one on a target of its own has the real depth.
 *
 * <p>With "Fabulous!" graphics the layer has a target of its own, but putting the targets together clears the main depth and fills it with that of a
 * screen-wide quad, so that at the end of the world everything a mod draws was hidden by nothing visible; the copy is the depth it needs there too. A
 * shader pack (Iris) draws the world into colour buffers of its own over the main target's depth texture, takes its own copy of it at the same place
 * and puts its picture on the main target before the handlers draw, so there it is the same again. Its hand is drawn with the world and is in the copy
 * (a see-through held item is not). {@code -Dlegacyconnector.worldLastDepth=false} turns all of it off.
 */
public final class WorldLastDepth {
    private WorldLastDepth() {}

    private static final boolean ON = org.kylebeep.legacyconnector.core.flags.Flags.WORLD_LAST_DEPTH.on();
    private static final List<BooleanSupplier> LISTENERS = new CopyOnWriteArrayList<>();
    /** The depth (and stencil) before the translucent layer. */
    private static RenderTarget before;
    private static boolean failed;
    /** The main target last asked for its depth attachment, and whether that is the texture it names (another mod may give it something else). */
    private static int askedTarget = -1, askedDepth = -1;
    private static boolean ownDepth;
    /** Whether the driver itself copies between these two; asked again for another copy or another main target. */
    private static boolean driverCopies;
    private static RenderTarget pairCopy;
    private static int pairTarget = -1, pairDepth = -1;
    private static final DepthStandIn STAND_IN = new DepthStandIn(new DepthStandIn.Copies() {
        @Override
        public boolean keep() {
            return copyBefore();
        }

        @Override
        public boolean onScreen() {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            return bound(GL30.GL_DRAW_FRAMEBUFFER_BINDING, main) || bound(GL30.GL_READ_FRAMEBUFFER_BINDING, main);
        }

        @Override
        public boolean putIn() {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (SecondWorldView.drawingWholeView() || !fits(before, main)) return false;
            // the copy stays valid until the next frame: 1.7.10 and 1.12.2 mods in one pack each draw their own event
            depthOf(main, before.getDepthTextureId());
            return true;
        }

        @Override
        public void putBack() {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            // asked for now: a handler that made the main target anew (a first enableStencil) gave it another texture
            depthOf(main, main.getDepthTextureId());
        }
    });

    /** A version's event bridge says whether a mod listens to its RenderWorldLastEvent (without one nothing is copied). */
    public static void listens(BooleanSupplier any) {
        LISTENERS.add(any);
    }

    /** Right before the translucent block layer of the main view (and after a shader pack's hand). */
    public static void beforeTranslucent() {
        if (!ON || failed || SecondWorldView.drawingWholeView()) return;
        STAND_IN.frame(RenderSystem.isOnRenderThread() && wanted());
    }

    private static boolean copyBefore() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        // these two leave another target bound, or none; the world's depth is the main target's all the same
        boolean elsewhere = Minecraft.useShaderTransparency() || Boolean.TRUE.equals(IrisState.shaderPackInUse());
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (!elsewhere && draw != main.frameBufferId) return false;
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            return copyBefore(main);
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        }
    }

    private static boolean copyBefore(RenderTarget main) {
        if (!ownDepth(main)) return false;
        RenderTarget last = before;
        before = fitting(before, main); // here, not at a handler's draw: making a target changes the bound texture
        // asked for a new target only: the answer makes some drivers wait for everything drawn so far
        boolean check = before != last;
        if (check) for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) { /* errors made by others */ }
        copy(main, before);
        if (check && GL11.glGetError() != GL11.GL_NO_ERROR) failed = true; // depth formats that do not match (another mod's main target): the real depth stays in use
        return !failed;
    }

    /**
     * Something is about to be drawn, cleared or read back on the render thread: every way a mod has to do that comes here (the game's vertex buffers, which
     * the emulated immediate mode, display lists and client arrays end in too, raw GL draws, and the copies and reads of a framebuffer). A change of the
     * emulated GL state is none: most handlers set some up in every frame and then find nothing to draw. Outside the handlers it does nothing.
     */
    public static void using() {
        if (RenderSystem.isOnRenderThread()) STAND_IN.drawing();
    }

    /** Runs legacy handlers against the depth before this frame's translucent layer, when there is one; it is put in place once one of them draws ({@link #using}). */
    public static void draw(Runnable handlers) {
        draw(handlers, () -> {});
    }

    /** {@link #draw(Runnable)} for handlers that draw through the emulated GL state, which batches: {@code finish} draws what they left, with the same depth. */
    public static void draw(Runnable handlers, Runnable finish) {
        writing(() -> GlStateManager.DEPTH.mask, RenderSystem::depthMask, () -> STAND_IN.draw(handlers, finish));
    }

    /**
     * Depth writes are on at the end of the world, as the old game and today's leave them. A shader pack's last pass (Iris, {@code renderFinalPass}) switches them
     * off and they stay so, while the game's render types only ever switch them off: the parts of a model a handler drew lay over each other in the order they
     * were drawn, and one saw into it. What was set is set again after.
     */
    static void writing(BooleanSupplier on, java.util.function.Consumer<Boolean> set, Runnable draw) {
        boolean was = on.getAsBoolean();
        if (!was) set.accept(true);
        try {
            draw.run();
        } finally {
            if (!was) set.accept(false);
        }
    }

    private static boolean wanted() {
        for (var any : LISTENERS) if (any.getAsBoolean()) return true;
        return false;
    }

    /** Depth, and the stencil that shares its texture. The caller restores both framebuffer bindings. */
    private static void copy(RenderTarget main, RenderTarget to) {
        WorldLastCount.copied();
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
        int what = GL11.GL_DEPTH_BUFFER_BIT | (main.isStencilEnabled() ? GL11.GL_STENCIL_BUFFER_BIT : 0);
        if (pairCopy != to || pairTarget != main.frameBufferId || pairDepth != main.getDepthTextureId()) {
            pairCopy = to;
            pairTarget = main.frameBufferId;
            pairDepth = main.getDepthTextureId();
            driverCopies = DepthBlits.driverCopies(what);
        }
        if (driverCopies) GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, to.width, to.height, what, GL11.GL_NEAREST);
        else GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, to.width, to.height, what, GL11.GL_NEAREST);
    }

    /** Hangs a depth texture on the main target, the way {@link RenderTarget#createBuffers} does. The bound targets stay. */
    private static void depthOf(RenderTarget main, int texture) {
        int bound = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (bound != main.frameBufferId) GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
        if (main.isStencilEnabled() && NeoForgeConfig.CLIENT.useCombinedDepthStencilAttachment.get()) {
            GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT, GL11.GL_TEXTURE_2D, texture, 0);
        } else {
            GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, texture, 0);
            if (main.isStencilEnabled()) GlStateManager._glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_STENCIL_ATTACHMENT, GL11.GL_TEXTURE_2D, texture, 0);
        }
        if (bound != main.frameBufferId) GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, bound);
    }

    /** Whether the depth the main target draws with is the texture it names, so that it can be taken off and hung back. Asked once per target. */
    private static boolean ownDepth(RenderTarget main) {
        int depth = main.getDepthTextureId();
        if (askedTarget == main.frameBufferId && askedDepth == depth) return ownDepth;
        askedTarget = main.frameBufferId;
        askedDepth = depth;
        main.bindWrite(false);
        ownDepth = attached(GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) == GL11.GL_TEXTURE && attached(GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME) == depth;
        return ownDepth;
    }

    private static int attached(int what) {
        return GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, what);
    }

    private static boolean bound(int binding, RenderTarget main) {
        return GL11.glGetInteger(binding) == main.frameBufferId;
    }

    private static boolean fits(RenderTarget target, RenderTarget main) {
        return target != null && target.width == main.width && target.height == main.height && target.isStencilEnabled() == main.isStencilEnabled();
    }

    /** A target of the main one's size and depth format. */
    private static RenderTarget fitting(RenderTarget target, RenderTarget main) {
        if (fits(target, main)) return target;
        if (target != null) target.destroyBuffers();
        target = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (main.isStencilEnabled()) target.enableStencil();
        main.bindWrite(false);
        return target;
    }
}
