package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.List;
import java.util.ListIterator;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;

/**
 * Keyboard focus of Minecraft 1.16-1.19.2 widgets (forward stage C, {@code forward/1.19.2/mc-calls.tsv}); 1.19.4 moved tab navigation into the screen
 * ({@code ComponentPath}, {@code FocusNavigationEvent}) and dropped these members:
 * <ul>
 *   <li>{@code GuiEventListener.changeFocus(forward)}: moved the focus one step and answered whether the listener kept it. A plain listener (a list
 *       entry) refused it; a widget toggled it ({@link Gui1192#changeFocus}); a container passed it to its focused child, then to the next child that
 *       took it, and cleared it when none did. A mod class's own {@code changeFocus} answers for itself, also when the call is made on the interface.</li>
 *   <li>{@code AbstractWidget.onFocusedChanged(focused)}: the hook {@code changeFocus} called; empty, and the edit box restarted its cursor blink. A mod
 *   widget's own one is asked when the keyboard moves the focus ({@link #focusMoved}) and when a mod calls {@code changeFocus}.</li>
 * </ul>
 */
public final class Focus1192 {
    private Focus1192() {}

    public static boolean changeFocus(GuiEventListener listener, boolean forward) {
        if (listener == null) return false;
        MethodHandle own = OWN_CHANGE_FOCUS.get(listener.getClass());
        if (own != null) {
            try {
                return (boolean) own.invoke(listener, forward);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        }
        return superChangeFocus(listener, forward);
    }

    /** {@code super.changeFocus(forward)} reaching a vanilla class: its own answer, never the calling mod class's override again. */
    public static boolean superChangeFocus(GuiEventListener listener, boolean forward) {
        if (listener instanceof AbstractWidget widget) return Gui1192.changeFocus(widget, forward);
        if (listener instanceof ContainerEventHandler container) return containerChangeFocus(container, forward);
        return false;
    }

    /** 1.16-1.19.2's {@code ContainerEventHandler.changeFocus}. */
    static boolean containerChangeFocus(ContainerEventHandler container, boolean forward) {
        GuiEventListener focused = container.getFocused();
        boolean hadFocus = focused != null;
        if (hadFocus && changeFocus(focused, forward)) return true;
        List<? extends GuiEventListener> children = container.children();
        int at = children.indexOf(focused);
        int start = hadFocus && at >= 0 ? at + (forward ? 1 : 0) : forward ? 0 : children.size();
        ListIterator<? extends GuiEventListener> it = children.listIterator(start);
        while (forward ? it.hasNext() : it.hasPrevious()) {
            GuiEventListener next = forward ? it.next() : it.previous();
            if (changeFocus(next, forward)) {
                container.setFocused(next);
                return true;
            }
        }
        container.setFocused(null);
        return false;
    }

    /** Per class: a mod widget's own {@code onFocusedChanged(boolean)}. */
    private static final ClassValue<java.util.Optional<MethodHandle>> OWN_FOCUSED_CHANGED = new ClassValue<>() {
        @Override
        protected java.util.Optional<MethodHandle> computeValue(Class<?> type) {
            var own = org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.nearest(type,
                    org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201::belowTheGame, "onFocusedChanged", void.class, boolean.class);
            return own == null ? java.util.Optional.empty() : java.util.Optional.of(own.handle());
        }
    };

    /** The keyboard gave a listener the focus or took it: 1.19.2 told a widget that is active and visible ({@code AbstractWidget.changeFocus}). */
    public static void focusMoved(GuiEventListener listener, boolean focused) {
        if (listener instanceof AbstractWidget widget && widget.active && widget.visible && widget.isFocused() == focused) tellFocused(widget, focused);
    }

    /** Per class: a mod text field's own {@code setFocus(boolean)}, which the field's {@code setFocused} reaches (forward/1.19.2/mc-bridges.tsv). */
    private static final ClassValue<Boolean> OWN_SET_FOCUS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.nearest(type,
                    org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201::belowTheGame, "setFocus", void.class, boolean.class) != null;
        }
    };

    /**
     * Whether a screen that gives the focus to {@code next} leaves out telling {@code before} it lost it. 1.21.1 tells a field that keeps the focus (a click
     * into the field one is typing in) "lost" and then "got"; up to 1.19.2 the click said {@code setFocus(true)} alone, and fields that check their input
     * when they lose the focus would check a half typed one.
     */
    public static boolean keepsFocus(GuiEventListener before, GuiEventListener next) {
        return before != null && before == next && keepsFocus(before.getClass());
    }

    static boolean keepsFocus(Class<?> field) {
        return OWN_SET_FOCUS.get(field);
    }

    /** {@code this.onFocusedChanged(focused)}; the game's own did nothing the 1.21.1 widget does not do itself. */
    static void tellFocused(Object widget, boolean focused) {
        MethodHandle own = OWN_FOCUSED_CHANGED.get(widget.getClass()).orElse(null);
        if (own == null) return;
        try {
            own.invoke(widget, focused);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** {@code super.onFocusedChanged(focused)} / a call on a vanilla widget: the widget's hook did nothing. */
    public static void onFocusedChanged(AbstractWidget widget, boolean focused) {}

    /** {@code EditBox.onFocusedChanged(focused)}: gaining the focus restarted the cursor blink, which 1.21.1's {@code setFocused(true)} does. */
    public static void onFocusedChanged(EditBox box, boolean focused) {
        if (focused && box.isFocused()) box.setFocused(true);
    }

    /** {@code AbstractWidget.getYImage(hovered)}: the button texture row, 0 inactive, 2 hovered, 1 otherwise. */
    public static int getYImage(AbstractWidget widget, boolean hovered) {
        var own = OWN_Y_IMAGE.get(widget.getClass());
        return own.isEmpty() ? yImageBody(widget, hovered) : (int) org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(own.get(), widget, hovered);
    }

    /** Per class: the {@code getYImage(boolean)} a mod's widget class declares (a status light with one look), or empty; a call through a class above it asks that. */
    private static final ClassValue<java.util.Optional<MethodHandle>> OWN_Y_IMAGE = new ClassValue<>() {
        @Override
        protected java.util.Optional<MethodHandle> computeValue(Class<?> type) {
            var own = org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.nearest(type,
                    org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201::belowTheGame, "getYImage", int.class, boolean.class);
            return own == null ? java.util.Optional.empty() : java.util.Optional.of(own.handle());
        }
    };

    /** Whether a class is a mod's of 1.13.2 to 1.19.2, before focus paths: a click did not focus a widget. A test sets another rule. */
    static java.util.function.Predicate<Class<?>> beforeFocusPaths = type -> beforeFocusPaths(org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(type));

    static boolean beforeFocusPaths(String version) {
        return version.matches("1\\.(1[3-8](\\..*)?|19(\\.[012])?)");
    }

    /**
     * Whether a container that makes {@code next} its focused child leaves the widget's own focused flag alone. Up to 1.19.2 that only noted the child (a click
     * on a button did not leave it highlighted); the flag was set by {@code changeFocus}, and by the text field itself when it was clicked. 1.21.1 sets
     * it here, for the keyboard too, where the focus path then sets it again ({@code ComponentPath.Leaf}). For screens and widgets of such mods.
     */
    public static boolean focusWithoutFlag(ContainerEventHandler container, GuiEventListener next) {
        if (!(next instanceof AbstractWidget) || next instanceof EditBox || next instanceof net.minecraft.client.gui.components.MultiLineEditBox
                || next instanceof ContainerEventHandler) return false;
        return beforeFocusPaths.test(container.getClass()) || beforeFocusPaths.test(next.getClass());
    }

    /**
     * The row of the button texture a mod's own {@code getYImage} asks for when the game draws the button: 0 inactive, 1 plain, 2 highlighted; -1 when the
     * widget has none of its own (or asks for a row the game's buttons never had).
     */
    public static int ownButtonRow(AbstractWidget widget, boolean hovered) {
        if (OWN_Y_IMAGE.get(widget.getClass()).isEmpty() || !beforeFocusPaths.test(widget.getClass())) return -1;
        int row = getYImage(widget, hovered);
        return row < 0 || row > 2 ? -1 : row;
    }

    /** {@code super.getYImage(hovered)}. */
    public static int yImageBody(AbstractWidget widget, boolean hovered) {
        if (!widget.active) return 0;
        return hovered ? 2 : 1;
    }

    /** Per class: the {@code changeFocus(boolean)} a mod class declares (it keeps its 1.19.2 signature), unbound, or null. */
    private static final ClassValue<MethodHandle> OWN_CHANGE_FOCUS = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                if (c.getName().startsWith("net.minecraft.")) return null;
                try {
                    Method m = c.getDeclaredMethod("changeFocus", boolean.class);
                    if (m.getReturnType() != boolean.class) continue;
                    Focus1192.class.getModule().addReads(c.getModule());
                    return MethodHandles.privateLookupIn(c, MethodHandles.lookup()).unreflect(m)
                            .asType(MethodType.methodType(boolean.class, Object.class, boolean.class));
                } catch (NoSuchMethodException e) {
                    // look further up
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return null;
                }
            }
            return null;
        }
    };
}
