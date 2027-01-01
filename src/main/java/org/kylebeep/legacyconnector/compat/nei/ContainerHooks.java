package org.kylebeep.legacyconnector.compat.nei;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import legacyconnector.v1_7_10.codechicken.nei.guihook.GuiContainerManager;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler.RecipeTransferRectHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.kylebeep.legacyconnector.core.TooltipLines;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeys;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.client.ScreenEvents1710;

/**
 * The hooks NEI ran in every window with slots, the game's own too: a mod's input handlers (a key over an item, a click or the wheel on something the
 * mod drew), tooltip handlers and draw handlers ({@code GuiContainerManager.addInputHandler}, {@code addTooltipHandler}, {@code addDrawHandler}: before the
 * window, round each slot's item, over the window), in the shape of 1.7.10
 * ({@code codechicken.nei.guihook}) and of 1.6.4 and older ({@code codechicken.nei.forge}). The transfer areas of recipe handlers are {@link TransferAreas}'.
 */
public final class ContainerHooks {
    /** Handlers that threw: logged once, not asked again. */
    private static final Set<Object> FAILED = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    private ContainerHooks() {}

    public static void register(IEventBus bus) {
        registerDrawing(bus);
        bus.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            boolean any = !GuiContainerManager.objectHandlers.isEmpty() || !legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.objectHandlers.isEmpty();
            GuiContainer gui = any && mc.player != null && mc.screen instanceof AbstractContainerScreen<?> s ? ScreenEvents1710.windowOf(s) : null;
            if (gui != null) tick(gui);
        });
        bus.addListener((ScreenEvent.KeyPressed.Pre e) -> {
            leftOverAsked = false;
            GuiContainer gui = input(e.getScreen());
            if (gui != null && key(gui, character(e), LegacyKeys.toLegacy(e.getKeyCode()))) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.KeyPressed.Post e) -> {
            GuiContainer gui = leftOverAsked ? null : input(e.getScreen());
            if (gui != null && leftOverKey(gui, character(e), LegacyKeys.toLegacy(e.getKeyCode()))) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.MouseButtonPressed.Pre e) -> {
            pressedAt = System.currentTimeMillis();
            GuiContainer gui = input(e.getScreen());
            if (gui != null && click(gui, x(gui, e.getMouseX()), (int) e.getMouseY(), e.getButton())) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.MouseButtonReleased.Pre e) -> {
            GuiContainer gui = input(e.getScreen());
            if (gui != null) release(gui, x(gui, e.getMouseX()), (int) e.getMouseY(), e.getButton());
        });
        bus.addListener((ScreenEvent.MouseDragged.Pre e) -> {
            GuiContainer gui = input(e.getScreen());
            if (gui != null) drag(gui, x(gui, e.getMouseX()), (int) e.getMouseY(), e.getMouseButton(), System.currentTimeMillis() - pressedAt);
        });
        bus.addListener((ScreenEvent.MouseScrolled.Pre e) -> {
            int scrolled = (int) Math.signum(e.getScrollDeltaY());
            GuiContainer gui = scrolled == 0 ? null : input(e.getScreen());
            if (gui != null && scroll(gui, x(gui, e.getMouseX()), (int) e.getMouseY(), scrolled)) e.setCanceled(true);
        });
        bus.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Pre e) -> {
            GuiContainer gui = tooltips() && e.getScreen() instanceof AbstractContainerScreen<?> s ? ScreenEvents1710.windowOf(s) : null;
            shown = gui;
            mouseX = gui == null ? 0 : x(gui, e.getMouseX());
            mouseY = e.getMouseY();
            own = gui == null ? List.of() : pointerLines(gui, mouseX, mouseY);
        });
        bus.addListener((RenderTooltipEvent.Pre e) -> {
            if (shown != null && !drawingOwn && !own.isEmpty()) e.setCanceled(true); // the handlers' lines stand in place of the stack's
        });
        // after the mods' own tooltip handlers: NEI changed the finished tooltip
        bus.addListener(EventPriority.LOWEST, (ItemTooltipEvent e) -> {
            if (shown != null && !e.getItemStack().isEmpty() && net.minecraft.client.Minecraft.getInstance().isSameThread()) change(e);
        });
        bus.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) -> {
            GuiContainer gui = shown;
            if (gui == null) return;
            var screen = (AbstractContainerScreen<?>) e.getScreen();
            var slot = screen.getSlotUnderMouse();
            // NEI asked with no stack as well: lines for a part of the window that is no slot
            if (own.isEmpty() && (slot == null || !slot.hasItem()) && screen.getMenu().getCarried().isEmpty()) own = stackLines(gui, null, mouseX, mouseY, List.of());
            shown = null;
            if (own.isEmpty()) return;
            drawingOwn = true;
            try {
                e.getGuiGraphics().renderComponentTooltip(net.minecraft.client.Minecraft.getInstance().font, own.stream().<Component>map(LegacyText::literal).toList(),
                        e.getMouseX(), e.getMouseY());
            } finally {
                drawingOwn = false;
                own = List.of();
            }
        });
    }

    /** NEI drew the handlers' objects this far in front of the window: over the slots' items, behind the stack the pointer holds. */
    private static final float OBJECTS_Z = 250.0F;

    private static void registerDrawing(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Pre e) -> {
            GuiContainer gui = drawing(e.getScreen());
            if (gui != null) inFrame(e.getGuiGraphics(), ScreenEvents1710.offsetOf(gui), 0, 0, () -> preDraw(gui));
        });
        // posted with the pose at the window's corner, after the slots and the labels and before the held stack
        bus.addListener(EventPriority.LOWEST, (ContainerScreenEvent.Render.Foreground e) -> {
            var screen = e.getContainerScreen();
            GuiContainer gui = drawing(screen);
            if (gui == null) return;
            int dx = ScreenEvents1710.offsetOf(gui);
            inFrame(e.getGuiGraphics(), dx - screen.getGuiLeft(), -screen.getGuiTop(), OBJECTS_Z, () -> objects(gui, e.getMouseX() - dx, e.getMouseY()));
        });
    }

    /** A tick of an open window, which the object handlers of both shapes were told of. */
    static void tick(GuiContainer gui) {
        for (var h : GuiContainerManager.objectHandlers) ask(h, null, () -> {
            h.guiTick(gui);
            return null;
        });
        for (var h : legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.objectHandlers) ask(h, null, () -> {
            h.guiTick(gui);
            return null;
        });
    }

    /** The drawing of one slot in a window, in the window's frame: what the handlers put under its item, the slot, what they put over it. */
    public static void slot(AbstractContainerScreen<?> screen, GuiGraphics graphics, net.minecraft.world.inventory.Slot slot, Runnable draw) {
        GuiContainer gui = drawing(screen);
        Slot legacy = gui == null ? null : ScreenEvents1710.slotOf(gui, slot);
        if (legacy == null) {
            draw.run();
            return;
        }
        inFrame(graphics, 0, 0, 0, () -> underlay(gui, legacy));
        draw.run();
        inFrame(graphics, 0, 0, OBJECTS_Z, () -> overlay(gui, legacy));
    }

    private static GuiContainer drawing(net.minecraft.client.gui.screens.Screen screen) {
        boolean any = !GuiContainerManager.drawHandlers.isEmpty() || !legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.drawHandlers.isEmpty();
        return any && screen instanceof AbstractContainerScreen<?> s ? ScreenEvents1710.windowOf(s) : null;
    }

    private static void inFrame(GuiGraphics graphics, float x, float y, float z, Runnable draw) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, z);
        RenderContext.beginGui(graphics);
        try {
            draw.run();
        } finally {
            RenderContext.end();
            graphics.pose().popPose();
        }
    }

    /** The window being drawn while there are tooltip handlers, the pointer in it and the lines the handlers show for the pointer. */
    private static GuiContainer shown;
    private static int mouseX, mouseY;
    private static List<String> own = List.of();
    private static boolean drawingOwn, changing;
    private static long pressedAt;
    /** The window's own {@code keyTyped} handed its left-over key on already. */
    private static boolean leftOverAsked;

    private static void change(ItemTooltipEvent e) {
        if (changing) return; // a handler that asks for a tooltip itself
        changing = true;
        try {
            List<Component> before = List.copyOf(e.getToolTip());
            List<String> plain = before.stream().map(Component::getString).toList();
            List<String> lines = stackLines(shown, ItemStack.mcc$wrap(e.getItemStack()), mouseX, mouseY, plain);
            if (lines.equals(plain)) return;
            e.getToolTip().clear();
            e.getToolTip().addAll(TooltipLines.merge(before, plain, lines, LegacyText::literal));
        } finally {
            changing = false;
        }
    }

    private static GuiContainer input(net.minecraft.client.gui.screens.Screen screen) {
        boolean any = !legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers.isEmpty();
        for (var h : GuiContainerManager.inputHandlers) any |= !(h instanceof RecipeTransferRectHandler);
        return any && screen instanceof AbstractContainerScreen<?> s ? ScreenEvents1710.windowOf(s) : null;
    }

    private static boolean tooltips() {
        boolean any = !legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.tooltipHandlers.isEmpty();
        for (var h : GuiContainerManager.tooltipHandlers) any |= !(h instanceof RecipeTransferRectHandler);
        return any;
    }

    /** The pointer as the legacy window has it (its frame may stand beside the modern one). */
    private static int x(GuiContainer gui, double x) {
        return (int) x - ScreenEvents1710.offsetOf(gui);
    }

    /** The character LWJGL 2 gave with a key: what it types; the modern game sends it apart, after the key. */
    private static char character(ScreenEvent.KeyPressed e) {
        return org.kylebeep.legacyconnector.core.input.KeyCharacters.of(e.getKeyCode(), e.getScanCode(), org.lwjgl.glfw.GLFW.GLFW_PRESS, e.getModifiers());
    }

    // ------------------------------------------------------------------ what NEI's manager did, over both shapes of handler

    /** Every handler hears of the key, then the first that takes it keeps it from the window. */
    static boolean key(GuiContainer gui, char c, int key) {
        if (key == 0) return false;
        all(GuiContainerManager.inputHandlers, h -> h.onKeyTyped(gui, c, key));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers, h -> h.onKeyTyped(gui, c, key));
        return any(GuiContainerManager.inputHandlers, h -> h.keyTyped(gui, c, key))
                || any(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers, h -> h.keyTyped(gui, c, key));
    }

    /** A key the window had no use for. */
    public static boolean leftOverKey(GuiContainer gui, char c, int key) {
        leftOverAsked = true;
        return key != 0 && (GuiContainerManager.mcc$nextPageKey(key) || any(GuiContainerManager.inputHandlers, h -> h.lastKeyTyped(gui, c, key))
                || any(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers, h -> h.lastKeyTyped(gui, c, key)));
    }

    static boolean click(GuiContainer gui, int x, int y, int button) {
        all(GuiContainerManager.inputHandlers, h -> h.onMouseClicked(gui, x, y, button));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers, h -> h.onMouseClicked(gui, x, y, button));
        return any(GuiContainerManager.inputHandlers, h -> h.mouseClicked(gui, x, y, button))
                || any(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers, h -> h.mouseClicked(gui, x, y, button));
    }

    static void release(GuiContainer gui, int x, int y, int button) {
        all(GuiContainerManager.inputHandlers, h -> h.onMouseUp(gui, x, y, button));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers, h -> h.onMouseUp(gui, x, y, button));
    }

    static void drag(GuiContainer gui, int x, int y, int button, long held) {
        all(GuiContainerManager.inputHandlers, h -> h.onMouseDragged(gui, x, y, button, held));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers, h -> h.onMouseDragged(gui, x, y, button, held));
    }

    static boolean scroll(GuiContainer gui, int x, int y, int scrolled) {
        all(GuiContainerManager.inputHandlers, h -> h.onMouseScrolled(gui, x, y, scrolled));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers, h -> h.onMouseScrolled(gui, x, y, scrolled));
        return any(GuiContainerManager.inputHandlers, h -> h.mouseScrolled(gui, x, y, scrolled))
                || any(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers, h -> h.mouseScrolled(gui, x, y, scrolled));
    }

    /** What the handlers show for the pointer, whatever is under it. */
    static List<String> pointerLines(GuiContainer gui, int x, int y) {
        List<String> lines = through(GuiContainerManager.tooltipHandlers, List.of(), (h, l) -> h.handleTooltip(gui, x, y, l));
        return through(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.tooltipHandlers, lines, (h, l) -> h.handleTooltipFirst(gui, x, y, l));
    }

    /** A stack's tooltip as the handlers change it. */
    static List<String> stackLines(GuiContainer gui, ItemStack stack, int x, int y, List<String> tooltip) {
        List<String> lines = tooltip;
        if (stack != null) {
            lines = through(GuiContainerManager.tooltipHandlers, lines, (h, l) -> h.handleItemDisplayName(gui, stack, l));
            lines = through(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.tooltipHandlers, lines, (h, l) -> h.handleItemTooltip(gui, stack, l));
        }
        return through(GuiContainerManager.tooltipHandlers, lines, (h, l) -> h.handleItemTooltip(gui, stack, x, y, l));
    }

    static void preDraw(GuiContainer gui) {
        all(GuiContainerManager.drawHandlers, h -> h.onPreDraw(gui));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.drawHandlers, h -> h.onPreDraw(gui));
    }

    /** Every handler's objects, then what each puts over all of them. */
    static void objects(GuiContainer gui, int x, int y) {
        all(GuiContainerManager.drawHandlers, h -> h.renderObjects(gui, x, y));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.drawHandlers, h -> h.renderObjects(gui, x, y));
        all(GuiContainerManager.drawHandlers, h -> h.postRenderObjects(gui, x, y));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.drawHandlers, h -> h.postRenderObjects(gui, x, y));
    }

    static void underlay(GuiContainer gui, Slot slot) {
        all(GuiContainerManager.drawHandlers, h -> h.renderSlotUnderlay(gui, slot));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.drawHandlers, h -> h.renderSlotUnderlay(gui, slot));
    }

    static void overlay(GuiContainer gui, Slot slot) {
        all(GuiContainerManager.drawHandlers, h -> h.renderSlotOverlay(gui, slot));
        all(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.drawHandlers, h -> h.renderSlotOverlay(gui, slot));
    }

    private interface Change<H> {
        List<String> lines(H handler, List<String> before);
    }

    private static <H> List<String> through(List<H> handlers, List<String> lines, Change<H> change) {
        List<String> result = lines;
        for (H h : List.copyOf(handlers)) {
            List<String> before = result;
            List<String> after = ask(h, null, () -> change.lines(h, new ArrayList<>(before)));
            if (after != null) result = after;
        }
        return result;
    }

    private static <H> void all(List<H> handlers, Consumer<H> tell) {
        for (H h : List.copyOf(handlers)) ask(h, null, () -> {
            tell.accept(h);
            return null;
        });
    }

    private static <H> boolean any(List<H> handlers, Predicate<H> ask) {
        for (H h : List.copyOf(handlers)) if (ask(h, false, () -> ask.test(h))) return true;
        return false;
    }

    private static <T> T ask(Object handler, T otherwise, java.util.function.Supplier<T> call) {
        if (handler instanceof RecipeTransferRectHandler || FAILED.contains(handler)) return otherwise;
        try {
            return call.get();
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(handler)) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/NEI").warn("The window handler {} failed; it is not asked again", handler.getClass().getName(), e);
            }
            return otherwise;
        }
    }
}
