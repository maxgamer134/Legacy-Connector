package legacyconnector.v1_20_1.net.minecraftforge.common.world;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.common.world.chunk.TicketSet;

/**
 * Forge 1.20.1's {@code ForgeChunkManager} over NeoForge's {@link TicketController}: one controller per mod id (registered when
 * {@link RegisterTicketControllersEvent} fires, for every 1.20.1 mod), whose validation callback is the one the mod set with
 * {@link #setForcedChunkLoadingCallback}. A request for a mod whose controller is not registered (it came too late, or the mod id is unknown) falls back to
 * the vanilla forced chunk of the level.
 */
public final class ForgeChunkManager {
    private static final Map<String, TicketController> CONTROLLERS = new ConcurrentHashMap<>();
    private static final Map<String, LoadingValidationCallback> CALLBACKS = new ConcurrentHashMap<>();

    private ForgeChunkManager() {
    }

    /** The 1.20.1 validation callback: the mod removes tickets it no longer wants when a level loads. */
    @FunctionalInterface
    public interface LoadingValidationCallback {
        void validateTickets(ServerLevel level, TicketHelper ticketHelper);
    }

    /** The tickets of one mod in one level, as 1.20.1 showed them: per owner a pair of (non ticking, ticking) chunk position sets. */
    public static final class TicketHelper {
        private final net.neoforged.neoforge.common.world.chunk.TicketHelper helper;

        TicketHelper(net.neoforged.neoforge.common.world.chunk.TicketHelper helper) {
            this.helper = helper;
        }

        public Map<BlockPos, Pair<LongSet, LongSet>> getBlockTickets() {
            Map<BlockPos, Pair<LongSet, LongSet>> out = new HashMap<>();
            for (Map.Entry<BlockPos, TicketSet> e : helper.getBlockTickets().entrySet()) out.put(e.getKey(), Pair.of(e.getValue().nonTicking(), e.getValue().ticking()));
            return out;
        }

        public Map<UUID, Pair<LongSet, LongSet>> getEntityTickets() {
            Map<UUID, Pair<LongSet, LongSet>> out = new HashMap<>();
            for (Map.Entry<UUID, TicketSet> e : helper.getEntityTickets().entrySet()) out.put(e.getKey(), Pair.of(e.getValue().nonTicking(), e.getValue().ticking()));
            return out;
        }

        public void removeAllTickets(BlockPos owner) {
            helper.removeAllTickets(owner);
        }

        public void removeAllTickets(UUID owner) {
            helper.removeAllTickets(owner);
        }

        public void removeTicket(BlockPos owner, long chunk, boolean ticking) {
            helper.removeTicket(owner, chunk, ticking);
        }

        public void removeTicket(UUID owner, long chunk, boolean ticking) {
            helper.removeTicket(owner, chunk, ticking);
        }
    }

    /** The owner of a ticket: a mod and its block position or entity id. */
    public static class TicketOwner<T extends Comparable<? super T>> implements Comparable<TicketOwner<T>> {
        /** NeoForge's own, of a class it keeps to itself; comparable with its kind. */
        private final Object owner;

        private TicketOwner(Object owner) {
            this.owner = owner;
        }

        @Override
        @SuppressWarnings("unchecked")
        public int compareTo(TicketOwner<T> other) {
            return ((Comparable<Object>) owner).compareTo(other.owner);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof TicketOwner<?> other && owner.equals(other.owner);
        }

        @Override
        public int hashCode() {
            return owner.hashCode();
        }
    }

    /** What {@code ForcedChunksSavedData.getBlockForcedChunks()} and {@code getEntityForcedChunks()} answer: the forced chunks of a level per owner. */
    public static class TicketTracker<T extends Comparable<? super T>> {
        private final ForcedChunkManager.TicketTracker<T> tracker;

        public TicketTracker() {
            this(new ForcedChunkManager.TicketTracker<>());
        }

        private TicketTracker(ForcedChunkManager.TicketTracker<T> tracker) {
            this.tracker = tracker;
        }

        /** NeoForge's tracker as 1.20.1 showed it. */
        public static <T extends Comparable<? super T>> TicketTracker<T> mcc$of(ForcedChunkManager.TicketTracker<T> tracker) {
            return new TicketTracker<>(tracker);
        }

        public Map<TicketOwner<T>, LongSet> getChunks() {
            return owned(tracker.getChunks());
        }

        public Map<TicketOwner<T>, LongSet> getTickingChunks() {
            return owned(tracker.getTickingChunks());
        }

        public boolean isEmpty() {
            return tracker.isEmpty();
        }

        private static <T extends Comparable<? super T>> Map<TicketOwner<T>, LongSet> owned(Map<?, LongSet> chunks) {
            Map<TicketOwner<T>, LongSet> out = new HashMap<>();
            chunks.forEach((owner, held) -> out.put(new TicketOwner<>(owner), held));
            return java.util.Collections.unmodifiableMap(out);
        }
    }

    public static void setForcedChunkLoadingCallback(String modId, LoadingValidationCallback callback) {
        CALLBACKS.put(modId, callback);
    }

    /** Mod bus listener: a controller for each 1.20.1 mod id. */
    public static void registerControllers(RegisterTicketControllersEvent event, Iterable<String> modIds) {
        for (String id : modIds) {
            TicketController c = new TicketController(ResourceLocation.fromNamespaceAndPath(id, "legacy_chunks"), (level, helper) -> {
                LoadingValidationCallback cb = CALLBACKS.get(id);
                if (cb != null) cb.validateTickets(level, new TicketHelper(helper));
            });
            event.register(c);
            CONTROLLERS.put(id, c);
        }
    }

    public static boolean forceChunk(ServerLevel level, String modId, BlockPos owner, int chunkX, int chunkZ, boolean add, boolean ticking) {
        TicketController c = CONTROLLERS.get(modId);
        if (c != null) return c.forceChunk(level, owner, chunkX, chunkZ, add, ticking);
        return loaded(modId) && level.setChunkForced(chunkX, chunkZ, add);
    }

    public static boolean forceChunk(ServerLevel level, String modId, Entity owner, int chunkX, int chunkZ, boolean add, boolean ticking) {
        TicketController c = CONTROLLERS.get(modId);
        if (c != null) return c.forceChunk(level, owner, chunkX, chunkZ, add, ticking);
        return loaded(modId) && level.setChunkForced(chunkX, chunkZ, add);
    }

    public static boolean forceChunk(ServerLevel level, String modId, UUID owner, int chunkX, int chunkZ, boolean add, boolean ticking) {
        TicketController c = CONTROLLERS.get(modId);
        if (c != null) return c.forceChunk(level, owner, chunkX, chunkZ, add, ticking);
        return loaded(modId) && level.setChunkForced(chunkX, chunkZ, add);
    }

    /** Forge forced nothing for a mod that is not there. */
    private static boolean loaded(String modId) {
        net.neoforged.fml.ModList mods = net.neoforged.fml.ModList.get();
        if (mods != null && mods.isLoaded(modId)) return true;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Forge1201").warn("A mod attempted to force a chunk for an unloaded mod of id: {}", modId);
        return false;
    }

    /** Whether any chunk of the level is force loaded, by a command or a mod's ticket. */
    public static boolean hasForcedChunks(ServerLevel level) {
        var data = level.getDataStorage().get(net.minecraft.world.level.ForcedChunksSavedData.factory(), "chunks");
        return data != null && (!data.getChunks().isEmpty() || !data.getBlockForcedChunks().isEmpty() || !data.getEntityForcedChunks().isEmpty());
    }
}
