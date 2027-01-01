package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;

/**
 * 1.12.2's {@code RenderGlobal.loadRenderers} told the game's own two leaves whether graphics are fancy, whenever the player changed that. Mods' leaves
 * ask those two for their layer and whether they are opaque, or pass the level on to theirs.
 */
final class LeafGraphics1122 {
    private static Boolean told;

    private LeafGraphics1122() {}

    /** Before the frame that builds the chunks anew. */
    static void follow() {
        boolean now = Minecraft.getInstance().options.graphicsMode().get() != GraphicsStatus.FAST;
        if (told != null && told == now) return;
        told = now;
        tell(now);
    }

    static void tell(boolean fancy) {
        Blocks.LEAVES.setGraphicsLevel(fancy);
        Blocks.LEAVES2.setGraphicsLevel(fancy);
    }
}
