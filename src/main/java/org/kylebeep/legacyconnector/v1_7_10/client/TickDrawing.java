package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * GL drew at any time: a mod may fill a framebuffer of its own from a client tick, with its own projection and program. The layer's drawing needs a context
 * ({@link RenderContext#beginWorld}), which a tick has none of. So one begins when legacy code binds a framebuffer of its own in its client tick event, and ends
 * with the event. A tick that binds none stays as it is: what it drew into the game's target was cleared before the next frame anyway.
 */
public final class TickDrawing {
    private static boolean posting;
    private static boolean open;

    private TickDrawing() {}

    /** Posts a legacy client tick event. */
    public static void during(Runnable event) {
        if (posting || !RenderSystem.isOnRenderThread()) {
            event.run();
            return;
        }
        posting = true;
        try {
            event.run();
        } finally {
            posting = false;
            if (open) {
                open = false;
                try {
                    RenderContext.flushPending(); // into the target bound now, as GL did
                } finally {
                    RenderContext.end();
                }
            }
        }
    }

    /** Legacy code has bound a framebuffer that is not the game's. */
    public static void ownTarget() {
        if (!posting || open || RenderContext.active() || !RenderSystem.isOnRenderThread()) return;
        RenderContext.beginWorld(new PoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                RenderContext.KIND_WORLD, true);
        open = true;
    }
}
