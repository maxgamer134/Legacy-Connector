package legacyconnector.v1_12_2.net.minecraftforge.common;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSetMultimap;
import java.io.File;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.Configuration;

/**
 * Forge's chunk loading tickets. Each ticket owns its chunks in NeoForge's forced chunk manager ({@link org.kylebeep.legacyconnector.core.LegacyChunkLoading}):
 * forced chunks load and tick like {@code /forceload}, keep a level with no player in it ticking, and stay loaded while any ticket holds
 * them (Forge's per-ticket counting). Limits come from forgeChunkLoading.cfg. The tickets of each level are saved with it (saved data, as
 * Forge's forcedchunks.dat) and handed back to their mod's {@link LoadingCallback} when the server has started.
 */
public class ForgeChunkManager {
    private static Configuration config;
    private static final String VERSION = "1.12.2";
    private static final Map<net.minecraft.server.level.ServerLevel, org.kylebeep.legacyconnector.core.SavedTickets> STORES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/ChunkLoading");

    /** The live tickets of one level, as they are saved. */
    private static net.minecraft.nbt.ListTag liveTickets(net.minecraft.server.level.ServerLevel level) {
        net.minecraft.nbt.ListTag out = new net.minecraft.nbt.ListTag();
        org.kylebeep.legacyconnector.core.EntityTickets.waiting(level, VERSION, out);
        for (Ticket t : liveTickets()) {
            if (serverLevel(t.world) != level) continue;
            if (t.ticketType == Type.ENTITY && (t.entity == null || destroyed(t.entity.mcc$modern()))) continue;
            net.minecraft.nbt.CompoundTag e = new net.minecraft.nbt.CompoundTag();
            e.putString("mod", t.modId);
            e.putInt("depth", t.maxDepth);
            if (t.player != null) e.putString("player", t.player);
            e.put("data", t.modData.mcc$modern().copy());
            net.minecraft.nbt.ListTag chunks = new net.minecraft.nbt.ListTag();
            for (ChunkPos c : t.getChunkList()) chunks.add(net.minecraft.nbt.LongTag.valueOf(net.minecraft.world.level.ChunkPos.asLong(c.x, c.z)));
            if (chunks.isEmpty()) continue;
            e.put("chunks", chunks);
            if (t.ticketType == Type.ENTITY) {
                var bound = t.entity.mcc$modern();
                e.putInt("type", 1);
                e.putUUID("entity", bound.getUUID());
                e.putInt("chunkX", bound.chunkPosition().x);
                e.putInt("chunkZ", bound.chunkPosition().z);
            }
            out.add(e);
        }
        return out;
    }

    private static synchronized Set<Ticket> liveTickets() {
        return new LinkedHashSet<>(TICKETS);
    }

    private static boolean destroyed(net.minecraft.world.entity.Entity entity) {
        return entity == null || entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy();
    }

    private static org.kylebeep.legacyconnector.core.SavedTickets store(net.minecraft.server.level.ServerLevel level) {
        return STORES.computeIfAbsent(level, l -> org.kylebeep.legacyconnector.core.SavedTickets.open(l.getDataStorage(), VERSION, () -> liveTickets(l)));
    }

    private static void markDirty(net.minecraft.server.level.ServerLevel level) {
        try {
            store(level).setDirty();
        } catch (RuntimeException e) {
            // saved data is unavailable this early or late: the tickets are then just not persisted
        }
    }

