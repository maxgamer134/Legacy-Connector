package legacyconnector.v1_7_10.net.minecraftforge.common;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSetMultimap;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.SetMultimap;
import java.io.File;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration;
import net.minecraft.server.level.ServerLevel;

/**
 * Forge's chunk loading tickets. Forced chunks are really kept loaded (the level's forced chunks, without a synchronous load); a chunk
 * stays forced while any ticket holds it. Tickets of each level are saved with it (saved data, as Forge's forcedchunks.dat) and handed
 * back to their mod's {@link LoadingCallback} when the server has started: BuildCraft's quarry marks itself alive in that callback and
 * stalls without it. Per-mod limits come from {@code config/forgeChunkLoading.cfg}, as in Forge.
 */
public class ForgeChunkManager {
    private static final Map<String, LoadingCallback> CALLBACKS = new ConcurrentHashMap<>();
    private static final Map<ServerLevel, SetMultimap<ChunkCoordIntPair, Ticket>> FORCED = new ConcurrentHashMap<>();
    private static Configuration config;
    /** Forge's private limit overrides; mods (Dimensional Anchors' bypass of the chunk limits) edit them reflectively. */
    private static boolean overridesEnabled;
    private static final Map<String, Integer> ticketConstraints = new ConcurrentHashMap<>();
    private static final Map<String, Integer> chunkConstraints = new ConcurrentHashMap<>();

    private static final String VERSION = "1.7.10";
    private static final Map<ServerLevel, org.kylebeep.legacyconnector.core.SavedTickets> STORES = new ConcurrentHashMap<>();

    /** The live tickets of one level, as they are saved. */
    private static net.minecraft.nbt.ListTag liveTickets(ServerLevel level) {
        net.minecraft.nbt.ListTag out = new net.minecraft.nbt.ListTag();
        org.kylebeep.legacyconnector.core.EntityTickets.waiting(level, VERSION, out);
        SetMultimap<ChunkCoordIntPair, Ticket> forced = FORCED.get(level);
        if (forced == null) return out;
        Set<Ticket> tickets;
        synchronized (forced) {
            tickets = new LinkedHashSet<>(forced.values());
        }
        for (Ticket t : tickets) {
            if (t.ticketType == Type.ENTITY && (t.entity == null || destroyed(t.entity.mcc$entity()))) continue;
            net.minecraft.nbt.CompoundTag e = new net.minecraft.nbt.CompoundTag();
            e.putString("mod", t.modId);
            e.putInt("depth", t.maxDepth);
            if (t.player != null) e.putString("player", t.player);
            e.put("data", t.modData.mcc$modern().copy());
            net.minecraft.nbt.ListTag chunks = new net.minecraft.nbt.ListTag();
            for (ChunkCoordIntPair c : t.requestedChunks) chunks.add(net.minecraft.nbt.LongTag.valueOf(net.minecraft.world.level.ChunkPos.asLong(c.chunkXPos, c.chunkZPos)));
            e.put("chunks", chunks);
            if (t.ticketType == Type.ENTITY) {
                var bound = t.entity.mcc$entity();
                e.putInt("type", 1);
                e.putUUID("entity", bound.getUUID());
                e.putInt("chunkX", bound.chunkPosition().x);
                e.putInt("chunkZ", bound.chunkPosition().z);
            }
            out.add(e);
        }
        return out;
    }

    private static boolean destroyed(net.minecraft.world.entity.Entity entity) {
        return entity == null || entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy();
    }

    private static org.kylebeep.legacyconnector.core.SavedTickets store(ServerLevel level) {
        return STORES.computeIfAbsent(level, l -> org.kylebeep.legacyconnector.core.SavedTickets.open(l.getDataStorage(), VERSION, () -> liveTickets(l)));
    }

    private static void markDirty(ServerLevel level) {
        try {
            store(level).setDirty();
        } catch (RuntimeException e) {
            // saved data is unavailable this early or late: the tickets are then just not persisted
        }
    }

