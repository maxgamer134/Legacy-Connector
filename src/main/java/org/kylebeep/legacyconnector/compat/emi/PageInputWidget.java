package org.kylebeep.legacyconnector.compat.emi;

import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;
import org.kylebeep.legacyconnector.compat.nei.PageFit;
import org.kylebeep.legacyconnector.compat.nei.PageInput;
import org.kylebeep.legacyconnector.compat.nei.PageSize;
import org.kylebeep.legacyconnector.compat.nei.SlotExtras;
import org.kylebeep.legacyconnector.util.Declared;

/** A legacy recipe page's tooltips, and the keys and clicks on it that no slot takes, for the handler that drew it ({@link PageInput}). Draws nothing. */
final class PageInputWidget extends Widget {
    private static java.lang.reflect.Method matchesKey;
    private static Object viewRecipes, viewUses;
    private static boolean lookedUp;

    /** The page under the mouse as last drawn, and when: EMI has no wheel for the parts of a page, so its recipe screen's own is asked first. */
    private static PageInputWidget hovered;
    private static long hoveredAt;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> hovered = null);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.MouseScrolled.Pre e) -> {
            int scroll = (int) Math.signum(e.getScrollDeltaY());
            PageInputWidget over = hovered;
            if (scroll == 0 || over == null || net.minecraft.Util.getMillis() - hoveredAt > 500 || !e.getScreen().getClass().getName().equals("dev.emi.emi.screen.RecipeScreen")) return;
            NeiBridge.Recipe recipe = over.page.get();
            if (PageInput.scroll(recipe, over.lastX + PageSize.x(recipe), over.lastY + PageSize.y(recipe), scroll)) e.setCanceled(true);
        });
    }

    private final Supplier<NeiBridge.Recipe> page;
    private final Bounds bounds;

    private final Tooltip tooltip;

    interface Tooltip {
        List<ClientTooltipComponent> at(int mouseX, int mouseY);
    }

    private final PageFit fit;

    PageInputWidget(Supplier<NeiBridge.Recipe> page, int width, int height, PageFit fit, Tooltip tooltip) {
        this.page = page;
        this.fit = fit;
        this.tooltip = tooltip;
        this.bounds = new Bounds(0, 0, width, height);
    }

    @Override
    public Bounds getBounds() {
        return bounds;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (bounds.contains(mouseX, mouseY)) {
            hovered = this;
            hoveredAt = net.minecraft.Util.getMillis();
            lastX = fit.x(mouseX);
            lastY = fit.y(mouseY);
        } else if (hovered == this) {
            hovered = null;
        }
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        NeiBridge.Recipe recipe = page.get();
        int x = fit.x(mouseX), y = fit.y(mouseY);
        return !onSlot(recipe, x, y) && send(recipe, x, y, button, false, false, "mouse button " + button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean recipes = matches(true, keyCode, scanCode), uses = !recipes && matches(false, keyCode, scanCode);
        if (!recipes && !uses) return false;
        int[] mouse = mouse();
        if (mouse == null) return false;
        NeiBridge.Recipe recipe = page.get();
        return !onSlot(recipe, mouse[0], mouse[1]) && send(recipe, mouse[0], mouse[1], -1, recipes, uses, recipes ? "recipe key" : "uses key");
    }

    private static boolean send(NeiBridge.Recipe recipe, int x, int y, int button, boolean recipes, boolean uses, String name) {
        return PageInput.handle(recipe, x + PageSize.x(recipe), y + PageSize.y(recipe), button, recipes, uses, false, name,
                (usage, fluid) -> EmiViewer.show(usage, fluid));
    }

    /** EMI gives the click to every widget there, a slot takes it when the button is let go. */
    private static boolean onSlot(NeiBridge.Recipe recipe, int x, int y) {
        int left = PageSize.x(recipe), shift = PageSize.y(recipe);
        for (var slots : List.of(recipe.inputs(), recipe.outputs(), recipe.others())) {
            for (var place : SlotExtras.places(recipe, slots)) if (new Bounds(place.x - left - 1, place.y - shift - 1, 18, 18).contains(x, y)) return true;
        }
        return false;
    }

    /** Where the mouse was in this page when it was last asked for a tooltip: EMI passes no position with a key. */
    private int lastX = Integer.MIN_VALUE, lastY;

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        lastX = fit.x(mouseX);
        lastY = fit.y(mouseY);
        return tooltip.at(lastX, lastY);
    }

    private int[] mouse() {
        return lastX == Integer.MIN_VALUE ? null : new int[] {lastX, lastY};
    }

    private static boolean matches(boolean recipes, int keyCode, int scanCode) {
        try {
            if (!lookedUp) {
                lookedUp = true;
                Class<?> config = Class.forName("dev.emi.emi.config.EmiConfig");
                viewRecipes = config.getField("viewRecipes").get(null);
                viewUses = config.getField("viewUses").get(null);
                matchesKey = Declared.publicMethod(viewRecipes.getClass(), "matchesKey", int.class, int.class);
            }
            return matchesKey != null && (Boolean) matchesKey.invoke(recipes ? viewRecipes : viewUses, keyCode, scanCode);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }
}
