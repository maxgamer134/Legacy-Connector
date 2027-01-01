package org.kylebeep.legacyconnector.compat.nei;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiOverlayButton;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiRecipe;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiRecipeButton;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiRecipeButton.UpdateRecipeButtonsEvent;
import legacyconnector.v1_7_10.codechicken.nei.recipe.HandlerInfo;
import legacyconnector.v1_7_10.codechicken.nei.recipe.RecipeHandlerRef;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.client.gui.GuiGraphics;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The buttons mods put beside a recipe in GTNH's NEI ({@link UpdateRecipeButtonsEvent}), for the recipe viewer (JEI, EMI). The viewer draws its own
 * transfer button; where a mod put another in place of NEI's, that one gets the click and marks the ingredients.
 */
public final class PageButtons {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/NEI");
    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();
    /** What a GUI holds changes while its recipes are looked at. */
    private static final long TRANSFER_MILLIS = 1000;

    private record Transfer(GuiContainer gui, OverlayFill.Page page, GuiOverlayButton button, long made) {}

    private static Transfer last;

    private PageButtons() {}

    /** The legacy GUI the recipes were opened from, null when there is none. */
    public static GuiContainer openGui() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return player != null && player.containerMenu instanceof LegacyMenu menu && menu.clientGui() instanceof GuiContainer gui ? gui : null;
    }

    /** The buttons of a page as NEI made them: its own for the transfer, unless the handler wants none, and what mods add, replace and remove. */
    static List<GuiRecipeButton> all(GuiContainer gui, OverlayFill.Page page, int width, int height) {
        if (page == null || !(page.handler() instanceof TemplateRecipeHandler handler) || page.index() < 0) return List.of();
        try {
            GuiRecipe screen = new RecipeScreen(handler, page.index(), 0, 0);
            screen.firstGui = gui;
            screen.prevGui = gui;
            RecipeHandlerRef ref = RecipeHandlerRef.of(handler, page.index());
            HandlerInfo info = legacyconnector.v1_7_10.codechicken.nei.recipe.GuiRecipeTab.getHandlerInfo(handler);
            var pre = new UpdateRecipeButtonsEvent.Pre(screen, ref, width, height, info);
            if (MinecraftForge.EVENT_BUS.post(pre)) return pre.buttonList;
            List<GuiRecipeButton> own = new ArrayList<>();
            if (info == null || info.getShowOverlayButton()) own.add(new GuiOverlayButton(gui, ref, 0, 0));
            var post = new UpdateRecipeButtonsEvent.Post(screen, ref, width, height, own);
            MinecraftForge.EVENT_BUS.post(post);
            return post.buttonList;
        } catch (RuntimeException | LinkageError e) {
            failed(page.handler().getClass(), "make its recipe buttons", e);
            return List.of();
        }
    }

    /** The buttons the viewer has none of its own for. */
    public static List<GuiRecipeButton> added(GuiContainer gui, OverlayFill.Page page, int width, int height) {
        List<GuiRecipeButton> out = new ArrayList<>();
        for (GuiRecipeButton button : all(gui, page, width, height)) if (button != null && !(button instanceof GuiOverlayButton)) out.add(button);
        return out;
    }

    /** The button for a transfer into the GUI, null when a mod took it away. Made anew every second at most: the viewers ask for it in every frame. */
    public static GuiOverlayButton transfer(GuiContainer gui, OverlayFill.Page page) {
        long now = net.minecraft.Util.getMillis();
        Transfer t = last;
        if (t == null || t.gui != gui || t.page.index() != page.index() || !same(t.page, page) || now - t.made > TRANSFER_MILLIS) {
            GuiOverlayButton found = null;
            for (GuiRecipeButton button : all(gui, page, 0, 0)) if (button instanceof GuiOverlayButton overlay) found = overlay;
            if (found != null) found.setRequireShiftForOverlayRecipe(false); // the viewers' button moves items without shift
            last = t = new Transfer(gui, page, found, now);
        }
        return t.button;
    }

    /** A crafting recipe gets a handler of its own each time it is asked for. */
    private static boolean same(OverlayFill.Page a, OverlayFill.Page b) {
        return a.handler() == b.handler() || a.recipe() != null && a.recipe() == b.recipe();
    }

    /** Whether a mod's button stands in for NEI's. */
    public static boolean replaced(GuiOverlayButton button) {
        return button != null && button.getClass() != GuiOverlayButton.class;
    }

    /** A click on the button. NEI's buttons act when the mouse is let go. */
    public static boolean press(GuiRecipeButton button) {
        if (!button.enabled || !button.visible) return false;
        try {
            button.mouseReleased(button.xPosition, button.yPosition);
            return true;
        } catch (RuntimeException | LinkageError e) {
            failed(button.getClass(), "take a click", e);
            return false;
        }
    }

    /** Draws the button at a place of the screen, and its marks on the ingredients while the mouse is on it. */
    public static void draw(GuiRecipeButton button, GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        button.xPosition = x;
        button.yPosition = y;
        legacy(button, graphics, "draw", () -> {
            button.update();
            button.drawButton(Minecraft.getMinecraft(), mouseX, mouseY);
        });
    }

    /** As below on a page shown smaller, whose room starts at ({@code x}, {@code y}). */
    public static void drawMarks(GuiRecipeButton button, GuiGraphics graphics, int x, int y, PageFit fit, int frameX, int frameY) {
        fit.push(graphics, x, y);
        try {
            drawMarks(button, graphics, frameX, frameY);
        } finally {
            graphics.pose().popPose();
        }
    }

    /** The button's marks on the ingredients; {@code x}, {@code y}: where the frame of the handler's page starts. */
    public static void drawMarks(GuiRecipeButton button, GuiGraphics graphics, int x, int y) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 200);
        try {
            legacy(button, graphics, "mark the ingredients", button::drawItemOverlay);
        } finally {
            graphics.pose().popPose();
        }
    }

    private static void legacy(GuiRecipeButton button, GuiGraphics graphics, String what, Runnable drawing) {
        RenderContext.beginGui(graphics);
        try {
            drawing.run();
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            failed(button.getClass(), what, e);
        } finally {
            RenderContext.end();
        }
    }

    /** What the button says, and its keys, one a line. */
    public static List<String> tooltip(GuiRecipeButton button, int mouseX, int mouseY) {
        try {
            List<String> tip = new ArrayList<>();
            List<String> own = button.handleTooltip(new ArrayList<>());
            if (own != null) tip.addAll(own);
            Map<String, String> keys = button.handleHotkeys(mouseX, mouseY, new LinkedHashMap<>());
            if (keys != null) keys.forEach((key, text) -> tip.add("\u00a77" + (key == null || key.isEmpty() ? "" : key + " - ") + text));
            return tip;
        } catch (RuntimeException | LinkageError e) {
            failed(button.getClass(), "say what it does", e);
            return List.of();
        }
    }

    private static void failed(Class<?> type, String what, Throwable e) {
        if (FAILED.add(type)) LOG.warn("NEI recipe button {} failed to {}: {}", type.getName(), what, e.toString());
    }
}
