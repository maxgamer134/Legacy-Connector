package org.kylebeep.legacyconnector.core;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** The dimensions of the running server. */
public final class ServerDimensions {
    private ServerDimensions() {}

    /** Those other than the game's three, old mods' and modern ones, the ones it is about to make included; null without a server. */
    public static Set<ResourceLocation> added() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        Set<ResourceLocation> out = new HashSet<>();
        for (var key : server.levelKeys()) out.add(key.location());
        server.registryAccess().registry(Registries.LEVEL_STEM).ifPresent(stems -> out.addAll(stems.keySet()));
        out.remove(Level.OVERWORLD.location());
        out.remove(Level.NETHER.location());
        out.remove(Level.END.location());
        return out;
    }
}
