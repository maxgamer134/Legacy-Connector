package legacyconnector.v1_7_10.net.minecraft.entity;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;
import legacyconnector.v1_7_10.net.minecraft.util.IntHashMap;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * A world's entity tracker. The modern server tracks entities itself (the chunk map knows which players see an entity), so this
 * answers who tracks an entity and sends legacy packets to them; starting or updating tracking is the modern server's job.
 */
public class EntityTracker {
    public final World mcc$world;
    public IntHashMap trackedEntityIDs;
    /** 1.7.10's set of the tracker entries, one per tracked entity: a view of what the modern tracker tracks in this level. */
    public java.util.Set trackedEntities;

    /** 1.7.10's constructor takes the server world. */
    public EntityTracker(legacyconnector.v1_7_10.net.minecraft.world.WorldServer world) {
        this((World) world);
    }

    public EntityTracker(World world) {
        this.mcc$world = world;
        final Map<Integer, EntityTrackerEntry> entries = new HashMap<>();
        this.trackedEntityIDs = new IntHashMap() {
            @Override
            public Object lookup(int id) {
                Entity live = mcc$world.getEntityByID(id);
                final Entity entity = live != null ? live : mcc$recentlyRemoved(id);
                return entity == null ? null : entries.computeIfAbsent(id, k -> new EntityTrackerEntry(entity));
            }
        };
        this.trackedEntities = mcc$entriesOf(() -> {
            if (!(mcc$world.mcc$liveLevel() instanceof ServerLevel level)) return java.util.List.of();
            java.util.List<Integer> ids = new java.util.ArrayList<>(level.getChunkSource().chunkMap.entityMap.keySet());
            entries.keySet().retainAll(new java.util.HashSet<>(ids)); // entities no longer tracked are let go
            return ids;
        }, id -> (EntityTrackerEntry) this.trackedEntityIDs.lookup(id));
    }

    /** A set that asks for the ids anew each time and iterates a snapshot, so a caller may start or stop tracking while it loops. */
    static <T> Set<T> mcc$entriesOf(java.util.function.Supplier<java.util.List<Integer>> ids, java.util.function.IntFunction<T> entry) {
        return new java.util.AbstractSet<T>() {
            /** What a mod put in itself, as 1.7.10's plain set took it. */
            private final Set<T> added = new java.util.LinkedHashSet<>();

            @Override
            public boolean add(T own) {
                return !contains(own) && added.add(own);
            }

            @Override
            public boolean remove(Object own) {
                return added.remove(own);
            }

            private java.util.List<T> snapshot() {
                java.util.List<T> out = new java.util.ArrayList<>();
                for (int id : ids.get()) {
                    T e = entry.apply(id);
                    if (e != null) out.add(e);
                }
                for (T own : added) if (!out.contains(own)) out.add(own);
                return out;
            }

            @Override
            public java.util.Iterator<T> iterator() {
                var all = snapshot().iterator();
                return new java.util.Iterator<T>() {
                    private T last;

                    @Override
                    public boolean hasNext() {
                        return all.hasNext();
                    }

                    @Override
                    public T next() {
                        return last = all.next();
                    }

                    /** What a mod added goes; what the modern tracker tracks stays its own. */
                    @Override
                    public void remove() {
                        all.remove();
                        added.remove(last);
                    }
                };
            }

            @Override
            public int size() {
                return snapshot().size();
            }
        };
    }

    // 1.7.10 keeps a dead entity in the world (and its tracker entry) until the end of that tick; the modern level drops it from its lookup
    // at once. Code that kills an entity and then asks the tracker for it in the same tick (HBM's bullets: an explosion kills the bullet,
    // then the bullet's own setDead sends a teleport packet through the entry) would find nothing and throw.
    private static final Map<Integer, Entity> REMOVED = new HashMap<>();
    private static long removedTime = Long.MIN_VALUE;

