package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;

/**
 * The target behind a framebuffer a 1.7.10 or 1.12.2 mod made. Those games deleted a framebuffer's texture, depth buffer and framebuffer object each
 * only while the public field with its number was above -1, so a mod keeps the picture by writing -1 into {@code framebufferTexture} before it deletes the
 * framebuffer (Modern Warfare Cubed draws each gun once for its slot that way). The modern target deletes everything it holds.
 */
public class OwnedTarget extends RenderTarget {
    OwnedTarget(boolean useDepth) {
        super(useDepth);
    }

    /** As the game's TextureTarget is made: with its buffers, cleared. */
    public static RenderTarget make(int width, int height, boolean useDepth) {
        OwnedTarget target = new OwnedTarget(useDepth);
        target.resize(width, height, Minecraft.ON_OSX);
        return target;
    }

    /**
     * Lets go of what the mod took out of its framebuffer: a number below 0 in the field stands for it. Nothing deletes these objects any more but the
     * mod itself. True when there was something.
     */
    public static boolean letGo(RenderTarget target, int object, int texture, int depth) {
        if (!(target instanceof OwnedTarget own)) return false;
        boolean taken = false;
        if (object < 0 && own.frameBufferId >= 0) {
            own.frameBufferId = -1;
            taken = true;
        }
        if (texture < 0 && own.colorTextureId >= 0) {
            own.colorTextureId = -1;
            taken = true;
        }
        if (depth < 0 && own.useDepth && own.depthBufferId >= 0) {
            own.depthBufferId = -1;
            taken = true;
        }
        return taken;
    }

    /** Deletes what the fields still name. Deleting leaves framebuffer 0 bound, the window, which is not where the game draws: its target is bound again. */
    public static void delete(RenderTarget target, int object, int texture, int depth) {
        letGo(target, object, texture, depth);
        target.destroyBuffers();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }
}
