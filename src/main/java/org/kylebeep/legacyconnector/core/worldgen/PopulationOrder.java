package org.kylebeep.legacyconnector.core.worldgen;

import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkDependencies;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Populates the chunks of a dimension a 1.12.2 or 1.7.10 mod makes in the order its game did, where the land allows it.
 *
 * <p>What a chunk gets depends on what already stands beside it: a structure that belongs to a biome is built by the first chunk that can hold it, a tree
 * finds its place taken. Those games went chunk by chunk, nearest to the player first, so one seed and one way there gave one world. Here worker threads reach the
 * features step in an order that differs from run to run. So before a chunk is populated, the chunks close by that the old game would have populated earlier are
 * populated first, if their terrain and that of their neighbours stands. Nothing is waited for and no chunk is asked for: a neighbour that is not that far
 * yet is passed over, and its own features step does the work later as before.
 */
public final class PopulationOrder {
    private PopulationOrder() {}

    /** So many chunks around the populated one are looked at. A row of equally far chunks is entered from its middle, most neighbours decide within three. */
    static final int REACH = 3;

    /** One chunk's population: everything the features step of the legacy generator does for {@code chunk}, the centre of {@code region}. */
    @FunctionalInterface
    public interface Populate {
        void run(WorldGenRegion region, ChunkAccess chunk);
    }

    /** Whose order of making chunks counts. Both made the chunk nearest to the player first; they differ in what they measured and in how equals follow. */
    public enum Game {
        /** The player chunk map sorted by the distance of a chunk's middle to the player; equals stayed in the order of x, then z. */
        V1_12_2 {
            @Override
            int compare(double px, double pz, int ax, int az, int bx, int bz) {
                int c = Double.compare(RegionChunks.distance(px, pz, ax, az), RegionChunks.distance(px, pz, bx, bz));
                if (c == 0) c = Integer.compare(ax, bx);
                return c != 0 ? c : Integer.compare(az, bz);
            }
        },
        /** Forge's ChunkCoordComparator: the distance in chunks; of equals those in -x first, there the larger z first, elsewhere the smaller. */
        V1_7_10 {
            @Override
            int compare(double px, double pz, int ax, int az, int bx, int bz) {
                int x = (int) px >> 4, z = (int) pz >> 4;
                ax -= x;
                az -= z;
                bx -= x;
                bz -= z;
                int c = Integer.compare(ax * ax + az * az, bx * bx + bz * bz);
                if (c != 0) return c;
                if (ax < 0) return bx < 0 ? Integer.compare(bz, az) : -1;
                return bx < 0 ? 1 : Integer.compare(az, bz);
            }
        };