    static {
        // the entities of a stopped server must not be found again by id in the next world of the session (their level's game time is frozen at removedTime)
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            synchronized (EntityTracker.class) {
                REMOVED.clear();
                removedTime = Long.MIN_VALUE;
            }
        });
    }

    /** A hosted legacy entity is being removed from its level: remembers it for the rest of this game tick. */
    public static synchronized void mcc$noteRemoved(Entity legacy, net.minecraft.world.level.Level level) {
        if (legacy == null || level == null || level.isClientSide()) return;
        long now = level.getGameTime();
        if (now != removedTime) {
            REMOVED.clear();
            removedTime = now;
        }
        REMOVED.put(legacy.getEntityId(), legacy);
    }

    private static synchronized Entity mcc$recentlyRemoved(int id) {
        Entity e = REMOVED.get(id);
        return e != null && e.mcc$entity != null && e.mcc$entity.level().getGameTime() == removedTime ? e : null;
    }

    /** The players the modern server currently sends this entity to (not the entity itself). */
    public static Set<EntityPlayerMP> mcc$trackingPlayers(Entity entity) {
        Set<EntityPlayerMP> out = new LinkedHashSet<>();
        for (net.minecraft.server.network.ServerPlayerConnection watcher : new java.util.ArrayList<>(mcc$watching(entity))) {
            if (EntityBridge.wrap(watcher.getPlayer()) instanceof EntityPlayerMP mp) out.add(mp);
        }
        return out;
    }

    /** The connections the modern tracker sends the entity to: its own set, or an empty one when it does not track the entity (here). */
    static Set<net.minecraft.server.network.ServerPlayerConnection> mcc$watching(Entity entity) {
        if (entity == null || entity.mcc$entity == null || !(entity.mcc$entity.level() instanceof ServerLevel level)) return new LinkedHashSet<>();
        // while this thread generates a chunk nobody sees an entity made there yet, and the level's player lists are the server thread's
        World world = Entity.mcc$get$worldObj(entity);
        if (world != null && world.mcc$levelObject() != null && world.mcc$liveLevel() == null) return new LinkedHashSet<>();
        // what ChunkMap.getPlayersWatching answers, which NeoForge has only in later 21.1 builds
        var tracked = level.getChunkSource().chunkMap.entityMap.get(entity.mcc$entity.getId());
        return tracked == null ? new LinkedHashSet<>() : tracked.seenBy;
    }

    /** Sends a legacy packet to one player (custom channels, tile entity updates and vanilla packets the shim knows). */
    static void mcc$send(EntityPlayerMP player, Packet packet) {
        if (player != null && packet != null) new legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer(player).sendPacket(packet);
    }

    /** Forge: the players tracking the entity. */
    public Set<EntityPlayer> getTrackingPlayers(Entity entity) {
        return new LinkedHashSet<>(mcc$trackingPlayers(entity));
    }

    /** Sends the packet to every player tracking the entity. */
    public void sendToAllTrackingEntity(Entity entity, Packet packet) {
        for (EntityPlayerMP p : mcc$trackingPlayers(entity)) mcc$send(p, packet);
    }

    /** Sends the packet to every player tracking the entity, and to the entity when it is a player. */
    public void func_151248_b(Entity entity, Packet packet) {
        sendToAllTrackingEntity(entity, packet);
        if (entity instanceof EntityPlayerMP self) mcc$send(self, packet);
    }

    /** Runs one tracking update; the modern server updates tracking every tick by itself. */
    public void updateTrackedEntities() {
    }

    /** Sends the entities of a chunk that came into range to the player; the modern server does it for every watched chunk by itself. */
    public void func_85172_a(EntityPlayerMP player, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk) {
    }

    /** The game tracks its entities itself; a coremod's hook at the head of this hears of each of them, and of a mod's own call. */
    public void addEntityToTracker(Entity entity) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.TRACKED.listed()) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.tracked(this, entity);
    }

    public void addEntityToTracker(Entity entity, int range, int frequency) {
    }

    public void addEntityToTracker(Entity entity, int range, int frequency, boolean velocityUpdates) {
    }

    public void removeEntityFromAllTrackingPlayers(Entity entity) {
    }

    public void removePlayerFromTrackers(EntityPlayerMP player) {
    }
}
