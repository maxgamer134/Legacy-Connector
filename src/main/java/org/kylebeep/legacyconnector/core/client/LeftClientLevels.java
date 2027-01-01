package org.kylebeep.legacyconnector.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.kylebeep.legacyconnector.core.LevelReleases;
import org.kylebeep.legacyconnector.core.StoppedServerViews;

/**
 * Lets the client levels of a left world go that old mods still keep something of. It waits for a tick without a world: the event of the leaving comes
 * while screens and handlers may still read the level, and a level left for another dimension stays with the mod as it did in the original.
 */
public final class LeftClientLevels {
    private static boolean left;

    private LeftClientLevels() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ClientLevel) left = true;
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            if (!left || Minecraft.getInstance().level != null) return;
            left = false;
            StoppedServerViews.letGoClient(LevelReleases::isDead);
        });
    }
}
