package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPageDraw1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** 1.20.1's {@code PageButton.renderWidget}, for hooks of its texture; PageButtonTextureLegacy1201Mixin runs it and draws 1.21.1's sprite for vanilla's. */
@Mixin(value = PageButton.class, priority = 100)
public abstract class PageButtonDrawLegacy1201Mixin implements LegacyPageDraw1201 {
    @Shadow
    @Final
    private boolean isForward;

    private void lc$drawPage(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        PageButton self = (PageButton) (Object) this;
        int u = 0;
        int v = 192;
        if (self.isHoveredOrFocused()) u += 23;
        if (!this.isForward) v += 13;
        graphics.blit(BookViewScreen.BOOK_LOCATION, self.getX(), self.getY(), u, v, 23, 13);
    }

    @Override
    public void legacyconnector$drawPage(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        lc$drawPage(graphics, mouseX, mouseY, partialTick);
    }
}
