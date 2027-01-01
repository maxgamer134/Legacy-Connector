package org.kylebeep.legacyconnector.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.TankWidget;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;
import org.kylebeep.legacyconnector.compat.nei.SlotExtras;

/** A tank of a NEI page, in the size its handler gives it. */
final class PageTank extends TankWidget {
    private final NeiBridge.Recipe page;
    private final NeiBridge.Slot slot;

    PageTank(EmiIngredient fluid, NeiBridge.Recipe page, NeiBridge.Slot slot, legacyconnector.v1_7_10.codechicken.nei.PositionedStack.Tank tank, int x, int y) {
        super(fluid, x, y, tank.width + 2, tank.height + 2, tank.getCapacity() > 0 ? tank.getCapacity() : Math.max(1, slot.fluids().get(0).getAmount()));
        this.page = page;
        this.slot = slot;
    }

    /** How far the handler has moved the slot from its first place (a list that scrolls). */
    private int movedX, movedY;

    /** How the page is shown; while the slot draws, it is in the page's own pixels. */
    private org.kylebeep.legacyconnector.compat.nei.PageFit fit = org.kylebeep.legacyconnector.compat.nei.PageFit.FULL;
    private boolean drawing;

    PageTank fit(org.kylebeep.legacyconnector.compat.nei.PageFit fit) {
        this.fit = fit;
        return this;
    }

    @Override
    public Bounds getBounds() {
        Bounds b = super.getBounds();
        if (movedX != 0 || movedY != 0) b = new Bounds(b.x() + movedX, b.y() + movedY, b.width(), b.height());
        return drawing ? b : EmiPageFit.out(fit, b);
    }

    @Override
    public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        var place = SlotExtras.places(page, List.of(slot)).get(0);
        movedX = place.x - slot.x();
        movedY = place.y - slot.y();
        drawing = true;
        fit.push(draw);
        try {
            super.render(draw, fit.x(mouseX), fit.y(mouseY), delta);
        } finally {
            draw.pose().popPose();
            drawing = false;
        }
    }

    @Override
    public void drawOverlay(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        super.drawOverlay(draw, mouseX, mouseY, delta);
        SlotExtras.draw(page, slot, draw, getBounds().x() + 1, getBounds().y() + 1);
    }

    @Override
    protected void addSlotTooltip(List<ClientTooltipComponent> list) {
        PageSlot.addLines(page, slot, null, list);
        super.addSlotTooltip(list);
    }
}
