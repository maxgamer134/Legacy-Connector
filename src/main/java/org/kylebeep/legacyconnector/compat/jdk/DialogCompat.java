package org.kylebeep.legacyconnector.compat.jdk;

import java.awt.Component;
import javax.swing.Icon;
import javax.swing.JFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Legacy Swing dialogs (fatal-error popups, update notices) as log messages: the game runs headless. */
public final class DialogCompat {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dialogs");

    private DialogCompat() {}

    private static String text(Object message) {
        String s = String.valueOf(message);
        if (message instanceof javax.swing.JEditorPane pane) s = pane.getText();
        return s.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
    }

    private static void log(String title, Object message) {
        org.kylebeep.legacyconnector.core.ExitRequests.said(message instanceof javax.swing.JEditorPane ? text(message) : message);
        LOG.warn("Legacy mod dialog{}: {}", title == null || title.isEmpty() ? "" : " \"" + title + "\"", text(message));
    }

    public static void showMessageDialog(Component parent, Object message) {
        log(null, message);
    }

    public static void showMessageDialog(Component parent, Object message, String title, int type) {
        log(title, message);
    }

    public static void showMessageDialog(Component parent, Object message, String title, int type, Icon icon) {
        log(title, message);
    }

    /** The window a mod makes only to own a message box ({@code JavaCompatRedirects.dialogOwners}): none, a message here needs no owner. */
    public static JFrame owner() {
        return null;
    }

    public static JFrame owner(String title) {
        return null;
    }

    public static void setVisible(JFrame owner, boolean visible) {}

    public static void setUndecorated(JFrame owner, boolean undecorated) {}

    public static void setLocationRelativeTo(JFrame owner, Component other) {}

    public static void setAlwaysOnTop(JFrame owner, boolean onTop) {}

    public static void setFocusable(JFrame owner, boolean focusable) {}

    public static void setResizable(JFrame owner, boolean resizable) {}

    public static void setSize(JFrame owner, int width, int height) {}

    public static void setLocation(JFrame owner, int x, int y) {}

    public static void setTitle(JFrame owner, String title) {}

    public static void toFront(JFrame owner) {}

    public static void toBack(JFrame owner) {}

    public static void requestFocus(JFrame owner) {}

    public static void dispose(JFrame owner) {}

    /** Confirmations answer "yes/OK" (0), as a user clicking through would. */
    public static int showConfirmDialog(Component parent, Object message) {
        log(null, message);
        return 0;
    }

    public static int showConfirmDialog(Component parent, Object message, String title, int optionType) {
        log(title, message);
        return 0;
    }

    public static int showConfirmDialog(Component parent, Object message, String title, int optionType, int messageType) {
        log(title, message);
        return 0;
    }

    public static int showOptionDialog(Component parent, Object message, String title, int optionType, int messageType, Icon icon, Object[] options,
            Object initial) {
        log(title, message);
        return 0;
    }
}
