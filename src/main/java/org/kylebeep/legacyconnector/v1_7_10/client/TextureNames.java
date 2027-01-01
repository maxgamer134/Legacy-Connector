package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.function.IntSupplier;
import org.lwjgl.opengl.GL11C;

/**
 * Names for the textures old code makes. Name 1 is never among them: the old game took it for itself long before a mod drew anything, while the modern game
 * gives its first textures back and the driver hands the name out again. Mods that ask {@code glGetInteger(GL_TEXTURE_2D)} for the bound texture get GL's
 * answer to that, 1 for "switched on"; they compare it with their texture's name and leave out the bind when both are the same.
 */
public final class TextureNames {
    private TextureNames() {}

    /** A new texture name; on the render thread only. */
    public static int next() {
        return next(GL11C::glGenTextures);
    }

    static int next(IntSupplier driver) {
        int name = driver.getAsInt();
        return name == 1 ? driver.getAsInt() : name; // 1 stays taken, so it does not come again
    }

    /**
     * Gives a texture back; on the render thread only. Through the game's own call: it remembers what is bound and leaves out a bind it takes for done. A name
     * deleted behind its back while bound came again from the driver, and the bind of the new texture, its picture and its draws went to no texture at all.
     */
    public static void delete(int name) {
        com.mojang.blaze3d.platform.GlStateManager._deleteTexture(name);
        if (RenderContext.mcc$boundById() == name) RenderContext.mcc$boundById(0); // GL binds nothing in its place
    }

    /** Fills the buffer, from its position to its limit, with new names; its position stays. */
    public static void fill(java.nio.IntBuffer names) {
        for (int i = names.position(); i < names.limit(); i++) names.put(i, next());
    }
}
