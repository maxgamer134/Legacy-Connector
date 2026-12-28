package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A page button that can run 1.20.1's draw (PageButtonDrawLegacy1201Mixin). */
public interface LegacyPageDraw1201 {
    void legacyconnector$drawPage(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick);
}
