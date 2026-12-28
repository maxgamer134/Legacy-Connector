package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A list with its own {@code renderBackground(graphics)} (1.20.1): the first thing the list's render called, before the dirt and not in its place. */
public interface LegacyListBackground1201 {
    void renderBackground(GuiGraphicsExtractor graphics);
}
