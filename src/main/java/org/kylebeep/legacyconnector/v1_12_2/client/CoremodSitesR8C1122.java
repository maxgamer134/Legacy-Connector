package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyKeys;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * Client places of Minecraft 1.12.2's code where coremods put hooks, replayed at the 1.21 place (round 8, part C): the global key press
 * ({@code Minecraft.dispatchKeypresses}, 1.21's {@code KeyboardHandler.keyPress}, and the shim's own method) and the world selection screen's
 * drawing ({@code GuiWorldSelection.drawScreen}, 1.21's {@code SelectWorldScreen.render}). Called by the mixins named {@code *Hook1122r8CMixin}
 * and the shim; every place is a no-op unless the loader listed a hook for its key. Nothing here knows a mod.
 */
public final class CoremodSitesR8C1122 {
    private CoremodSitesR8C1122() {}

    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("LegacyConnector/CoremodSites");
    private static final String MC = "net/minecraft/client/";

    /** Registers the places (called from the common class's {@code touch} on the client). */
    public static void touch() {
        DISPATCH_KEYS.listed();
    }

    // ---- global key press

    /**
     * Minecraft.dispatchKeypresses, after the fullscreen and screenshot keys (a key press that is neither, before the narrator key): the hook
     * reads the key from the LWJGL 2 keyboard event. No values. 1.21 handles these keys in {@code KeyboardHandler.keyPress}; the hook runs there
     * first thing, with the key as the legacy keyboard event. A hook that toggles the narrator itself takes the narrator key over for that press
     * (the game's own toggle is left out, as the 1.12 patch that comes with such a hook moved vanilla's narrator key away).
     */
    public static final Site DISPATCH_KEYS = CoremodSites.site("global key press (after the fullscreen and screenshot keys)", new Class<?>[0],
            MC + "Minecraft.func_152348_aa()V#after:goto").returns(void.class);

    /** How deep the game is in {@code KeyboardHandler.keyPress} (its fullscreen, screenshot and narrator keys run there). */
    private static int keyPressDepth;
    /** Whether a hook toggled the narrator during the key press being handled. */
    private static boolean narratorTaken;

    /**
     * {@code KeyboardHandler.keyPress}, first thing: runs the hooks for a press of a key the game does not take as fullscreen or screenshot key.
     * Returns the outer press's narrator state for {@link #keyPressEnd}.
     */
    public static boolean keyPressStart(long window, int key, int scancode, int action) {
        boolean outer = narratorTaken;
        keyPressDepth++;
        narratorTaken = false;
        if (!DISPATCH_KEYS.listed()) return outer;
        try {
            if (!DISPATCH_KEYS.active() || action != org.lwjgl.glfw.GLFW.GLFW_PRESS) return outer;
            Minecraft mc = Minecraft.getInstance();
            if (window != mc.getWindow().getWindow() || keyBindingJustSet(mc)) return outer;
            if (mc.options.keyFullscreen.matches(key, scancode) || mc.options.keyScreenshot.matches(key, scancode)) return outer;
            int legacy = LegacyKeys.toLegacy(key);
            if (legacy == 0) return outer;
            narratorTaken = fireAsKeyEvent(mc, legacy);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Global key press hook failed", e);
        }
        return outer;
    }

    public static void keyPressEnd(boolean outer) {
        keyPressDepth--;
        narratorTaken = outer;
    }

    /** Whether the game's own narrator key is left out for the key press being handled (a hook toggled the narrator). */
    public static boolean narratorTaken() {
        return narratorTaken;
    }

    /** The controls screen ignores keys for 20 ms after a key binding was chosen (1.12's GuiControls check). */
    private static boolean keyBindingJustSet(Minecraft mc) {
        return mc.screen instanceof KeyBindsScreen s && s.lastKeySelection > Util.getMillis() - 20L;
    }

    /** Fires the hooks with the key as the LWJGL 2 keyboard event (a press); true when they changed the narrator setting. */
    private static boolean fireAsKeyEvent(Minecraft mc, int legacyKey) {
        boolean outer = InputEvent1122.keyDispatching;
        int ok = InputEvent1122.eventKey;
        char oc = InputEvent1122.eventCharacter;
        boolean os = InputEvent1122.eventKeyState;
        InputEvent1122.keyDispatching = true;
        InputEvent1122.eventKey = legacyKey;
        InputEvent1122.eventCharacter = '\0';
        InputEvent1122.eventKeyState = true;
        try {
            return fireWatchingNarrator(mc);
        } finally {
            InputEvent1122.keyDispatching = outer;
            InputEvent1122.eventKey = ok;
            InputEvent1122.eventCharacter = oc;
            InputEvent1122.eventKeyState = os;
        }
    }

    private static boolean fireWatchingNarrator(Minecraft mc) {
        NarratorStatus before = mc.options.narrator().get();
        DISPATCH_KEYS.fire();
        return mc.options.narrator().get() != before;
    }

    /**
     * The shim's {@code Minecraft.dispatchKeypresses} (a mod calls it for the keyboard event it handles): 1.12's global keys for that event.
     * While the game handles the key itself ({@code KeyboardHandler.keyPress}) its fullscreen, screenshot and narrator keys have already run and
     * only the hooks run here; otherwise the fullscreen key toggles fullscreen, the screenshot key takes a screenshot, any other key runs the
     * hooks and Ctrl+B toggles the narrator (unless a hook did).
     */
    public static void dispatchKeypresses() {
        try {
            int key = legacyconnector.v1_12_2.org.lwjgl.input.Keyboard.getEventKey() == 0
                    ? legacyconnector.v1_12_2.org.lwjgl.input.Keyboard.getEventCharacter() + 256
                    : legacyconnector.v1_12_2.org.lwjgl.input.Keyboard.getEventKey();
            if (key == 0 || legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.isRepeatEvent()
                    || !legacyconnector.v1_12_2.org.lwjgl.input.Keyboard.getEventKeyState()) return;
            Minecraft mc = Minecraft.getInstance();
            if (keyBindingJustSet(mc)) return;
            boolean handled = keyPressDepth > 0;
            if (key == legacyKeyOf(mc.options.keyFullscreen)) {
                if (!handled) Minecraft1122.toggleFullscreen();
                return;
            }
            if (key == legacyKeyOf(mc.options.keyScreenshot)) {
                if (!handled) Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(), message -> mc.execute(() -> mc.gui.getChat().addMessage(message)));
                return;
            }
            boolean narratorChanged = DISPATCH_KEYS.listed() && DISPATCH_KEYS.active() && fireWatchingNarrator(mc);
            if (handled || narratorChanged || key != 48 || !Screen.hasControlDown()) return;
            boolean typing = mc.screen != null && mc.screen.getFocused() instanceof EditBox box && box.canConsumeInput();
            if (typing || !mc.getNarrator().isActive() || !mc.options.narratorHotkey().get()) return;
            boolean wasOff = mc.options.narrator().get() == NarratorStatus.OFF;
            mc.options.narrator().set(NarratorStatus.byId(mc.options.narrator().get().getId() + 1));
            mc.options.save();
            if (mc.screen != null) mc.screen.updateNarratorStatus(wasOff);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Global keys of a legacy key event failed", e);
        }
    }

    /** The LWJGL 2 code of a key binding's key, or MIN_VALUE when it is bound to no keyboard key. */
    private static int legacyKeyOf(KeyMapping mapping) {
        InputConstants.Key k = mapping.getKey();
        return k.getType() == InputConstants.Type.KEYSYM ? LegacyKeys.toLegacy(k.getValue()) : Integer.MIN_VALUE;
    }

    // ---- world selection screen

    /**
     * GuiWorldSelection.drawScreen, after the screen's own drawing (its super call): the hook answers an object of its mod, which the patch then
     * drew with the screen's width, height and font: its one public method taking {@code (int, int, FontRenderer)} is called. No values.
     */
    public static final Site WORLD_LIST_DRAWN = CoremodSites.site("world selection screen drawn", new Class<?>[0],
            MC + "gui/GuiWorldSelection.func_73863_a(IIF)V#after:invokespecial net/minecraft/client/gui/GuiScreen.func_73863_a(IIF)V").returns(Object.class);

    /** The public instance method {@code void m(int, int, FontRenderer)} of a class, when it has exactly one. */
    private static final ClassValue<Optional<Method>> DRAW_WITH_FONT = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            Method found = null;
            for (Method m : type.getMethods()) {
                if (Modifier.isStatic(m.getModifiers()) || m.getReturnType() != void.class) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 3 || p[0] != int.class || p[1] != int.class || p[2] != legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer.class) continue;
                if (found != null) return Optional.empty();
                found = m;
            }
            if (found != null) {
                try {
                    found.setAccessible(true);
                } catch (RuntimeException e) {
                    return Optional.empty();
                }
            }
            return Optional.ofNullable(found);
        }
    };

    private static int worldListFailures;

    /** {@link #WORLD_LIST_DRAWN}, after {@code Screen.render} of the world selection screen. */
    public static void worldListDrawn(GuiGraphics graphics, int width, int height) {
        if (!WORLD_LIST_DRAWN.active()) return;
        RenderContext.beginGui(graphics);
        try {
            Object[] a = WORLD_LIST_DRAWN.answer();
            Object target = a == null ? null : a[0];
            if (target == null) return;
            Optional<Method> draw = DRAW_WITH_FONT.get(target.getClass());
            if (draw.isPresent()) draw.get().invoke(target, width, height, legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer.mcc$INSTANCE);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            RenderContext.failed();
            if (worldListFailures++ < 3) LOG.warn("World selection screen hook failed", e);
        } finally {
            RenderContext.end();
        }
    }
}