    /** Hands the tickets a level saved to their mods' callbacks (Forge does it when a world loads); those of an original world's forcedchunks.dat with them. */
    private static void restoreTickets(net.minecraft.server.level.ServerLevel level) {
        net.minecraft.nbt.ListTag saved = store(level).take(VERSION);
        saved.addAll(org.kylebeep.legacyconnector.core.original.OriginalTickets.forLevel(level, CALLBACKS::containsKey));
        if (saved.isEmpty()) return;
        World world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        Map<String, List<Ticket>> byMod = new java.util.LinkedHashMap<>();
        for (int i = 0; i < saved.size(); i++) {
            net.minecraft.nbt.CompoundTag e = saved.getCompound(i);
            if (e.getInt("type") == 1) {
                org.kylebeep.legacyconnector.core.EntityTickets.await(level, VERSION, e, found -> {
                    Ticket t = restore(level, world, e, Type.ENTITY);
                    t.entity = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(found);
                    deliver(e.getString("mod"), new java.util.ArrayList<>(java.util.List.of(t)), world);
                    markDirty(level);
                });
                continue;
            }
            byMod.computeIfAbsent(e.getString("mod"), k -> new java.util.ArrayList<>()).add(restore(level, world, e, Type.NORMAL));
        }
        LOG.info("Restoring chunk loading tickets of {} (callbacks: {})", byMod.keySet(), CALLBACKS.keySet());
        byMod.forEach((mod, tickets) -> deliver(mod, tickets, world));
        markDirty(level);
    }

    /** One saved ticket, with the chunks it held forced again. */
    private static Ticket restore(net.minecraft.server.level.ServerLevel level, World world, net.minecraft.nbt.CompoundTag e, Type type) {
        Ticket t = new Ticket(e.getString("mod"), type, world, e.contains("player") ? e.getString("player") : null);
        t.maxDepth = Math.min(e.getInt("depth"), t.maxDepth);
        net.minecraft.nbt.CompoundTag data = e.getCompound("data");
        for (String k : data.getAllKeys()) t.modData.mcc$modern().put(k, data.get(k).copy());
        synchronized (ForgeChunkManager.class) {
            TICKETS.add(t);
        }
        net.minecraft.nbt.ListTag chunks = e.getList("chunks", 4);
        for (int c = 0; c < chunks.size(); c++) {
            long packed = ((net.minecraft.nbt.LongTag) chunks.get(c)).getAsLong();
            ChunkPos pair = new ChunkPos(net.minecraft.world.level.ChunkPos.getX(packed), net.minecraft.world.level.ChunkPos.getZ(packed));
            synchronized (t) {
                t.requestedChunks.add(pair);
            }
            // Forge had the chunks of a saved ticket loaded when the mod's callback ran (its tile entity is read there)
            level.getChunk(pair.x, pair.z);
            org.kylebeep.legacyconnector.core.LegacyChunkLoading.force(level, t.id, pair.x, pair.z, true);
        }
        return t;
    }

    private static void deliver(String mod, List<Ticket> tickets, World world) {
        LoadingCallback callback = CALLBACKS.get(mod);
        if (callback == null) {
            for (Ticket t : tickets) releaseTicket(t); // the mod is gone
            return;
        }
        try {
            // The callback reads the tile entities the tickets' data names. A ticket of an original world brings no chunk list (Forge saved none),
            // and the old game loaded the chunk for such a read.
            org.kylebeep.legacyconnector.core.worldgen.LegacySearches.action(org.kylebeep.legacyconnector.core.worldgen.LegacySearches.Action.RELOAD,
                    () -> hand(callback, tickets, world, getMaxTicketLengthFor(mod)));
        } catch (RuntimeException | LinkageError ex) {
            LOG.error("Chunk loading callback of {} failed on load", mod, ex);
        }
    }

