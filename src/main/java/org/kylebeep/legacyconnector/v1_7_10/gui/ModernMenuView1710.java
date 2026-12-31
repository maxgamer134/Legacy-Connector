package org.kylebeep.legacyconnector.v1_7_10.gui;

import net.minecraft.world.inventory.AbstractContainerMenu;

/** A 1.7.10 container that shows a modern menu (see {@link ModernContainers1710}). */
public interface ModernMenuView1710 {
    AbstractContainerMenu mcc$modern();

    /** Whether the container only shows {@code open}: its clicks and what the server sends are that menu's. */
    static boolean shows(Object container, AbstractContainerMenu open) {
        return open != null && container instanceof ModernMenuView1710 view && view.mcc$modern() == open;
    }

    /** Takes over what changed in the menu: slots added since, costs, burn times. */
    void mcc$sync();

    /** Runs the container's change detection when a mod listens on it. */
    void mcc$tickCrafters();

    /**
     * An old screen over this container opens or closes. A window whose slots the game has moved since puts them where the old screen draws them, and back:
     * the game's own window is announced to mods with the same container and needs its own places.
     */
    default void mcc$oldScreen(boolean open) {}
}