    /** Hands the tickets a level saved to their mods' callbacks (Forge does it when a world loads); those of an original world's forcedchunks.dat with them. */
    private static void restoreTickets(ServerLevel level) {
        var st = store(level);
        boolean migrate = st.inVanillaList();
        net.minecraft.nbt.ListTag saved = st.take(VERSION);
        saved.addAll(org.kylebeep.legacyconnector.core.original.OriginalTickets.forLevel(level, CALLBACKS::containsKey));
        if (saved.isEmpty()) return;
        World world = World.mcc$wrap(level);
        Map<String, java.util.List<Ticket>> byMod = new java.util.LinkedHashMap<>();
        for (int i = 0; i < saved.size(); i++) {
            net.minecraft.nbt.CompoundTag e = saved.getCompound(i);
            if (e.getInt("type") == 1) {
                org.kylebeep.legacyconnector.core.EntityTickets.await(level, VERSION, e, found -> {
                    Ticket t = restore(level, world, e, Type.ENTITY, migrate);
                    t.entity = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(found);
                    deliver(e.getString("mod"), new java.util.ArrayList<>(java.util.List.of(t)), world);
                    markDirty(level);
                });
                continue;
            }
            byMod.computeIfAbsent(e.getString("mod"), k -> new java.util.ArrayList<>()).add(restore(level, world, e, Type.NORMAL, migrate));
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/ChunkLoading").info("Restoring chunk loading tickets of {} (callbacks: {})", byMod.keySet(), CALLBACKS.keySet());
        byMod.forEach((mod, tickets) -> deliver(mod, tickets, world));
        markDirty(level);
    }

    /** One saved ticket, with the chunks it held forced again. */
    private static Ticket restore(ServerLevel level, World world, net.minecraft.nbt.CompoundTag e, Type type, boolean migrate) {
        Ticket t = new Ticket(e.getString("mod"), type, world, e.contains("player") ? e.getString("player") : null);
        t.maxDepth = Math.min(e.getInt("depth"), t.maxDepth);
        net.minecraft.nbt.CompoundTag data = e.getCompound("data");
        for (String k : data.getAllKeys()) t.modData.mcc$modern().put(k, data.get(k).copy());
        SetMultimap<ChunkCoordIntPair, Ticket> forced = FORCED.computeIfAbsent(level, l -> LinkedHashMultimap.create());
        net.minecraft.nbt.ListTag chunks = e.getList("chunks", 4);
        for (int c = 0; c < chunks.size(); c++) {
            long packed = ((net.minecraft.nbt.LongTag) chunks.get(c)).getAsLong();
            ChunkCoordIntPair pair = new ChunkCoordIntPair(net.minecraft.world.level.ChunkPos.getX(packed), net.minecraft.world.level.ChunkPos.getZ(packed));
            t.requestedChunks.add(pair);
            synchronized (forced) {
                forced.put(pair, t);
            }
            if (migrate) mcc$setForced(level, pair.chunkXPos, pair.chunkZPos, false); // an older layer kept it in the vanilla list
            // Forge had the chunks of a saved ticket loaded when the mod's callback ran (its tile entity is read there)
            level.getChunk(pair.chunkXPos, pair.chunkZPos);
            org.kylebeep.legacyconnector.core.LegacyChunkLoading.force(level, t.id, pair.chunkXPos, pair.chunkZPos, true);
        }
        return t;
    }

    private static void deliver(String mod, java.util.List<Ticket> tickets, World world) {
        LoadingCallback callback = CALLBACKS.get(mod);
        if (callback == null) {
            for (Ticket t : tickets) releaseTicket(t); // the mod is gone
            return;
        }
        try {
            hand(callback, tickets, world, getMaxTicketLengthFor(mod));
        } catch (RuntimeException | LinkageError ex) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/ChunkLoading").error("Chunk loading callback of {} failed on load", mod, ex);
        }
    }

