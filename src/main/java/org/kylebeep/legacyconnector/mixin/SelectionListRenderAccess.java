package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A list's rows ({@code renderListItems}, protected): 1.16 code called {@code renderList(pose, x, y, mouseX, mouseY, partialTick)} itself (GuiLists1165). */
@Mixin(AbstractSelectionList.class)
public interface SelectionListRenderAccess {
    @Invoker("renderListItems")
    void legacyconnector$renderListItems(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick);
}
