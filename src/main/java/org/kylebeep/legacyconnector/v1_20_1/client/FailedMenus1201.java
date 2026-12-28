package org.kylebeep.legacyconnector.v1_20_1.client;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MenuType;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * A menu the client cannot build (a mod's container reads the block it was opened for, and that block is already gone) stayed closed in 1.20.1 and the
 * player played on: Forge 47.4.0's {@code PlayMessages.OpenContainer} ran on the client's work queue, whose future nobody reads, and the game's own
 * packet was logged by {@code BlockableEventLoop.doRunTask}. NeoForge 21.1 and 1.21.1 ({@code onPacketError}) disconnect instead. For the menus of mods
 * hosted in place it is as before, with a line in the log; every other menu keeps the host's answer.
 *
 * <p>The menu's namespace is looked up as a mod id: a hosted mod that registers its menu under a namespace that is no mod id counts as not hosted, and its
 * failed menu still disconnects.
 */
public final class FailedMenus1201 {
    private FailedMenus1201() {}

    public static void open(MenuType<?> type, Runnable open) {
        Identifier id = type == null ? null : BuiltInRegistries.MENU.getKey(type);
        open(String.valueOf(id), id != null && LegacyCallers.hostedInPlace(id.getNamespace()), open);
    }

    static void open(String menu, boolean hosted, Runnable open) {
        if (!hosted) {
            open.run();
            return;
        }
        try {
            open.run();
        } catch (Exception | LinkageError | AssertionError e) {
            // doRunTask caught every Exception (a checked one a mod throws undeclared too), the unread future kept the errors as well
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").error("The menu {} could not be opened; it stays closed, as in its version", menu, e);
        }
    }
}