    static {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> {
            for (ServerLevel level : e.getServer().getAllLevels()) {
                try {
                    restoreTickets(level);
                } catch (RuntimeException | LinkageError ex) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/ChunkLoading").error("Could not restore the chunk loading tickets of {}", level.dimension().location(), ex);
                }
            }
        });
        // the tickets and their mod data are written from the live objects on every save of the level
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Save e) -> {
            if (e.getLevel() instanceof ServerLevel level && FORCED.containsKey(level)) markDirty(level);
        });
        // a level unloaded on a mod's request and made again: as Forge at every WorldEvent.Load
        org.kylebeep.legacyconnector.core.LevelUnloads.onReopened(ForgeChunkManager::restoreTickets);
        // perf.releaseUnloadedLevels: as Forge's unloadWorld, the tickets of an unloaded level go with it (they hold its world)
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> {
            if (level instanceof ServerLevel s) {
                FORCED.remove(s);
                STORES.remove(s);
            }
        });
    }

    /**
     * As Forge: the mod's own tickets, then those it asked for in a player's name, each kind sorted out by its ordered callback (what that leaves out is released) and
     * what is kept given to the plain one.
     */
    static void hand(LoadingCallback callback, java.util.List<Ticket> tickets, World world, int max) {
        java.util.List<Ticket> own = new java.util.ArrayList<>();
        com.google.common.collect.ListMultimap<String, Ticket> players = com.google.common.collect.ArrayListMultimap.create();
        for (Ticket t : tickets) {
            if (t.isPlayerTicket()) players.put(t.getPlayerName(), t);
            else own.add(t);
        }
        if (!own.isEmpty()) {
            java.util.List<Ticket> kept = callback instanceof OrderedLoadingCallback ordered ? ordered.ticketsLoaded(own, world, max) : own;
            if (kept != null && callback instanceof OrderedLoadingCallback && kept.size() > max) kept = kept.subList(0, max);
            give(callback, own, kept, world);
        }
        if (!players.isEmpty()) {
            java.util.List<Ticket> all = new java.util.ArrayList<>(players.values());
            var kept = callback instanceof PlayerOrderedLoadingCallback ordered ? ordered.playerTicketsLoaded(players, world) : players;
            give(callback, all, kept == null ? null : new java.util.ArrayList<>(kept.values()), world);
        }
    }

    private static void give(LoadingCallback callback, java.util.List<Ticket> all, java.util.List<Ticket> kept, World world) {
        if (kept == null) kept = all;
        for (Ticket t : all) if (!kept.contains(t)) releaseTicket(t);
        callback.ticketsLoaded(kept, world);
    }

    public interface LoadingCallback {
        void ticketsLoaded(java.util.List<Ticket> tickets, World world);
    }

    public interface OrderedLoadingCallback extends LoadingCallback {
        java.util.List<Ticket> ticketsLoaded(java.util.List<Ticket> tickets, World world, int maxTicketCount);
    }

    public interface PlayerOrderedLoadingCallback extends LoadingCallback {
        com.google.common.collect.ListMultimap<String, Ticket> playerTicketsLoaded(com.google.common.collect.ListMultimap<String, Ticket> tickets, World world);
    }

    public enum Type {
        NORMAL, ENTITY
    }

    public static class Ticket {
        private final String modId;
        private final Type ticketType;
        private final LinkedHashSet<ChunkCoordIntPair> requestedChunks = new LinkedHashSet<>();
        private final NBTTagCompound modData = new NBTTagCompound();
        public final World world;
        private int maxDepth;
        private String player;
        private Entity entity;
        /** The owner of this ticket's chunks in NeoForge's forced chunk manager. */
        final java.util.UUID id = java.util.UUID.randomUUID();

        Ticket(String modId, Type type, World world) {
            this.modId = modId;
            this.ticketType = type;
            this.world = world;
            this.maxDepth = getMaxChunkDepthFor(modId);
        }

        Ticket(String modId, Type type, World world, String player) {
            this(modId, type, world);
            this.player = player;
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

        public void bindEntity(Entity entity) {
            if (ticketType != Type.ENTITY) throw new RuntimeException("Cannot bind an entity to a non-entity ticket");
            this.entity = entity;
        }

        public NBTTagCompound getModData() {
            return modData;
        }

        public Entity getEntity() {
            return entity;
        }

        public boolean isPlayerTicket() {
            return player != null;
        }

        public String getPlayerName() {
            return player;
        }

        public String getModId() {
            return modId;
        }

        public Type getType() {
            return ticketType;
        }

        public ImmutableSet<ChunkCoordIntPair> getChunkList() {
            return ImmutableSet.copyOf(requestedChunks);
        }
    }

    public static class ForceChunkEvent extends legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event {
        public final Ticket ticket;
        public final ChunkCoordIntPair location;

        public ForceChunkEvent(Ticket ticket, ChunkCoordIntPair location) {
            this.ticket = ticket;
            this.location = location;
        }
    }

    public static class UnforceChunkEvent extends legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event {
        public final Ticket ticket;
        public final ChunkCoordIntPair location;

        public UnforceChunkEvent(Ticket ticket, ChunkCoordIntPair location) {
            this.ticket = ticket;
            this.location = location;
        }
    }

    public static synchronized Configuration getConfig() {
        if (config == null) {
            config = new Configuration(new File(Loader.instance().getConfigDir(), "forgeChunkLoading.cfg"), true);
            config.get("defaults", "maximumTicketCount", 200);
            config.get("defaults", "maximumChunksPerTicket", 25);
            config.get("defaults", "playerTicketCount", 500);
            config.get("defaults", "dormantChunkCacheSize", 0);
            config.save();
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

    public static legacyconnector.v1_7_10.net.minecraftforge.common.config.ConfigCategory getDefaultsCategory() {
        return getConfig().getCategory("defaults");
    }

    /** The category of a mod's own chunk loading limits, or null for an object that is no mod. */
    public static legacyconnector.v1_7_10.net.minecraftforge.common.config.ConfigCategory getConfigFor(Object mod) {
        var container = legacyconnector.v1_7_10.cpw.mods.fml.common.FMLCommonHandler.instance().findContainerFor(mod);
        return container == null ? null : getConfig().getCategory(container.getModId());
    }

    public static void addConfigProperty(Object mod, String propertyName, String value, legacyconnector.v1_7_10.net.minecraftforge.common.config.Property.Type type) {
        var category = getConfigFor(mod);
        if (category != null) category.put(propertyName, new legacyconnector.v1_7_10.net.minecraftforge.common.config.Property(propertyName, value, type));
    }

    public static int getMaxTicketLengthFor(String modId) {
        if (overridesEnabled && ticketConstraints.containsKey(modId)) return ticketConstraints.get(modId);
        return getConfig().hasCategory(modId) ? getConfig().get(modId, "maximumTicketCount", 200).getInt()
                : getConfig().get("defaults", "maximumTicketCount", 200).getInt();
    }

    public static int getMaxChunkDepthFor(String modId) {
        if (overridesEnabled && chunkConstraints.containsKey(modId)) return chunkConstraints.get(modId);
        return getConfig().hasCategory(modId) ? getConfig().get(modId, "maximumChunksPerTicket", 25).getInt()
                : getConfig().get("defaults", "maximumChunksPerTicket", 25).getInt();
    }

    /** How many more tickets may be made for the player: the maximum minus the player's tickets that hold chunks. */
    public static int ticketCountAvailableFor(String player) {
        Set<Ticket> held = new java.util.HashSet<>();
        for (var forced : FORCED.values()) {
            synchronized (forced) {
                for (Ticket t : forced.values()) if (t.isPlayerTicket() && t.getPlayerName().equals(player)) held.add(t);
            }
        }
        return getConfig().get("defaults", "playerTicketCount", 500).getInt() - held.size();
    }

    /** How many more tickets the mod may request in this world: its maximum minus the tickets that currently hold chunks there. */
    public static int ticketCountAvailableFor(Object mod, World world) {
        String id = modId(mod);
        if (id == null) return 0;
        int used = 0;
        if (world != null && world.mcc$fullLevel() instanceof ServerLevel level) {
            SetMultimap<ChunkCoordIntPair, Ticket> forced = FORCED.get(level);
            if (forced != null) {
                Set<Ticket> tickets = new java.util.HashSet<>();
                synchronized (forced) {
                    for (Ticket t : forced.values()) if (id.equals(t.getModId())) tickets.add(t);
                }
                used = tickets.size();
            }
        }
        return Math.max(0, getMaxTicketLengthFor(id) - used);
    }

    public static boolean savedWorldHasForcedChunkTickets(World world) {
        return false;
    }

    public static void setForcedChunkLoadingCallback(Object mod, LoadingCallback callback) {
        String id = modId(mod);
        if (id == null || callback == null) return;
        CALLBACKS.put(id, callback);
        org.kylebeep.legacyconnector.core.SavedTickets.owner(VERSION, id);
    }

    public static Ticket requestTicket(Object mod, World world, Type type) {
        String id = modId(mod);
        if (id == null || !CALLBACKS.containsKey(id)) return null; // Forge refuses mods without a callback
        return new Ticket(id, type, world);
    }

    public static Ticket requestPlayerTicket(Object mod, String player, World world, Type type) {
        String id = modId(mod);
        if (id == null) return null;
        return new Ticket(id, type, world, player);
    }

    public static void releaseTicket(Ticket ticket) {
        if (ticket == null) return;
        for (ChunkCoordIntPair c : Set.copyOf(ticket.requestedChunks)) unforceChunk(ticket, c);
    }

    public static void forceChunk(Ticket ticket, ChunkCoordIntPair chunk) {
        if (ticket == null || chunk == null || !(ticket.world.mcc$fullLevel() instanceof ServerLevel level)) return;
        if (ticket.requestedChunks.contains(chunk)) return;
        ticket.requestedChunks.add(chunk);
        SetMultimap<ChunkCoordIntPair, Ticket> forced = FORCED.computeIfAbsent(level, l -> LinkedHashMultimap.create());
        synchronized (forced) {
            forced.put(chunk, ticket);
        }
        org.kylebeep.legacyconnector.core.LegacyChunkLoading.force(level, ticket.id, chunk.chunkXPos, chunk.chunkZPos, true);
        markDirty(level);
        // after the chunk is recorded: a handler may release it again
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new ForceChunkEvent(ticket, chunk));
        // Over the depth limit, the oldest chunk is released (Forge's behaviour).
        if (ticket.maxDepth > 0 && ticket.requestedChunks.size() > ticket.maxDepth) {
            unforceChunk(ticket, ticket.requestedChunks.iterator().next());
        }
    }

    /**
     * {@link ServerLevel#setChunkForced} without its synchronous load: the chunk joins the level's forced chunks (saved, kept loaded by a
     * forced ticket) and loads through the chunk system like any forced chunk. 1.7.10's forceChunk only recorded the chunk as well; the
     * vanilla method loads (and generates) it on the server thread, so a mod forcing a run of fresh chunks from its tick handler (Alfheim's
     * floating islands, when its dimension first generates) held the server for seconds and let the watchdog kill it.
     */
    public static void mcc$setForced(ServerLevel level, int x, int z, boolean add) {
        var data = level.getDataStorage().computeIfAbsent(net.minecraft.world.level.ForcedChunksSavedData.factory(), "chunks");
        var pos = new net.minecraft.world.level.ChunkPos(x, z);
        boolean changed = add ? data.getChunks().add(pos.toLong()) : data.getChunks().remove(pos.toLong());
        if (!changed) return;
        data.setDirty(true);
        level.getChunkSource().updateChunkForced(pos, add);
    }

    public static void reorderChunk(Ticket ticket, ChunkCoordIntPair chunk) {
        if (ticket == null || !ticket.requestedChunks.remove(chunk)) return;
        ticket.requestedChunks.add(chunk);
    }

    public static void unforceChunk(Ticket ticket, ChunkCoordIntPair chunk) {
        if (ticket == null || chunk == null || !ticket.requestedChunks.remove(chunk)) return;
        if (!(ticket.world.mcc$fullLevel() instanceof ServerLevel level)) return;
        SetMultimap<ChunkCoordIntPair, Ticket> forced = FORCED.get(level);
        if (forced != null) {
            synchronized (forced) {
                forced.remove(chunk, ticket);
            }
        }
        // the chunk stays loaded while another ticket holds it: each ticket is its own owner of the native forced chunk
        org.kylebeep.legacyconnector.core.LegacyChunkLoading.force(level, ticket.id, chunk.chunkXPos, chunk.chunkZPos, false);
        markDirty(level);
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new UnforceChunkEvent(ticket, chunk));
    }

    public static ImmutableSetMultimap<ChunkCoordIntPair, Ticket> getPersistentChunksFor(World world) {
        if (world == null || !(world.mcc$fullLevel() instanceof ServerLevel level)) return ImmutableSetMultimap.of();
        SetMultimap<ChunkCoordIntPair, Ticket> forced = FORCED.get(level);
        if (forced == null) return ImmutableSetMultimap.of();
        synchronized (forced) {
            return ImmutableSetMultimap.copyOf(forced);
        }
    }

    private static String modId(Object mod) {
        if (mod == null) return null;
        for (ModContainer c : Loader.instance().getActiveModList()) {
            if (c.getMod() == mod) return c.getModId();
        }
        return null;
    }
}
