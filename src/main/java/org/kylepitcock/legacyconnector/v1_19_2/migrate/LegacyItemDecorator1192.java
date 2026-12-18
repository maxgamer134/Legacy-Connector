package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;

/**
 * Forge 43's {@code IItemDecorator.render(font, stack, xOffset, yOffset, blitOffset)}: a 1.19.2 decorator class implements this as well (the
 * {@code mc-bridges.tsv} self row of stage C), so its 1.21.1 {@code render(graphics, ...)} can call the old method ({@link ClientGaps1192#decorate}).
 */
public interface LegacyItemDecorator1192 {
    boolean render(Font font, ItemStack stack, int xOffset, int yOffset, float blitOffset);
}
