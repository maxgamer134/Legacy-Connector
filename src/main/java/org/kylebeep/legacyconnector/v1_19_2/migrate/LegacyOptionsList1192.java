package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.OptionsList;

/**
 * The super class of a mod's own options list up to 1.20.1: its {@code super(minecraft, width, height, top, bottom, itemHeight)}, which 1.21.1 no longer
 * has ({@link OptionsLists1192} builds the same list where a mod only says {@code new}).
 */
public class LegacyOptionsList1192 extends OptionsList {
    public LegacyOptionsList1192(Minecraft minecraft, int width, int height, int top, int bottom, int itemHeight) {
        super(minecraft, width, new OptionsLists1192.Host(minecraft, width, height));
        updateSizeAndPosition(width, Math.max(0, bottom - top), top);
        OptionsLists1192.look(this, width, height);
    }
}
