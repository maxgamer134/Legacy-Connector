package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.junit.jupiter.api.Test;

/**
 * 1.16-1.19.2 {@code changeFocus(forward)} of a container (gone in 1.19.3): the old default body moves the focus to the next child that takes it, and asks a
 * listener's own override (a mod widget's focus rule) rather than a fixed rule. A mod screen focusing its search field used it.
 */
class ChangeFocus1192Test {
    /** A mod listener with its own 1.16 focus rule: takes the focus once, gives it up on the next call. */
    static final class ModField implements GuiEventListener {
        private boolean focused;
        int asked;

        public boolean changeFocus(boolean forward) {
            asked++;
            focused = !focused;
            return focused;
        }

        @Override public void setFocused(boolean focused) { this.focused = focused; }
        @Override public boolean isFocused() { return focused; }
    }

    /** A mod listener that never takes the focus. */
    static final class ModLabel implements GuiEventListener {
        int asked;

        public boolean changeFocus(boolean forward) {
            asked++;
            return false;
        }

        @Override public void setFocused(boolean focused) {}
        @Override public boolean isFocused() { return false; }
    }

    static final class Container extends AbstractContainerEventHandler {
        final List<GuiEventListener> children;

        Container(GuiEventListener... children) {
            this.children = List.of(children);
        }

        @Override public List<? extends GuiEventListener> children() { return children; }
    }

    @Test
    void forwardSkipsChildrenThatRefuseAndFocusesTheFirstThatTakesIt() {
        ModLabel label = new ModLabel();
        ModField field = new ModField();
        Container screen = new Container(label, field);
        assertTrue(Gui1192.changeFocus(screen, true));
        assertSame(field, screen.getFocused());
        assertTrue(label.asked == 1 && field.asked == 1, "each child asked once, through its own override");
    }

    @Test
    void theFocusedChildGivingUpMovesOnAndNoTakerClearsTheFocus() {
        ModField field = new ModField();
        Container screen = new Container(new ModLabel(), field);
        Gui1192.changeFocus(screen, true);
        // the field gives the focus up on the next call; nothing after it takes it: no child is focused, as 1.16 left it
        assertFalse(Gui1192.changeFocus(screen, true));
        assertNull(screen.getFocused());
    }

    @Test
    void aPlainCallOnAContainerUsesItsOwnOverrideFirst() {
        ModField own = new ModField();
        assertTrue(Gui1192.listenerChangeFocus(own, true));
        assertTrue(own.asked == 1);
        assertFalse(Gui1192.noChangeFocus(own, true));
    }

    /** A field that checks its input when it loses the focus (1.19.2's {@code EditBox.setFocus} overridden). */
    static final class CheckedField implements GuiEventListener {
        public void setFocus(boolean focused) {}

        @Override public void setFocused(boolean focused) { setFocus(focused); }
        @Override public boolean isFocused() { return true; }
    }

    /** Only such a field, and only when it is the one that gets the focus again, is not told that it lost it. */
    @Test
    void aFieldThatKeepsTheFocusIsNotToldItLostIt() {
        CheckedField field = new CheckedField();
        assertTrue(Focus1192.keepsFocus(field, field));
        assertFalse(Focus1192.keepsFocus(field, new CheckedField()));
        assertFalse(Focus1192.keepsFocus(field, null));
        assertFalse(Focus1192.keepsFocus(null, null));
        ModLabel label = new ModLabel();
        assertFalse(Focus1192.keepsFocus(label, label));
    }
}
