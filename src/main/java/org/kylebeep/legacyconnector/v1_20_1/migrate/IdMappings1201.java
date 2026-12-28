package org.kylebeep.legacyconnector.v1_20_1.migrate;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IdMappingEvent;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegistrySnapshot;
import org.kylebeep.legacyconnector.v1_18_2.migrate.IdMapping1182;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Posts the id mapping event of Forge 1.13.2 to 1.20.1 ({@link IdMappingEvent}) at the points its {@code GameData.fireRemapEvent} calls came from:
 * <ul>
 * <li>a world's level data was read ({@code injectSnapshot}): not frozen. The game keeps its own ids since 1.13 (chunks store names), so nothing is
 * remapped; Forge named every registry of the save with an empty list. Up to 1.15.2 a client saved a new world's level data before its server read them
 * back, so a new world posted it too ({@code OldServerStart1152});</li>
 * <li>a client took over a server's ids: not frozen, with the ids that changed;</li>
 * <li>a client goes back to its own ids after another's server, or its own server stopped ({@code revertToFrozen}): frozen, no registries. A dedicated
 * server's stop posts nothing.</li>
 * </ul>
 * Forge also posted it when the registries froze, on a game bus that was not started yet: no listener got that one, so it is left out.
 */
public final class IdMappings1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/IdMappings");

    private IdMappings1201() {
    }

    /** A world's level data was read, after its missing entries were asked for. */
    public static void onLevelRead() {
        if (Forge1201Runtime.active()) postRead();
    }

    /**
     * Until 1.15.2 a client wrote a new world's {@code level.dat} and its own server read it back, so a new world posted the event like any other
     * (Botania 1.14.4 fills its glass colours there); 1.21.1 hands the new world over in memory. A dedicated server's new world posted nothing, and from 1.16.5
     * on neither did a client's: Forge 36 reads the world's data only from an existing {@code level.dat} ({@code LevelSave.getDataTag}).
     */
    public static boolean newWorld(boolean dedicated, boolean initialized) {
        return !dedicated && !initialized;
    }

    /** The post of a world whose level data was read. */
    public static void postRead() {
        Map<Identifier, Map<Identifier, IdMappingEvent.IdRemapping>> none = new HashMap<>();
        for (Identifier registry : BuiltInRegistries.REGISTRY.keySet()) none.put(registry, Map.of());
        post(none, false);
    }

    /** The server stopped: only a client's own server went back to the frozen ids. */
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        if (!event.getServer().isDedicatedServer()) post(Map.of(), true);
    }

    /**
     * Whether leaving this connection is a post of its own: Forge's {@code handleClientLevelClosing} passed over a connection inside the process, whose
     * server posted when it stopped ({@link #onServerStopped}).
     */
    public static boolean anotherServers(Connection connection) {
        return connection != null && !connection.isMemoryConnection();
    }

    /** The client is back on its own ids (it left another's server, or never got in). */
    public static void onReverted() {
        if (Forge1201Runtime.active()) post(Map.of(), true);
    }

    /** What a server's ids will change, asked before they are applied. */
    public static Map<Identifier, Map<Identifier, IdMappingEvent.IdRemapping>> changes(Map<Identifier, RegistrySnapshot> server) {
        Map<Identifier, Map<Identifier, IdMappingEvent.IdRemapping>> out = new HashMap<>();
        server.forEach((name, snapshot) -> {
            Registry<?> registry = BuiltInRegistries.REGISTRY.getValue(name);
            if (registry == null) return;
            out.put(name, changed(registry, snapshot.getIds()));
        });
        return out;
    }

    /** The entries of a registry that have another id in the given table; entries the game lacks are the missing-entries step's work. */
    static <T> Map<Identifier, IdMappingEvent.IdRemapping> changed(Registry<T> registry, Int2ObjectMap<Identifier> ids) {
        Map<Identifier, IdMappingEvent.IdRemapping> changed = new LinkedHashMap<>();
        for (Int2ObjectMap.Entry<Identifier> e : ids.int2ObjectEntrySet()) {
            Identifier key = e.getValue();
            if (!registry.containsKey(key)) continue;
            int now = registry.getId(registry.getValue(key));
            if (now != e.getIntKey()) changed.put(key, new IdMappingEvent.IdRemapping(now, e.getIntKey()));
        }
        return changed;
    }

    public static void post(Map<Identifier, Map<Identifier, IdMappingEvent.IdRemapping>> remaps, boolean frozen) {
        try {
            NeoForge.EVENT_BUS.post(new IdMapping1182(remaps, frozen));
        } catch (Throwable t) {
            // the world is opening or closing: one mod's refresh must not stop it
            LOG.error("A listener of the id mapping event failed", t);
        }
    }
}
