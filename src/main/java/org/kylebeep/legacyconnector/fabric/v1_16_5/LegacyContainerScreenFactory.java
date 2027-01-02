package org.kylebeep.legacyconnector.fabric.v1_16_5;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** {@code ContainerScreenFactory} of Fabric API's container v0: the screen of a menu that is already made. */
public interface LegacyContainerScreenFactory<C extends AbstractContainerMenu> {
    AbstractContainerScreen<?> create(C menu);
}
