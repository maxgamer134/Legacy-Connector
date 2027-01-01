package org.kylebeep.legacyconnector.v1_12_2.client;

import org.kylebeep.legacyconnector.client.CreateWorldButtons;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiMainMenu;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiOpenEvent;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiScreenEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Forge's client events for 1.12.2 mods from the modern ones: screens opening (the title screen is announced as a {@link GuiMainMenu}),
 * set up, drawn and their buttons pressed, also for the game's own screens through a stand-in GuiScreen (buttons mods add to those
 * become modern widgets); input while playing, chat, the field of view and sounds.
 */
public final class ScreenEvents1122 {
    private ScreenEvents1122() {}

    /** What legacy code sees as the current screen while an opening is announced, when that differs from the modern one. */
    static GuiScreen openingFrom;

    /** A legacy stand-in of a modern screen. */
    public interface Modern {
        Screen mcc$modern();

        /** Copies the modern screen's size and state into the stand-in. */
        void mcc$sync();
    }

    public static void register() {
        org.kylebeep.legacyconnector.core.client.WorldTypeEditors.add(ModernScreens1122::worldTypes, ModernScreens1122::createWorld);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onOpening);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onTickAfterScreens);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onInitPre);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onInit);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::followButtons);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onEffectPanel);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onRenderPre);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onRenderPost);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onBackground);
        org.kylebeep.legacyconnector.core.client.ContainerBackgrounds.listen(net.neoforged.bus.api.EventPriority.NORMAL,
                e -> backgroundDrawn(e.getScreen(), e.getGuiGraphics()));
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onMousePressed);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onMousePressedPost);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onMouseReleased);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onMouseReleasedPost);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onMouseScrolled);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onKeyPressed);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onKeyPressedPost);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onKeyReleased);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onKeyReleasedPost);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onCharTyped);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onButtonForPolling);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onFrameEnd);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onCharTypedPost);
        NeoForge.EVENT_BUS.addListener(ScreenEvents1122::onForeground);
        InputEvents1122.register();
    }

    // ------------------------------------------------------------------ input on the game's own screens

    /*
     * Forge 1.12 posted GuiScreenEvent.MouseInputEvent / KeyboardInputEvent around every GuiScreen's handleMouseInput / handleKeyboardInput, the
     * game's screens included: mods add clickable things to the creative inventory or the furnace that way (Techguns' creative-inventory tab cancels
     * the Pre event of a click on its button). Legacy screens post them themselves (GuiScreen.mcc$dispatchMouse); for the modern screens they come
     * from the modern screen input events, with the click as LWJGL 2 state (Mouse.getEventButton(), getEventX()).
     */

    private static boolean mouseInput(Screen screen, double mouseX, double mouseY, int button, boolean pressed, int wheel, boolean pre) {
        Class<? extends Event> type = pre ? GuiScreenEvent.MouseInputEvent.Pre.class : GuiScreenEvent.MouseInputEvent.Post.class;
        if (screen == null || legacyHost(screen) || !wants(type)) return false;
        GuiScreen view = legacyOf(screen);
        if (view == null) return false;
        boolean outer = org.kylebeep.legacyconnector.v1_12_2.client.InputEvent1122.mouseDispatching;
        int ob = InputEvent1122.eventButton, ow = legacyconnector.v1_12_2.org.lwjgl.input.Mouse.mcc$getEventWheel(), ox = InputEvent1122.guiX, oy = InputEvent1122.guiY;
        int opx = InputEvent1122.eventX, opy = InputEvent1122.eventY;
        boolean os = InputEvent1122.eventButtonState;
        InputEvent1122.mouseDispatching = true;
        InputEvent1122.eventButton = button;
        InputEvent1122.eventButtonState = pressed;
        legacyconnector.v1_12_2.org.lwjgl.input.Mouse.mcc$setEventWheel(wheel);
        InputEvent1122.guiX = (int) mouseX;
        InputEvent1122.guiY = (int) mouseY;
        try {
            var window = net.minecraft.client.Minecraft.getInstance().getWindow();
            double scale = window.getGuiScale();
            InputEvent1122.eventX = (int) (mouseX * scale);
            InputEvent1122.eventY = window.getHeight() - (int) (mouseY * scale) - 1;
        } catch (RuntimeException e) {
            InputEvent1122.eventX = (int) mouseX;
            InputEvent1122.eventY = (int) mouseY;
        }
        try {
            return post(pre ? new GuiScreenEvent.MouseInputEvent.Pre(view) : new GuiScreenEvent.MouseInputEvent.Post(view));
        } finally {
            InputEvent1122.mouseDispatching = outer;
            InputEvent1122.eventButton = ob;
            InputEvent1122.eventButtonState = os;
            legacyconnector.v1_12_2.org.lwjgl.input.Mouse.mcc$setEventWheel(ow);
            InputEvent1122.guiX = ox;
            InputEvent1122.guiY = oy;
            InputEvent1122.eventX = opx;
            InputEvent1122.eventY = opy;
        }
    }

    private static boolean keyInput(Screen screen, int glfwKey, char c, boolean pressed, boolean pre) {
        Class<? extends Event> type = pre ? GuiScreenEvent.KeyboardInputEvent.Pre.class : GuiScreenEvent.KeyboardInputEvent.Post.class;
        if (screen == null || legacyHost(screen) || !wants(type)) return false;
        GuiScreen view = legacyOf(screen);
        if (view == null) return false;
        boolean outer = InputEvent1122.keyDispatching;
        int ok = InputEvent1122.eventKey;
        char oc = InputEvent1122.eventCharacter;
        boolean os = InputEvent1122.eventKeyState;
        InputEvent1122.keyDispatching = true;
        InputEvent1122.eventKey = glfwKey < 0 ? 0 : org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeys.toLegacy(glfwKey);
        InputEvent1122.eventCharacter = c;
        InputEvent1122.eventKeyState = pressed;
        try {
            return post(pre ? new GuiScreenEvent.KeyboardInputEvent.Pre(view) : new GuiScreenEvent.KeyboardInputEvent.Post(view));
        } finally {
            InputEvent1122.keyDispatching = outer;
            InputEvent1122.eventKey = ok;
            InputEvent1122.eventCharacter = oc;
            InputEvent1122.eventKeyState = os;
        }
    }

    /** Whether {@link #onButtonForPolling} left a button event that the end of the frame clears. */
    private static boolean polledButton;

    /** Forge posted it for every container, the game's own too, right after the texts of its foreground (a mod's screen posts its own). */
    private static void onForeground(net.neoforged.neoforge.client.event.ContainerScreenEvent.Render.Foreground e) {
        var type = legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiContainerEvent.DrawForeground.class;
        if (legacyHost(e.getContainerScreen()) || !wants(type)) return;
        if (!(legacyOf(e.getContainerScreen()) instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer container)) return;
        RenderContext.beginGui(e.getGuiGraphics());
        try {
            post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiContainerEvent.DrawForeground(container, e.getMouseX(), e.getMouseY()));
        } finally {
            RenderContext.end();
        }
    }

    /*
     * LWJGL 2's getEventButton() kept answering the last event after the game's input loop: code drawing its own button asks it from the render tick
     * (Galacticraft's Space Race Manager button on the pause screen). The press or release is kept until the frame after it has been drawn.
     */
    private static void onButtonForPolling(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre e) {
        legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEvent(e.getButton(), e.getAction() != org.lwjgl.glfw.GLFW.GLFW_RELEASE);
        polledButton = true;
    }

    private static void onFrameEnd(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) {
        if (!polledButton) return;
        polledButton = false;
        legacyconnector.v1_7_10.org.lwjgl.input.Mouse.mcc$setEvent(-1, false);
    }

    static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre e) {
        if (mouseInput(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton(), true, 0, true)) {
            e.setCanceled(true);
            return;
        }
        pressed = null;
        if (e.getButton() != 0 || legacyHost(e.getScreen())) return;
        GuiScreen shown = org.kylebeep.legacyconnector.core.client.LegacyScreenView.existing(e.getScreen(), GuiScreen.class);
        if (shown == null) return;
        for (Object o : shown.mcc$gameButtons) {
            if (!(o instanceof Mirror m) || m.widget == null || !m.widget.active || !m.widget.visible || !m.widget.isMouseOver(e.getMouseX(), e.getMouseY())) continue;
            if (!e.getScreen().children().contains(m.widget)) continue; // on a tab that is not the one shown
            // Forge announced the presses of the screen's own buttons too
            m.readPosition();
            GuiScreen view = legacyOf(e.getScreen());
            if (post(new GuiScreenEvent.ActionPerformedEvent.Pre(view, m.button, view.mcc$buttons()))) e.setCanceled(true);
            else pressed = m;
            return;
        }
    }

    /** A press of the game mode's button wrote whether the two that hardcore does without can be pressed. */
    private static void gameModePressed(GuiScreen view) {
        boolean on = true;
        for (Object o : view.mcc$gameButtons) if (o instanceof Mirror m && m.button.id == 6 && m.widget != null) on = m.widget.active;
        for (Object o : view.mcc$gameButtons) {
            if (o instanceof Mirror m && m.enabled != null && (m.button.id == 6 || m.button.id == 7)) m.button.enabled = m.enabled.written(on);
        }
    }

    private static void onMousePressedPost(ScreenEvent.MouseButtonPressed.Post e) {
        Mirror m = pressed;
        pressed = null;
        if (m != null && e.getButton() == 0 && net.minecraft.client.Minecraft.getInstance().screen == e.getScreen()) {
            m.readPosition();
            GuiScreen view = legacyOf(e.getScreen());
            if (view instanceof ModernScreens1122.CreateWorldView && m.button.id == 2) gameModePressed(view);
            post(new GuiScreenEvent.ActionPerformedEvent.Post(view, m.button, view.mcc$buttons()));
        }
        mouseInput(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton(), true, 0, false);
    }

    private static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre e) {
        if (mouseInput(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton(), false, 0, true)) e.setCanceled(true);
    }

    private static void onMouseReleasedPost(ScreenEvent.MouseButtonReleased.Post e) {
        mouseInput(e.getScreen(), e.getMouseX(), e.getMouseY(), e.getButton(), false, 0, false);
    }

    private static void onMouseScrolled(ScreenEvent.MouseScrolled.Pre e) {
        int wheel = (int) Math.round(e.getScrollDeltaY() * 120.0D);
        if (wheel != 0 && mouseInput(e.getScreen(), e.getMouseX(), e.getMouseY(), -1, false, wheel, true)) e.setCanceled(true);
    }

    private static void onKeyPressed(ScreenEvent.KeyPressed.Pre e) {
        if (keyInput(e.getScreen(), e.getKeyCode(), '\0', true, true)) e.setCanceled(true);
    }

    private static void onKeyPressedPost(ScreenEvent.KeyPressed.Post e) {
        keyInput(e.getScreen(), e.getKeyCode(), '\0', true, false);
    }

    private static void onKeyReleased(ScreenEvent.KeyReleased.Pre e) {
        if (keyInput(e.getScreen(), e.getKeyCode(), '\0', false, true)) e.setCanceled(true);
    }

    /** LWJGL 2 delivered the typed character with the key; GLFW sends it separately (as a key event without a key code). */
    private static void onCharTyped(ScreenEvent.CharacterTyped.Pre e) {
        if (Character.charCount(e.getCodePoint()) == 1 && keyInput(e.getScreen(), -1, (char) e.getCodePoint(), true, true)) e.setCanceled(true);
    }

    private static void onCharTypedPost(ScreenEvent.CharacterTyped.Post e) {
        characterHandled(e.getScreen(), e.getCodePoint());
    }

    private static void onKeyReleasedPost(ScreenEvent.KeyReleased.Post e) {
        keyInput(e.getScreen(), e.getKeyCode(), '\0', false, false);
    }

    /** After a screen took a key itself: 1.12.2 posted the Post event for it too, as long as that screen was still the open one. */
    public static void keyHandled(Screen screen, int key, boolean pressed) {
        if (net.minecraft.client.Minecraft.getInstance().screen == screen) keyInput(screen, key, '\0', pressed, false);
    }

    /** After the wheel turned over a screen that is still open, whether the screen took it or not. */
    public static void wheelTurned(Screen screen, double mouseX, double mouseY, double turned) {
        int wheel = (int) Math.round(turned * 120.0D);
        if (wheel != 0 && net.minecraft.client.Minecraft.getInstance().screen == screen) mouseInput(screen, mouseX, mouseY, -1, false, wheel, false);
    }

    /** Called after a screen consumed a typed character; NeoForge only posts its Post event for unhandled input. */
    public static void characterHandled(Screen screen, char character) {
        keyInput(screen, -1, character, true, false);
    }

    static boolean wants(Class<? extends Event> type) {
        return MinecraftForge.EVENT_BUS.mcc$hasListeners(type);
    }

    static boolean post(Event event) {
        return wants(event.getClass()) && MinecraftForge.EVENT_BUS.post(event);
    }

    private static boolean legacyHost(Screen s) {
        return s instanceof LegacyScreen1122 || s instanceof LegacyContainerScreen1122;
    }

    /** The legacy screen a modern one shows, or the stand-in view of a modern screen. */
    static GuiScreen legacyOf(Screen s) {
        if (s instanceof LegacyScreen1122 ls) return ls.legacy();
        if (s instanceof LegacyContainerScreen1122 cs && cs.legacy() != null) return cs.legacy();
        if (s == null) return null;
        GuiScreen view = org.kylebeep.legacyconnector.core.client.LegacyScreenView.of(s, GuiScreen.class, () -> ModernScreens1122.viewOf(s));
        if (view instanceof Modern m) m.mcc$sync();
        return view;
    }

    /** The screens of containers the server opened, until they are shown. */
    private static final java.util.Set<Screen> SERVED = java.util.Collections.newSetFromMap(new WeakHashMap<>());

    /** A mod's container screen the server asked for: Forge showed it like any other, so the handlers hear of it when the game puts it up. */
    static void openedByServer(Screen screen) {
        if (screen instanceof LegacyContainerScreen1122 container && container.legacy() != null) SERVED.add(screen);
    }

    /**
     * The GuiOpenEvent of legacy screens a mod shows itself is posted when they are displayed ({@code ClientGui1122.display}); this one is for the game's
     * screens and for the container screens the server opened.
     */
    static void onOpening(ScreenEvent.Opening e) {
        boolean served = SERVED.remove(e.getNewScreen());
        if (legacyHost(e.getNewScreen()) && !served || !wants(GuiOpenEvent.class)) return;
        GuiScreen original = legacyOf(e.getNewScreen());
        GuiOpenEvent legacy = new GuiOpenEvent(original);
        boolean cancelled;
        // 1.12 opened the create-world screen straight from the world list; the modern game shows a loading message in between
        openingFrom = e.getNewScreen() instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen create
                ? legacyOf(ModernScreens1122.worldListOf(create)) : null;
        try {
            cancelled = MinecraftForge.EVENT_BUS.post(legacy);
        } finally {
            openingFrom = null;
        }
        if (!cancelled && legacy.getGui() == original && original instanceof ModernScreens1122.CreateWorldView view) view.mcc$applySelection();
        if (cancelled) {
            e.setCanceled(true);
        } else if (legacy.getGui() != original && !org.kylebeep.legacyconnector.v1_7_10.client.ScreenGuard.broken(legacy.getGui()) && !(original instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiWorldSelection
                && legacy.getGui() instanceof legacyconnector.v1_12_2.net.minecraft.client.gui.GuiWorldSelection)) { // the modern world list stays
            e.setNewScreen(legacy.getGui() == null ? null : inPlaceOf(e.getNewScreen(), ClientGui1122.host(legacy.getGui())));
        }
    }

    /** 1.12.2: GuiContainer.initGui makes its container the player's open one, and that gets the window id of the screen it stands in for. */
    static Screen inPlaceOf(Screen meant, Screen shown) {
        if (meant instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> window && window.getMenu().containerId != 0
                && !(meant instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen)
                && shown instanceof LegacyContainerScreen1122 own && own.getMenu() instanceof ClientMenu1122 menu
                && !org.kylebeep.legacyconnector.v1_12_2.gui.ModernMenuView1122.shows(menu.legacy(), window.getMenu())) {
            menu.mcc$adopt(window.getMenu().containerId);
        }
        return shown;
    }

    private static boolean screenOpen;

    /** Forge posted GuiOpenEvent(null) when the last screen closed; handlers reset on it what they remembered about the screens. */
    private static void onTickAfterScreens(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
        boolean open = net.minecraft.client.Minecraft.getInstance().screen != null;
        if (screenOpen && !open && wants(GuiOpenEvent.class)) MinecraftForge.EVENT_BUS.post(new GuiOpenEvent(null));
        screenOpen = open;
    }

    /** A legacy screen being displayed: true if a handler cancelled it; {@code replace[0]} is the screen to show instead. */
    static boolean openLegacy(GuiScreen screen, GuiScreen[] replace) {
        replace[0] = screen;
        if (!wants(GuiOpenEvent.class)) return false;
        GuiOpenEvent event = new GuiOpenEvent(screen);
        if (MinecraftForge.EVENT_BUS.post(event)) return true;
        replace[0] = event.getGui();
        return false;
    }

    /** Mod subclasses of stand-in screens shown as the modern screen (see {@code ClientGui1122.adoptedStandIn}), by that screen. */
    private static final Map<Screen, GuiScreen> ADOPTED = new WeakHashMap<>();

    /** The object a mod made of one of the game's screens and opened, by the modern screen shown for it. Held by the mod alone: it leads to the screen. */
    private static final Map<Screen, java.lang.ref.WeakReference<GuiScreen>> TWINS = new WeakHashMap<>();

    static {
        // a mod's screen that names the game's as its parent holds it; in a left world both hold its player
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            Screen open = net.minecraft.client.Minecraft.getInstance().screen;
            synchronized (ADOPTED) {
                ADOPTED.keySet().removeIf(s -> s != open);
            }
            synchronized (TWINS) {
                TWINS.keySet().removeIf(s -> s != open);
            }
        });
    }

    /** {@code modern} is shown for {@code made}: from its init on the object has the state of the screen's view ({@link GuiScreen#mcc$twinOf}). */
    static Screen twin(Screen modern, GuiScreen made) {
        synchronized (TWINS) {
            TWINS.put(modern, new java.lang.ref.WeakReference<>(made));
        }
        return modern;
    }

    private static GuiScreen twinOf(Screen modern) {
        synchronized (TWINS) {
            var held = TWINS.get(modern);
            return held == null ? null : held.get();
        }
    }

    /** The object whose {@code initGui} 1.12.2 ran for this screen: the one a mod made and opened, with the view's size and buttons, or the view. */
    static GuiScreen made(Screen modern, GuiScreen view) {
        GuiScreen twin = twinOf(modern);
        if (twin == null) return view;
        twin.mcc$twinOf(view);
        return twin;
    }

    /**
     * A mod calls {@code setWorldAndResolution} of a screen that stands for the one the game shows, to have it set up anew: the game's screen does that, with
     * its init events. False for any other screen, which sets itself up.
     */
    public static boolean setUpAgain(GuiScreen screen, int width, int height) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc != null && mc.isSameThread() && setUpAgain(screen, mc.screen, width, height);
    }

    static boolean setUpAgain(GuiScreen screen, Screen shown, int width, int height) {
        if (shown == null || !(screen instanceof Modern view && view.mcc$modern() == shown) && twinOf(shown) != screen) return false;
        org.kylebeep.legacyconnector.client.ResizedScreens.again(shown);
        shown.resize(net.minecraft.client.Minecraft.getInstance(), width, height);
        return true;
    }

    static void adopt(Screen modern, GuiScreen legacy) {
        synchronized (ADOPTED) {
            ADOPTED.put(modern, legacy);
        }
    }

    /** The adopted subclass sets itself up at the modern screen's size; the buttons it adds go onto the modern screen, pressed through it. */
    private static void addAdoptedButtons(ScreenEvent.Init.Post e, Screen screen, GuiScreen adopted) {
        try {
            adopted.mcc$initView(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(), screen.width, screen.height);
            adopted.mcc$buttons().clear();
            adopted.initGui();
        } catch (RuntimeException | LinkageError ex) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("{} could not set up its buttons: {}", adopted.getClass().getName(), ex.toString());
            return;
        }
        for (GuiButton b : new ArrayList<>(adopted.mcc$buttons())) e.addListener(new ButtonWidget(adopted, b, true));
    }

    /*
     * What the init events showed of a screen stays with its stand-in (GuiScreen.mcc$gameButtons), never in one place for "the open screen": a screen can
     * open another from its own init and then ends its init last (the world list without worlds opens world creation), and one that is shown
     * again is not set up again, so no event tells (world creation after its game rules).
     */

    /** The screen's own button being pressed. */
    private static Mirror pressed;

    /**
     * Forge posted InitGuiEvent.Pre before the screen set itself up. A screen with a recipe book reads whether the book is open then, so a
     * handler that closes the book (mods replacing its button) must run first: later, the window stands aside for a book that is closed.
     */
    private static void onInitPre(ScreenEvent.Init.Pre e) {
        Screen screen = e.getScreen();
        if (legacyHost(screen) || !(screen instanceof net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener)
                || !wants(GuiScreenEvent.InitGuiEvent.Pre.class)) return;
        GuiScreen view = legacyOf(screen);
        view.setGuiSize(screen.width, screen.height);
        view.mcc$buttons().clear();
        initPre(view);
        view.mcc$preInit = true;
    }

    /** Posts InitGuiEvent.Pre. Forge cleared the button list after it unless it was cancelled, so what a handler of both events adds is there once. */
    private static void initPre(GuiScreen view) {
        if (!post(new GuiScreenEvent.InitGuiEvent.Pre(view, view.mcc$buttons()))) view.mcc$buttons().clear();
    }

    /** A handler of InitGuiEvent.Post opened or closed the recipe book: the screen is laid out again for it before it is drawn. */
    private static void followRecipeBook(Screen screen) {
        if (!(screen instanceof net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener listener)) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || !(mc.player.containerMenu instanceof net.minecraft.world.inventory.RecipeBookMenu<?, ?> menu)) return;
        if (listener.getRecipeBookComponent().isVisible() == mc.player.getRecipeBook().isOpen(menu.getRecipeBookType())) return;
        mc.tell(() -> {
            if (mc.screen == screen) screen.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        });
    }

    /** The effect list beside the inventory starts after the buttons mods put there (1.12.2 drew it on the other side of the window). */
    private static void onEffectPanel(ScreenEvent.RenderInventoryMobEffects e) {
        if (!(e.getScreen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) || legacyHost(screen)) return;
        int left = e.getHorizontalOffset();
        int right = left;
        for (int[] a : org.kylebeep.legacyconnector.client.LegacyWidgets.areas(screen)) {
            if (a[0] >= left - 8 && a[0] < left + 32 && a[1] < screen.getGuiTop() + screen.getYSize() && a[1] + a[3] > screen.getGuiTop()) right = Math.max(right, a[0] + a[2] + 2);
        }
        if (right == left || screen.width - right < 32) return;
        e.setHorizontalOffset(right);
        if (screen.width - right < 120) e.setCompact(true);
    }

    static void onInit(ScreenEvent.Init.Post e) {
        Screen screen = e.getScreen();
        if (legacyHost(screen)) return; // their InitGuiEvents are posted by GuiScreen.setWorldAndResolution
        GuiScreen adopted;
        synchronized (ADOPTED) {
            adopted = ADOPTED.get(screen);
        }
        if (adopted != null) addAdoptedButtons(e, screen, adopted);
        applyWorldTypeSelection(screen);
        // a listener of Pre or Post does not count as one of the base class; a mod that only answers presses needs the buttons in the list as well
        GuiScreen twin = twinOf(screen);
        if (twin == null && !wants(GuiScreenEvent.InitGuiEvent.Pre.class) && !wants(GuiScreenEvent.InitGuiEvent.Post.class)
                && !wants(GuiScreenEvent.ActionPerformedEvent.Pre.class) && !wants(GuiScreenEvent.ActionPerformedEvent.Post.class)
                && (adopted != null || !org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122.Client.anyScreen() || org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122.Client.screen(legacyOf(screen)).isEmpty())) {
            // setWorldAndResolution emptied the list before initGui: what a tick handler added is placed anew for this size
            GuiScreen view = adopted != null ? null : org.kylebeep.legacyconnector.core.client.LegacyScreenView.existing(screen, GuiScreen.class);
            if (view != null) view.mcc$buttons().clear();
            return;
        }
        List<ButtonWidget> widgets = new ArrayList<>();
        Placed placed = placeButtons(screen);
        if (twin != null) twin.mcc$twinOf(placed.view());
        for (GuiButton b : placed.added()) {
            ButtonWidget widget = new ButtonWidget(placed.view(), b);
            widgets.add(widget);
        }
        org.kylebeep.legacyconnector.client.OptionRows.place(screen, widgets, e::addListener);
        org.kylebeep.legacyconnector.client.ResizedScreens.watch(screen, resized -> replaceButtons(resized, widgets));
        followRecipeBook(screen);
        applyWorldTypeSelection(screen); // a handler of the InitGuiEvents may have picked the world type
    }

    /** The world type a legacy mod picked on the create-world screen's view (GuiCreateWorld.selectedIndex) becomes the screen's world preset. */
    private static void applyWorldTypeSelection(Screen screen) {
        if (!(screen instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen)) return;
        GuiScreen view = org.kylebeep.legacyconnector.core.client.LegacyScreenView.existing(screen, GuiScreen.class);
        if (view instanceof ModernScreens1122.CreateWorldView create) create.mcc$applySelection();
    }

    /** Before a frame of a game screen: the buttons a mod put in the list, or took out of it, since the init events (see {@code LegacyWidgets.follow}). */
    private static void followButtons(ScreenEvent.Render.Pre e) {
        follow(e.getScreen());
    }

    static void follow(Screen screen) {
        if (legacyHost(screen)) return;
        GuiScreen view = org.kylebeep.legacyconnector.core.client.LegacyScreenView.existing(screen, GuiScreen.class);
        if (!(view instanceof Modern)) return;
        synchronized (ADOPTED) {
            if (ADOPTED.containsKey(screen)) return; // its buttons are pressed through it (addAdoptedButtons)
        }
        if (view instanceof ModernScreens1122.CreateWorldView create) {
            followTab(create, screen);
            if (!view.mcc$gameButtons.isEmpty()) settle(view, screen);
        }
        org.kylebeep.legacyconnector.client.LegacyWidgets.follow(screen, view, view.mcc$buttons(), o -> {
            if (!(o instanceof GuiButton b)) return null;
            for (Object own : view.mcc$gameButtons) {
                if (own instanceof Mirror m && m.button == b) return null;
            }
            return new ButtonWidget(view, b);
        });
        if (!(view instanceof ModernScreens1122.CreateWorldView)) return;
        // a button its mod hides on the other page is no widget to click or to read there
        for (var child : screen.children()) {
            if (child instanceof ButtonWidget widget && widget.view == view) widget.visible = widget.button.visible;
        }
    }

    private record Placed(GuiScreen view, List<GuiButton> added) {}

    /** Posts the InitGuiEvents for a game screen at its current size: the buttons the handlers added, placed. */
    private static Placed placeButtons(Screen screen) {
        GuiScreen view = legacyOf(screen);
        view.setGuiSize(screen.width, screen.height);
        if (view instanceof Modern m) m.mcc$sync();
        List<GuiButton> buttons = view.mcc$buttons();
        buttons.clear();
        // as in 1.12 the list is empty for Pre (a listener of the base InitGuiEvent gets Pre and Post and would add its buttons twice); the screen's own buttons come after
        if (view.mcc$preInit) view.mcc$preInit = false;
        else initPre(view);
        // a coremod's hooks in initGui itself: before the screen's own buttons, and with them there
        var hooked = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122.Client.screen(view);
        GuiScreen self = hooked.isEmpty() ? view : made(screen, view);
        org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122.Client.start(hooked, self);
        // the screen's own buttons, as GuiButtons, so handlers can find "Mods", place theirs beside it, move or remove vanilla ones
        List<Mirror> mirrors = new ArrayList<>();
        int index = 0;
        for (var child : new ArrayList<>(screen.children())) {
            if (child instanceof net.minecraft.client.gui.components.AbstractButton w && !(w instanceof org.kylebeep.legacyconnector.client.LegacyWidgets.Added)) {
                Integer old = OldButtonIds1122.of(screen, textKey(w.getMessage()));
                Mirror m = new Mirror(w, old != null ? old : mirrorId(w, index));
                index++;
                mirrors.add(m);
                buttons.add(m.button);
            }
        }
        if (view instanceof ModernScreens1122.CreateWorldView create) mirrors = createWorld(create, screen, mirrors, buttons);
        nameButtons(view, mirrors);
        org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122.Client.end(hooked, self);
        post(new GuiScreenEvent.InitGuiEvent.Post(view, buttons));
        List<int[]> taken = new ArrayList<>();
        if (view instanceof ModernScreens1122.CreateWorldView) taken.addAll(CreateWorldButtons.shown(screen.children()));
        for (Mirror m : mirrors) {
            boolean kept = buttons.contains(m.button);
            m.syncBack(kept);
            if (kept && m.button.visible && m.widget != null) taken.add(new int[] {m.button.x, m.button.y, m.button.width, m.button.height});
        }
        view.mcc$gameButtons = mirrors;
        List<GuiButton> added = new ArrayList<>();
        for (GuiButton b : new ArrayList<>(buttons)) {
            if (isMirror(mirrors, b)) continue;
            if (b.visible) {
                // mods placed their buttons for the old layout: one on top of a vanilla button moves to the nearest free spot
                int[] spot = org.kylebeep.legacyconnector.client.ButtonPlacement.freeSpot(new int[] {b.x, b.y, b.width, b.height}, taken, screen.width, screen.height);
                b.x = spot[0];
                b.y = spot[1];
                taken.add(spot);
            }
            added.add(b);
        }
        return new Placed(view, added);
    }

    private static boolean isMirror(List<?> mirrors, GuiButton b) {
        for (Object o : mirrors) if (o instanceof Mirror m && m.button == b) return true;
        return false;
    }

    /**
     * GuiCreateWorld's nine buttons in its order, each standing for today's control where the tab in view has it, then that tab's other controls. A button
     * keeps its object from tab to tab, and with it what a mod did to it.
     */
    private static List<Mirror> createWorld(ModernScreens1122.CreateWorldView view, Screen screen, List<Mirror> tab, List<GuiButton> buttons) {
        for (Object o : view.mcc$gameButtons) if (o instanceof Mirror m && m.enabled != null) m.enabled.giveBack();
        var controls = CreateWorldButtons.controls(screen.children());
        boolean more = CreateWorldButtons.more(controls);
        List<Mirror> out = new ArrayList<>();
        for (int id : CreateWorldButtons.OLD.keySet()) {
            var control = controls.get(id);
            int[] at = control != null ? new int[] {control.getX(), control.getY(), control.getWidth(), control.getHeight()}
                    : CreateWorldButtons.place(id, screen.children(), screen.width, screen.height);
            out.add(new Mirror(control, id, at, CreateWorldButtons.text(id, control, more, legacyconnector.v1_12_2.net.minecraft.client.resources.I18n::format)));
        }
        for (Mirror m : tab) if (!controls.containsValue(m.widget)) out.add(m);
        buttons.clear();
        for (Mirror m : out) buttons.add(m.button);
        view.inMoreWorldOptionsDisplay = more;
        view.mcc$buttons(out.stream().filter(m -> m.button.id < 9).collect(java.util.stream.Collectors.toMap(m -> m.button.id, m -> m.button, (a, b) -> a)));
        return out;
    }

    /**
     * Another tab of the create-world screen is in view: the old screen changed its page by the button between them, and announced that press. The nine
     * buttons stay the same objects and stand for the new tab's controls.
     */
    private static void followTab(ModernScreens1122.CreateWorldView view, Screen screen) {
        boolean same = true;
        int shown = 0;
        for (Object o : view.mcc$gameButtons) {
            if (o instanceof Mirror m && m.enabled != null && view.mcc$buttons().contains(m.button)) m.button.enabled = m.enabled.follow(m.button.enabled);
        }
        for (var child : screen.children()) {
            if (!(child instanceof net.minecraft.client.gui.components.AbstractButton w) || w instanceof org.kylebeep.legacyconnector.client.LegacyWidgets.Added) continue;
            shown++;
            boolean known = false;
            for (Object o : view.mcc$gameButtons) known |= o instanceof Mirror m && m.widget == w;
            same &= known;
        }
        int known = 0;
        for (Object o : view.mcc$gameButtons) if (o instanceof Mirror m && m.widget != null) known++;
        if (view.mcc$gameButtons.isEmpty() || same && shown == known) return;
        var controls = CreateWorldButtons.controls(screen.children());
        boolean more = CreateWorldButtons.more(controls), turned = more != view.inMoreWorldOptionsDisplay;
        List<GuiButton> buttons = view.mcc$buttons();
        GuiButton between = null;
        for (Object o : view.mcc$gameButtons) if (o instanceof Mirror m && m.button.id == CreateWorldButtons.MORE && m.widget == null) between = m.button;
        boolean announced = turned && between != null && !post(new GuiScreenEvent.ActionPerformedEvent.Pre(view, between, buttons));
        List<Mirror> now = new ArrayList<>();
        List<GuiButton> gone = new ArrayList<>();
        for (Object o : view.mcc$gameButtons) {
            if (!(o instanceof Mirror m)) continue;
            if (CreateWorldButtons.OLD.containsKey(m.button.id)) {
                m.standFor(controls.get(m.button.id), screen, more);
                if (turned && m.button.id == 2) m.button.enabled = m.enabled.written(m.enabled.own()); // showMoreWorldOptions wrote this one's only
                now.add(m);
            } else gone.add(m.button);
        }
        buttons.removeAll(gone);
        int index = 0, end = 0;
        for (int i = 0; i < buttons.size(); i++) if (isMirror(now, buttons.get(i))) end = i + 1;
        for (var child : new ArrayList<>(screen.children())) {
            if (!(child instanceof net.minecraft.client.gui.components.AbstractButton w) || w instanceof org.kylebeep.legacyconnector.client.LegacyWidgets.Added) continue;
            index++;
            if (controls.containsValue(w)) continue;
            Mirror m = new Mirror(w, 1000 + index);
            now.add(m);
            buttons.add(end++, m.button);
        }
        view.mcc$gameButtons = now;
        view.inMoreWorldOptionsDisplay = more;
        if (announced) post(new GuiScreenEvent.ActionPerformedEvent.Post(view, between, buttons));
        for (Mirror m : now) m.syncBack(buttons.contains(m.button));
        settle(view, screen);
    }

    /** The added buttons off everything the create-world screen shows now: a mod places them by its old buttons again at each press. */
    private static void settle(GuiScreen view, Screen screen) {
        List<int[]> taken = CreateWorldButtons.shown(screen.children());
        for (GuiButton b : view.mcc$buttons()) {
            if (isMirror(view.mcc$gameButtons, b) || !b.visible) continue;
            int[] spot = org.kylebeep.legacyconnector.client.ButtonPlacement.freeSpot(new int[] {b.x, b.y, b.width, b.height}, taken, screen.width, screen.height);
            b.x = spot[0];
            b.y = spot[1];
            taken.add(spot);
        }
    }

    /** The fields in which 1.12.2's screens kept buttons of their own, for handlers that read them instead of searching the list. */
    private static void nameButtons(GuiScreen view, List<Mirror> mirrors) {
        if (view instanceof ModernScreens1122.ShareToLanView lan) {
            lan.mcc$settingButtons(mirrorOf(mirrors, "selectWorld.gameMode"), mirrorOf(mirrors, "selectWorld.allowCommands.new"));
        } else if (view instanceof ModernScreens1122.MainMenuView title) {
            title.mcc$modButton(mirrorOf(mirrors, "fml.menu.mods"));
        }
    }

    /** The mirror of the button with this text, or of the setting button with this name ("name: value"). */
    private static GuiButton mirrorOf(List<Mirror> mirrors, String key) {
        for (Mirror m : mirrors) {
            if (textKey(m.widget.getMessage()).equals(key)) return m.button;
        }
        return null;
    }

    static String textKey(Component text) {
        if (!(text.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t)) return "";
        boolean setting = t.getKey().equals("options.generic_value") && t.getArgs().length > 0 && t.getArgs()[0] instanceof Component;
        return setting ? textKey((Component) t.getArgs()[0]) : t.getKey();
    }

    /** The screen was resized without a new init: the handlers place their buttons again, and the widgets take over the new ones. */
    private static void replaceButtons(Screen screen, List<ButtonWidget> widgets) {
        List<GuiButton> fresh = new ArrayList<>(placeButtons(screen).added());
        for (ButtonWidget widget : widgets) {
            GuiButton match = null;
            for (GuiButton b : fresh) {
                if (b.getClass() == widget.button.getClass() && b.id == widget.button.id) {
                    match = b;
                    break;
                }
            }
            if (match == null) {
                widget.button.visible = false;
                continue;
            }
            fresh.remove(match);
            widget.button = match;
            widget.setPosition(match.x, match.y);
        }
    }

    /** 1.12.2's button ids for the title and pause screens' buttons that mods look for; others are numbered from 1000. */
    private static int mirrorId(net.minecraft.client.gui.components.AbstractButton w, int index) {
        if (recipeBookButton(w)) return 10;
        if (w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
            switch (t.getKey()) {
                case "menu.singleplayer" -> {
                    return 1;
                }
                case "menu.multiplayer" -> {
                    return 2;
                }
                case "menu.online" -> {
                    return 14;
                }
                case "menu.options" -> {
                    return 0;
                }
                case "menu.quit" -> {
                    return 4;
                }
                case "menu.returnToMenu", "menu.disconnect" -> {
                    return 1;
                }
                case "menu.returnToGame" -> {
                    return 4;
                }
                case "gui.advancements" -> {
                    return 5;
                }
                case "gui.stats" -> {
                    return 6;
                }
                case "menu.shareToLan" -> {
                    return 7;
                }
                default -> { }
            }
        }
        return 1000 + index;
    }

    private static boolean recipeBookButton(net.minecraft.client.gui.components.AbstractButton w) {
        return w instanceof net.minecraft.client.gui.components.ImageButton && Fields1122.get(net.minecraft.client.gui.components.ImageButton.class, w, "sprites")
                == net.minecraft.client.gui.screens.recipebook.RecipeBookComponent.RECIPE_BUTTON_SPRITES;
    }

    /** One of the screen's own buttons, as a GuiButton the handlers can read, move, rename, hide or remove. */
    private static final class Mirror {
        /** A GuiButtonImage for the recipe book's button, as in 1.12.2 (mods look for that class and id 10). */
        private final GuiButton button;
        /** Null: an old button today's screen has no control for (on the tab in view). */
        private net.minecraft.client.gui.components.AbstractButton widget;
        private int x0;
        private int y0;
        private String text0;
        /** Only for the create-world screen's nine. */
        private CreateWorldButtons.Enabled enabled;

        /** One of the create-world screen's nine. */
        Mirror(net.minecraft.client.gui.components.AbstractButton widget, int id, int[] at, String text) {
            this.button = new GuiButton(id, at[0], at[1], at[2], at[3], text);
            this.widget = widget;
            this.x0 = button.x;
            this.y0 = button.y;
            this.text0 = button.displayString;
            enabled = new CreateWorldButtons.Enabled(widget);
            button.enabled = widget == null || widget.active;
            button.visible = widget != null ? widget.visible : id == CreateWorldButtons.MORE;
        }

        /** Another tab: what a mod changed stays, all else is the control's. */
        void standFor(net.minecraft.client.gui.components.AbstractButton control, Screen screen, boolean more) {
            boolean moved = button.x != x0 || button.y != y0, named = button.displayString != null && !button.displayString.equals(text0);
            widget = control;
            int[] at = control != null ? new int[] {control.getX(), control.getY(), control.getWidth(), control.getHeight()}
                    : CreateWorldButtons.place(button.id, screen.children(), screen.width, screen.height);
            x0 = at[0];
            y0 = at[1];
            text0 = CreateWorldButtons.text(button.id, control, more, legacyconnector.v1_12_2.net.minecraft.client.resources.I18n::format);
            if (!moved) {
                button.x = x0;
                button.y = y0;
            }
            if (!named) button.displayString = text0;
            button.width = at[2];
            button.height = at[3];
            button.enabled = enabled.standFor(control, button.enabled);
            button.visible = control != null ? control.visible : button.id == CreateWorldButtons.MORE;
        }

        Mirror(net.minecraft.client.gui.components.AbstractButton widget, int id) {
            this.button = recipeBookButton(widget)
                    ? new legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButtonImage(id, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), 178, 0, 19,
                            new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/gui/container/inventory.png"))
                    : new GuiButton(id, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(), widget.getMessage().getString());
            this.widget = widget;
            this.x0 = button.x;
            this.y0 = button.y;
            this.text0 = button.displayString;
            button.enabled = widget.active;
            button.visible = widget.visible;
        }

        /** Where the screen has the button now (the recipe book's moves with the window). */
        void readPosition() {
            if (widget == null) return;
            button.x = widget.getX();
            button.y = widget.getY();
        }

        void syncBack(boolean kept) {
            if (widget == null) return;
            if (!kept) {
                widget.visible = false;
                if (enabled != null) enabled.removed();
                else widget.active = false;
                return;
            }
            GuiButton b = button;
            if (b.x != x0 || b.y != y0) widget.setPosition(b.x, b.y);
            if (b.width != widget.getWidth()) widget.setWidth(b.width);
            if (b.height != widget.getHeight()) widget.setHeight(b.height);
            widget.visible = b.visible;
            if (enabled != null) b.enabled = enabled.follow(b.enabled);
            else widget.active = b.enabled;
            if (b.displayString != null && !b.displayString.equals(text0)) widget.setMessage(Component.literal(b.displayString));
        }
    }

    private static void onRenderPre(ScreenEvent.Render.Pre e) {
        if (legacyHost(e.getScreen()) || !wants(GuiScreenEvent.DrawScreenEvent.Pre.class)) return;
        RenderContext.beginGui(e.getGuiGraphics());
        try {
            if (post(new GuiScreenEvent.DrawScreenEvent.Pre(legacyOf(e.getScreen()), e.getMouseX(), e.getMouseY(), e.getPartialTick()))) e.setCanceled(true);
        } finally {
            RenderContext.end();
        }
    }

    /** The screen's last event, then the end of the render tick: runGameLoop called that after updateCameraAndRender had drawn the screen. */
    private static void onRenderPost(ScreenEvent.Render.Post e) {
        boolean last = e.getScreen() == net.minecraft.client.Minecraft.getInstance().screen; // a handler of the event may open another one
        if (!legacyHost(e.getScreen()) && wants(GuiScreenEvent.DrawScreenEvent.Post.class)) {
            RenderContext.beginGui(e.getGuiGraphics());
            try {
                post(new GuiScreenEvent.DrawScreenEvent.Post(legacyOf(e.getScreen()), e.getMouseX(), e.getMouseY(), e.getPartialTick()));
            } finally {
                RenderContext.end();
            }
        }
        if (last) {
            RenderContext.beginGui(e.getGuiGraphics());
            try {
                org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122.renderTickEnd(e.getPartialTick());
            } finally {
                RenderContext.end();
            }
        }
    }

    private static void onBackground(ScreenEvent.BackgroundRendered e) {
        backgroundDrawn(e.getScreen(), e.getGuiGraphics());
    }

    /**
     * Forge 1.12 posted this from GuiScreen.drawWorldBackground, for the inventory and every other container too; for those it comes from
     * {@code ContainerBackgrounds}. Item lists drawn beside screens (JEI 4) work out on it which part of the window the screen in front of
     * them needs: without it the creative inventory kept the gap left for the screen shown before.
     */
    private static void backgroundDrawn(Screen screen, net.minecraft.client.gui.GuiGraphics graphics) {
        if (legacyHost(screen) || !wants(GuiScreenEvent.BackgroundDrawnEvent.class)) return;
        RenderContext.beginGui(graphics);
        try {
            post(new GuiScreenEvent.BackgroundDrawnEvent(legacyOf(screen)));
        } finally {
            RenderContext.end();
        }
    }

    /** Draw-screen events around a hosted legacy screen's drawing; returns false when a handler cancelled the drawing. */
    static boolean drawPre(GuiScreen legacy, int mouseX, int mouseY, float partialTicks) {
        return !post(new GuiScreenEvent.DrawScreenEvent.Pre(legacy, mouseX, mouseY, partialTicks));
    }

    static void drawPost(GuiScreen legacy, int mouseX, int mouseY, float partialTicks) {
        post(new GuiScreenEvent.DrawScreenEvent.Post(legacy, mouseX, mouseY, partialTicks));
    }

    /** A modern screen as a GuiScreen: its size, the buttons mods add to it. */
    public static final class View extends GuiScreen implements Modern {
        private final Screen modern;

        View(Screen modern) {
            this.modern = modern;
            mcc$initView(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(), modern.width, modern.height);
        }

        @Override
        public Screen mcc$modern() {
            return modern;
        }

        @Override
        public void mcc$sync() {
            Screen s = modern;
            if (s != null) setGuiSize(s.width, s.height);
        }

        @Override
        public boolean doesGuiPauseGame() {
            Screen s = modern;
            return s != null && s.isPauseScreen();
        }
    }

    /**
     * A legacy button added to a modern screen: drawn by the legacy code, its press announced as ActionPerformedEvent.
     * A {@link net.minecraft.client.gui.components.Button}, as a mod for this version would add: a modern screen may take whatever it draws for one
     * (JourneyMap's map, #817).
     */
    private static final class ButtonWidget extends net.minecraft.client.gui.components.Button implements org.kylebeep.legacyconnector.client.LegacyWidgets.Added {
        private final GuiScreen view;
        private GuiButton button;
        /** A button of an adopted subclass: pressed through its own actionPerformed, as the screen it came from did. */
        private final boolean own;

        @Override
        public boolean mcc$shown() {
            return visible && button != null && button.visible;
        }

        @Override
        public Object mcc$button() {
            return button;
        }

        @Override
        public Object mcc$view() {
            return view;
        }

        private boolean inRow;

        @Override
        public void mcc$inRow() {
            inRow = true;
        }

        ButtonWidget(GuiScreen view, GuiButton button) {
            this(view, button, false);
        }

        ButtonWidget(GuiScreen view, GuiButton button, boolean own) {
            super(button.x, button.y, button.width, button.height, Component.literal(button.displayString == null ? "" : button.displayString), b -> {}, DEFAULT_NARRATION);
            this.view = view;
            this.button = button;
            this.own = own;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (inRow) {
                button.x = getX();
                button.y = getY();
            }
            setX(button.x);
            setY(button.y);
            setWidth(button.width);
            setHeight(button.height);
            // the widget itself stays visible: an AbstractWidget that is not never renders again, so a button the mod shows later (a tab
            // column hidden until its creative tab is picked) stayed hidden for good
            if (!button.visible) return;
            RenderContext.beginGui(graphics);
            try {
                button.drawButton(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(), mouseX, mouseY, partialTick);
            } catch (RuntimeException | LinkageError e) {
                button.visible = false;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy button {} failed to draw: {}", button.getClass().getName(), e.toString());
            } finally {
                RenderContext.end();
            }
        }

        @Override
        public boolean isMouseOver(double mouseX, double mouseY) {
            return button.visible && super.isMouseOver(mouseX, mouseY);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
            if (mouseButton != 0 || !button.mousePressed(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(), (int) mouseX, (int) mouseY)) return false;
            onPress();
            return true;
        }

        /** 1.12.2 had no keyboard focus on buttons. */
        @Override
        public boolean keyPressed(int key, int scanCode, int modifiers) {
            return false;
        }

        @Override
        public void onPress() {
            if (own) {
                button.playPressSound(legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler.mcc$INSTANCE);
                try {
                    view.mcc$actionPerformed(button);
                } catch (RuntimeException | LinkageError ex) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("{} failed to handle its button: {}", view.getClass().getName(), ex.toString());
                }
                return;
            }
            var pre = new GuiScreenEvent.ActionPerformedEvent.Pre(view, button, view.mcc$buttons());
            var screen = net.minecraft.client.Minecraft.getInstance().screen;
            if (post(pre)) return;
            pre.getButton().playPressSound(legacyconnector.v1_12_2.net.minecraft.client.audio.SoundHandler.mcc$INSTANCE);
            // Forge posted Post only while the screen was still open (a handler that opened another screen in Pre would reopen it)
            if (net.minecraft.client.Minecraft.getInstance().screen == screen) post(new GuiScreenEvent.ActionPerformedEvent.Post(view, pre.getButton(), view.mcc$buttons()));
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            button.mouseReleased((int) mouseX, (int) mouseY);
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