    static {
        // a level unloaded on a mod's request and made again: as Forge at every WorldEvent.Load
        org.kylebeep.legacyconnector.core.LevelUnloads.onReopened(ForgeChunkManager::restoreTickets);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> {
            for (var level : e.getServer().getAllLevels()) {
                try {
                    restoreTickets(level);
                } catch (RuntimeException | LinkageError ex) {
                    LOG.error("Could not restore the chunk loading tickets of {}", level.dimension().location(), ex);
                }
            }
        });
        // the tickets and their mod data are written from the live objects on every save of the level
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Save e) -> {
            if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel level && !liveTickets().isEmpty()) markDirty(level);
        });
    }
    /**
     * The callbacks by mod id. Keyed by the id's value: a saved ticket names its mod by a string read back from the world's data, a different
     * object from the id the mod registered under (an identity map missed it, and every restored ticket was released as "the mod is gone").
     */
    private static final Map<String, LoadingCallback> CALLBACKS = java.util.Collections.synchronizedMap(new java.util.HashMap<>());
    private static final Set<Ticket> TICKETS = new LinkedHashSet<>();

    public enum Type {
        NORMAL, ENTITY
    }

    /**
     * As Forge: the mod's own tickets, then those it asked for in a player's name, each kind sorted out by its ordered callback (what that leaves out is released) and
     * what is kept given to the plain one.
     */
    static void hand(LoadingCallback callback, List<Ticket> tickets, World world, int max) {
        List<Ticket> own = new java.util.ArrayList<>();
        com.google.common.collect.ListMultimap<String, Ticket> players = com.google.common.collect.ArrayListMultimap.create();
        for (Ticket t : tickets) {
            if (t.isPlayerTicket()) players.put(t.getPlayerName(), t);
            else own.add(t);
        }
        if (!own.isEmpty()) {
            List<Ticket> kept = callback instanceof OrderedLoadingCallback ordered ? ordered.ticketsLoaded(own, world, max) : own;
            if (kept != null && callback instanceof OrderedLoadingCallback && kept.size() > max) kept = kept.subList(0, max);
            give(callback, own, kept, world);
        }
        if (!players.isEmpty()) {
            List<Ticket> all = new java.util.ArrayList<>(players.values());
            var kept = callback instanceof PlayerOrderedLoadingCallback ordered ? ordered.playerTicketsLoaded(players, world) : players;
            give(callback, all, kept == null ? null : new java.util.ArrayList<>(kept.values()), world);
        }
    }

    private static void give(LoadingCallback callback, List<Ticket> all, List<Ticket> kept, World world) {
        if (kept == null) kept = all;
        for (Ticket t : all) if (!kept.contains(t)) releaseTicket(t);
        callback.ticketsLoaded(kept, world);
    }

    public interface LoadingCallback {
        void ticketsLoaded(List<Ticket> tickets, World world);
    }

    public interface OrderedLoadingCallback extends LoadingCallback {
        List<Ticket> ticketsLoaded(List<Ticket> tickets, World world, int maxTicketCount);
    }

    public interface PlayerOrderedLoadingCallback extends LoadingCallback {
        com.google.common.collect.ListMultimap<String, Ticket> playerTicketsLoaded(com.google.common.collect.ListMultimap<String, Ticket> tickets, World world);
    }

    public static class Ticket {
        private final String modId;
        private final Type ticketType;
        private final String player;
        private final NBTTagCompound modData = new NBTTagCompound();
        public final World world;
        private final Set<ChunkPos> requestedChunks = new LinkedHashSet<>();
        private int maxDepth;
        private legacyconnector.v1_12_2.net.minecraft.entity.Entity entity;
        /** The owner of this ticket's chunks in NeoForge's forced chunk manager. */
        final java.util.UUID id = java.util.UUID.randomUUID();

        Ticket(String modId, Type type, World world, String player) {
            this.modId = modId;
            this.ticketType = type;
            this.world = world;
            this.player = player;
            this.maxDepth = getMaxChunkDepthFor(modId);
        }

        public NBTTagCompound getModData() {
            return modData;
        }

        public Type getType() {
            return ticketType;
        }

        public void setChunkListDepth(int depth) {
            maxDepth = Math.max(0, Math.min(depth, getMaxChunkDepthFor(modId)));
        }

        public int getChunkListDepth() {
            return maxDepth;
        }

        public int getMaxChunkListDepth() {
            return getMaxChunkDepthFor(modId);
        }

        public void bindEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
            this.entity = entity;
        }

        public legacyconnector.v1_12_2.net.minecraft.entity.Entity getEntity() {
            return entity;
        }

        public String getModId() {
            return modId;
        }

        public boolean isPlayerTicket() {
            return player != null;
        }

        public String getPlayerName() {
            return player;
        }

        public synchronized ImmutableSet<ChunkPos> getChunkList() {
            return ImmutableSet.copyOf(requestedChunks);
        }
    }

    public static synchronized Configuration getConfig() {
        if (config == null) {
            config = new Configuration(new File(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().toFile(), "forgeChunkLoading.cfg"));
        }
        return config;
    }

    /** Re-reads the chunk loading defaults (forgeChunkLoading.cfg, read live by this shim) and saves the file if a value changed. */
    public static void syncConfigDefaults() {
        Configuration c = getConfig();
        c.get("defaults", "maximumTicketCount", 200);
        c.get("defaults", "maximumChunksPerTicket", 25);
        c.get("defaults", "playerTicketCount", 500);
        c.get("defaults", "dormantChunkCacheSize", 0);
        if (c.hasChanged()) c.save();
    }

    private static int configInt(String key, int fallback) {
        try {
            return getConfig().get("defaults", key, fallback).getInt(fallback);
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    private static String modIdOf(Object mod) {
        if (mod instanceof String s) return s;
        // the mod object's own container (a request from gameplay code runs outside any mod's lifecycle phase)
        if (mod != null) {
            try {
                for (var c : legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getModList()) {
                    if (c.getMod() == mod) return c.getModId();
                }
            } catch (RuntimeException | LinkageError e) {
                // fall through to the active container
            }
        }
        var container = org.kylebeep.legacyconnector.v1_12_2.LegacyModContainer1122.active();
        if (container != null) return container.getModId();
        return mod == null ? "unknown" : mod.getClass().getName();
    }

    /**
     * Whether a saved world holds forced-chunk tickets. The layer keeps tickets in the world's own data (the game's forced chunks), not
     * in a {@code forgeChunkLoading.dat} of the old format, so a world folder never has the old file's tickets: false.
     */
    public static boolean savedWorldHasForcedChunkTickets(java.io.File chunkLoaderData) {
        return false;
    }

    public static synchronized void setForcedChunkLoadingCallback(Object mod, LoadingCallback callback) {
        CALLBACKS.put(modIdOf(mod), callback);
        org.kylebeep.legacyconnector.core.SavedTickets.owner(VERSION, modIdOf(mod));
    }

    private static net.minecraft.server.level.ServerLevel serverLevel(World world) {
        return world != null && world.mcc$level() instanceof net.minecraft.server.level.ServerLevel s ? s : null;
    }

    public static synchronized Ticket requestTicket(Object mod, World world, Type type) {
        if (serverLevel(world) == null) return null;
        String modId = modIdOf(mod);
        if (ticketCountAvailableFor(modId, world) <= 0) return null;
        Ticket t = new Ticket(modId, type, world, null);
        TICKETS.add(t);
        return t;
    }

    public static synchronized Ticket requestPlayerTicket(Object mod, String player, World world, Type type) {
        if (serverLevel(world) == null) return null;
        Ticket t = new Ticket(modIdOf(mod), type, world, player);
        TICKETS.add(t);
        return t;
    }

    public static synchronized void releaseTicket(Ticket ticket) {
        if (ticket == null || !TICKETS.remove(ticket)) return;
        for (ChunkPos pos : ticket.getChunkList()) unforceChunk(ticket, pos);
    }

    public static void forceChunk(Ticket ticket, ChunkPos chunk) {
        if (ticket == null || chunk == null) return;
        var level = serverLevel(ticket.world);
        if (level == null) return;
        synchronized (ticket) {
            if (ticket.requestedChunks.contains(chunk)) return;
            if (ticket.maxDepth > 0 && ticket.requestedChunks.size() >= ticket.maxDepth) {
                ChunkPos oldest = ticket.requestedChunks.iterator().next();
                unforceChunk(ticket, oldest);
            }
            ticket.requestedChunks.add(chunk);
        }
        post(new ForceChunkEvent(ticket, chunk));
        org.kylebeep.legacyconnector.core.LegacyChunkLoading.force(level, ticket.id, chunk.x, chunk.z, true);
        markDirty(level);
    }

    public static void unforceChunk(Ticket ticket, ChunkPos chunk) {
        if (ticket == null || chunk == null) return;
        var level = serverLevel(ticket.world);
        synchronized (ticket) {
            if (!ticket.requestedChunks.remove(chunk)) return;
        }
        post(new UnforceChunkEvent(ticket, chunk));
        if (level == null) return;
        // the chunk stays loaded while another ticket holds it: each ticket is its own owner of the native forced chunk
        org.kylebeep.legacyconnector.core.LegacyChunkLoading.force(level, ticket.id, chunk.x, chunk.z, false);
        markDirty(level);
    }

    public static void reorderChunk(Ticket ticket, ChunkPos chunk) {
        if (ticket == null || chunk == null) return;
        synchronized (ticket) {
            if (ticket.requestedChunks.remove(chunk)) ticket.requestedChunks.add(chunk);
        }
    }

    public static synchronized int ticketCountAvailableFor(Object mod, World world) {
        String modId = modIdOf(mod);
        int used = 0;
        for (Ticket t : TICKETS) if (t.modId.equals(modId) && t.world == world && !t.isPlayerTicket()) used++;
        return Math.max(0, getMaxTicketLengthFor(modId) - used);
    }

    /** How many more tickets may be made for the player: the maximum minus the tickets made for that player. */
    public static synchronized int ticketCountAvailableFor(String username) {
        int used = 0;
        for (Ticket t : TICKETS) if (t.isPlayerTicket() && t.getPlayerName().equals(username)) used++;
        return configInt("playerTicketCount", 500) - used;
    }

    public static int getMaxTicketLengthFor(String modid) {
        return configInt("maximumTicketCount", 200);
    }

    public static int getMaxChunkDepthFor(String modid) {
        return configInt("maximumChunksPerTicket", 25);
    }

    /** The chunks forced in a world, with the tickets that force them. */
    public static synchronized ImmutableSetMultimap<ChunkPos, Ticket> getPersistentChunksFor(World world) {
        ImmutableSetMultimap.Builder<ChunkPos, Ticket> out = ImmutableSetMultimap.builder();
        for (Ticket t : TICKETS) {
            if (t.world != world && (t.world == null || !t.world.equals(world))) continue;
            for (ChunkPos p : t.getChunkList()) out.put(p, t);
        }
        return out.build();
    }

    public static java.util.Iterator<legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk> getPersistentChunksIterableFor(World world,
            java.util.Iterator<legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk> chunkIterator) {
        return chunkIterator;
    }

    /** Tickets of a level that unloaded are dropped (the modern tickets went with it). */
    public static synchronized void mcc$unloadWorld(World world) {
        TICKETS.removeIf(t -> t.world == world || t.world != null && t.world.equals(world));
        var level = serverLevel(world);
        if (level != null) STORES.remove(level);
    }

    private static void post(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event event) {
        try {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").warn("Chunk loading event handler failed", e);
        }
    }

    /** Posted when a mod keeps a chunk loaded through a ticket. */
    public static class ForceChunkEvent extends legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event {
        private final Ticket ticket;
        private final ChunkPos location;

        public ForceChunkEvent(Ticket ticket, ChunkPos location) {
            this.ticket = ticket;
            this.location = location;
        }

        public Ticket getTicket() {
            return ticket;
        }

        public ChunkPos getLocation() {
            return location;
        }
    }

    /** Posted when a mod releases a chunk it kept loaded. */
    public static class UnforceChunkEvent extends legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event {
        private final Ticket ticket;
        private final ChunkPos location;

        public UnforceChunkEvent(Ticket ticket, ChunkPos location) {
            this.ticket = ticket;
            this.location = location;
        }

        public Ticket getTicket() {
            return ticket;
        }

        public ChunkPos getLocation() {
            return location;
        }
    }
}
