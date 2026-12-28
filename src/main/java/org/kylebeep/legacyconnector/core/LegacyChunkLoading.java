package org.kylebeep.legacyconnector.core;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;

/**
 * Legacy chunk loader tickets (Forge's {@code ForgeChunkManager}, every legacy version) on NeoForge's own forced chunk manager: the
 * way a 1.21.1 mod keeps chunks loaded. Each legacy ticket is one owner (a random UUID) of the layer's {@link TicketController}, so a
 * chunk stays forced while any ticket holds it (Forge's per-ticket counting), forced chunks tick like {@code /forceload}, and, above
 * all, count for the game's "this level has forced chunks" check that keeps a level ticking with no player in it (a chunk loaded tile
 * entity in the overworld stopped ticking 300 ticks after the last player left, as the earlier private region tickets did not count).
 *
 * <p>The tickets themselves, with their mod data and the loading callbacks, are saved by the version's ForgeChunkManager shim; the
 * native tickets of an earlier run are dropped when a level loads (validation callback) and put back from that data.
 */
public final class LegacyChunkLoading {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("legacyconnector", "legacy_chunk_loading");
    public static final TicketController CONTROLLER = new TicketController(ID, (level, helper) -> {
        for (UUID owner : java.util.List.copyOf(helper.getEntityTickets().keySet())) helper.removeAllTickets(owner);
    });

    /** Chunks asked for that were not loaded yet: loaded by a temporary ticket first, then forced natively (the native call loads synchronously). */
    private static final TicketType<String> PENDING_TICKET = TicketType.<String>create("legacyconnector_forced_pending", java.util.Comparator.<String>naturalOrder());
    private static final Map<ServerLevel, Map<String, Pending>> PENDING = new ConcurrentHashMap<>();

    private record Pending(UUID owner, int x, int z) {}

    private LegacyChunkLoading() {}

    public static void register(RegisterTicketControllersEvent e) {
        e.register(CONTROLLER);
    }

    public static void init() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> {
            if (PENDING.isEmpty()) return;
            for (Iterator<Map.Entry<ServerLevel, Map<String, Pending>>> it = PENDING.entrySet().iterator(); it.hasNext();) {
                var entry = it.next();
                ServerLevel level = entry.getKey();
                Map<String, Pending> map = entry.getValue();
                synchronized (map) {
                    for (Iterator<Map.Entry<String, Pending>> pi = map.entrySet().iterator(); pi.hasNext();) {
                        var p = pi.next();
                        Pending pending = p.getValue();
                        if (level.getChunkSource().getChunkNow(pending.x, pending.z) == null) continue;
                        pi.remove();
                        CONTROLLER.forceChunk(level, pending.owner, pending.x, pending.z, true, true);
                        level.getChunkSource().removeRegionTicket(PENDING_TICKET, new ChunkPos(pending.x, pending.z), 2, p.getKey(), true);
                    }
                    if (map.isEmpty()) it.remove();
                }
            }
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel s) PENDING.remove(s);
        });
    }

    private static String key(UUID owner, int x, int z) {
        return owner + ":" + x + ":" + z;
    }

    /** Whether a legacy ticket asked for the chunk and it is still on its way (server thread; a chunk that has come is held by the native ticket). */
    public static boolean pending(ServerLevel level, int x, int z) {
        if (PENDING.isEmpty()) return false;
        Map<String, Pending> map = PENDING.get(level);
        if (map == null) return false;
        synchronized (map) {
            for (Pending p : map.values()) if (p.x == x && p.z == z) return true;
        }
        return false;
    }

    /** Forces or releases a chunk for a legacy ticket (any thread: it is run on the server thread). */
    public static void force(ServerLevel level, UUID owner, int x, int z, boolean add) {
        var server = level.getServer();
        if (server.isSameThread()) forceNow(level, owner, x, z, add);
        else server.execute(() -> forceNow(level, owner, x, z, add));
    }

    private static void forceNow(ServerLevel level, UUID owner, int x, int z, boolean add) {
        String key = key(owner, x, z);
        if (add) {
            if (level.getChunkSource().getChunkNow(x, z) != null) {
                CONTROLLER.forceChunk(level, owner, x, z, true, true);
                return;
            }
            Map<String, Pending> map = PENDING.computeIfAbsent(level, l -> new HashMap<>());
            synchronized (map) {
                if (map.put(key, new Pending(owner, x, z)) != null) return;
            }
            level.getChunkSource().addRegionTicket(PENDING_TICKET, new ChunkPos(x, z), 2, key, true);
            return;
        }
        Map<String, Pending> map = PENDING.get(level);
        if (map != null) {
            boolean wasPending;
            synchronized (map) {
                wasPending = map.remove(key) != null;
            }
            if (wasPending) {
                level.getChunkSource().removeRegionTicket(PENDING_TICKET, new ChunkPos(x, z), 2, key, true);
                return;
            }
        }
        CONTROLLER.forceChunk(level, owner, x, z, false, true);
    }
}