        /** Whether chunk a was made before (negative) or after chunk b for a player at (px, pz). */
        abstract int compare(double px, double pz, int ax, int az, int bx, int bz);
    }

    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "legacyconnector");
    /** Kept with a chunk that was populated ahead of its own features step: a world saved and closed in between must not populate it again. */
    private static final Supplier<AttachmentType<Boolean>> AHEAD = TYPES.register("populated_ahead",
            () -> AttachmentType.builder(() -> Boolean.FALSE).serialize(com.mojang.serialization.Codec.BOOL).build());

    public static void register(IEventBus bus) {
        LatePopulation.register(TYPES);
        OwnLand.register(TYPES);
        NetherAdditions.register(TYPES);
        RefusedAnimals.register(TYPES);
        org.kylebeep.legacyconnector.core.original.OriginalKept.register(TYPES);
        org.kylebeep.legacyconnector.core.original.ShippedSave.register(TYPES);
        TYPES.register(bus);
    }

    private static final Map<Object, ReentrantLock> LOCKS = Collections.synchronizedMap(new WeakHashMap<>());

    /** Counters for diagnostics: chunks populated ahead of their step, and earlier chunks passed over because the land was not there yet. */
    public static final AtomicLong AHEAD_COUNT = new AtomicLong(), PASSED_OVER = new AtomicLong();

    /**
     * Populates {@code chunk}, before it the close chunks the game had populated earlier. {@code generator} is the generator the chunks belong to: one
     * population at a time, as there. When the chunk was populated ahead already, {@code late} runs instead, in the same turn: it writes into the chunk, and
     * so may the population of a chunk close by that another worker is at.
     */
    public static void populate(Object generator, Game game, WorldGenRegion region, ChunkAccess chunk, Populate body, Runnable late) {
        populate(generator, game, region, chunk, body, late, populated -> { });
    }

    /** The same; {@code after} runs when all that is done, still in this generator's turn, with the chunks that were populated just now. */
    public static void populate(Object generator, Game game, WorldGenRegion region, ChunkAccess chunk, Populate body, Runnable late,
            java.util.function.Consumer<List<ChunkPos>> after) {
        ReentrantLock lock = LOCKS.computeIfAbsent(generator, k -> new ReentrantLock());
        ChunkPos at = chunk.getPos();
        try (var turn = GenerationTurns.turn(lock, region.getLevel(), at.x, at.z)) {
            lock.lock();
            try {
                // the step did this before it came here, while another worker may have put blocks into this chunk from a chunk close by; now none can
                Heightmap.primeHeightmaps(chunk, ChunkStatus.FULL.heightmapsAfter());
                if (done(chunk)) {
                    if (chunk.hasData(AHEAD)) chunk.removeData(AHEAD); // its own step is here
                    late.run();
                    after.accept(List.of());
                    return;
                }
                List<ChunkPos> populated = new ArrayList<>();
                for (ChunkAccess earlier : earlier(game, region, at)) {
                    WorldGenRegion own = regionAround(region, earlier);
                    Heightmap.primeHeightmaps(earlier, ChunkStatus.FULL.heightmapsAfter()); // as the features step does for its own chunk
                    earlier.setData(AHEAD, Boolean.TRUE);
                    ChunkMarks.setPopulated(earlier);
                    AHEAD_COUNT.incrementAndGet();
                    body.run(own, earlier);
                    populated.add(earlier.getPos());
                }
                ChunkMarks.setPopulated(chunk);
                body.run(region, chunk);
                populated.add(at);
                after.accept(populated);
            } finally {
                lock.unlock();
            }
        }
    }

    /** Whether a chunk's population is over, in this run of the game or an earlier one. */
    static boolean populated(ChunkAccess chunk) {
        return chunk != null && (done(chunk) || chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES));
    }

    private static boolean done(ChunkAccess chunk) {
        return ChunkMarks.populated(chunk) || chunk.hasData(AHEAD);
    }

    private static List<ChunkAccess> earlier(Game game, WorldGenRegion region, ChunkPos at) {
        double[] player = RegionChunks.nearestPlayer(region.getLevel(), at.getMiddleBlockX(), at.getMiddleBlockZ());
        if (player == null) return List.of(); // the order comes from a player
        int view = region.getLevel().getServer().getPlayerList().getViewDistance();
        List<ChunkAccess> out = new ArrayList<>();
        for (ChunkPos p : earlier(game, player[0], player[1], view, at.x, at.z)) {
            ChunkAccess chunk = chunkAt(region, p.x, p.z);
            if (chunk == null) {
                PASSED_OVER.incrementAndGet();
                continue;
            }
            if (chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES) || done(chunk)) continue;
            if (neighboursStand(region, p.x, p.z)) out.add(chunk);
            else PASSED_OVER.incrementAndGet();
        }
        return out;
    }

    /** The chunks within {@link #REACH} of (x, z) that the game populated before it for a player at (px, pz) with this view distance, first one first. */
    static List<ChunkPos> earlier(Game game, double px, double pz, int view, int x, int z) {
        List<Turn> turns = new ArrayList<>();
        Turn own = Turn.of(game, px, pz, x, z);
        boolean seen = own.inView(px, pz, view);
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                if (dx == 0 && dz == 0) continue;
                Turn other = Turn.of(game, px, pz, x + dx, z + dz);
                // a chunk at the edge of the view that the game left without a population comes after all others
                if (other.inView(px, pz, view) && (!seen || other.compare(own, game, px, pz) < 0)) turns.add(other);
            }
        }
        turns.sort((a, b) -> a.compare(b, game, px, pz));
        List<ChunkPos> out = new ArrayList<>(turns.size());
        for (Turn t : turns) out.add(new ChunkPos(t.x, t.z));
        return out;
    }

    /**
     * When a chunk was populated: as the last of its 2x2 chunks (itself and those in +x and +z) was made. One new chunk populated itself first, then the
     * chunk in -x, the one in -z and the one in both.
     */
    record Turn(int x, int z, int lastX, int lastZ) {
        static Turn of(Game game, double px, double pz, int x, int z) {
            int lastX = x, lastZ = z;
            for (int i = 1; i < 4; i++) {
                int nx = x + (i & 1), nz = z + (i >> 1);
                if (game.compare(px, pz, lastX, lastZ, nx, nz) < 0) {
                    lastX = nx;
                    lastZ = nz;
                }
            }
            return new Turn(x, z, lastX, lastZ);
        }

        /** Whether all four chunks were made, so whether this one was populated at all. */
        boolean inView(double px, double pz, int view) {
            int playerX = (int) Math.floor(px) >> 4, playerZ = (int) Math.floor(pz) >> 4;
            return x >= playerX - view && x + 1 <= playerX + view && z >= playerZ - view && z + 1 <= playerZ + view;
        }

        private int inner() {
            return lastX - x + 2 * (lastZ - z);
        }

        int compare(Turn o, Game game, double px, double pz) {
            int c = game.compare(px, pz, lastX, lastZ, o.lastX, o.lastZ);
            return c != 0 ? c : Integer.compare(inner(), o.inner());
        }
    }

    /** The chunk with its terrain, or null: not there, or not that far. */
    private static ChunkAccess chunkAt(WorldGenRegion region, int x, int z) {
        if (region.getCenter().getChessboardDistance(x, z) >= region.generatingStep.directDependencies().size()) return null;
        try {
            var holder = region.cache.get(x, z);
            return holder == null ? null : holder.getChunkIfPresentUnchecked(ChunkStatus.CARVERS);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static boolean neighboursStand(WorldGenRegion region, int x, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (chunkAt(region, x + dx, z + dz) == null) return false;
            }
        }
        return true;
    }

    /** The region the chunk's own features step would get, as far as the chunks this step holds reach. */
    private static WorldGenRegion regionAround(WorldGenRegion region, ChunkAccess chunk) {
        return new WorldGenRegion(region.getLevel(), region.cache, stepAround(region, chunk), chunk);
    }

    static ChunkStep stepAround(WorldGenRegion region, ChunkAccess chunk) {
        ChunkStep step = region.generatingStep;
        ImmutableList<ChunkStatus> all = step.directDependencies().asList();
        int held = all.size() - region.getCenter().getChessboardDistance(chunk.getPos().x, chunk.getPos().z);
        return new ChunkStep(step.targetStatus(), new ChunkDependencies(all.subList(0, held)), step.accumulatedDependencies(), step.blockStateWriteRadius(), step.task());
    }
}
