package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Whether a generation region can serve a chunk without throwing.
 *
 * <p>{@code WorldGenRegion.hasChunk} only checks the distance from the region's center. {@code getChunk} also needs the neighbour to have
 * reached the status the current step depends on, and when it has not, it builds a full crash report before it throws. A crash report reads
 * the machine's hardware (on Linux it starts {@code lspci} and {@code lshw}), which takes from a fraction of a second to several seconds. A
 * legacy generator that read such a neighbour on every attempt held the server thread for seconds at a time. This check matches the one
 * {@code getChunk} makes, so callers treat such a chunk as not loaded, the way legacy generators saw a chunk that did not exist yet.
 */
public final class RegionChunks {
    private RegionChunks() {}

    /** True when {@code level.getChunk(cx, cz)} returns a chunk instead of throwing; for a level that is not a generation region, its {@code hasChunk}. */
    public static boolean readable(net.minecraft.world.level.LevelReader level, int cx, int cz) {
        if (level == null) return false;
        if (!(level instanceof WorldGenRegion region)) return level.hasChunk(cx, cz);
        if (!region.hasChunk(cx, cz)) return false;
        try {
            int distance = region.getCenter().getChessboardDistance(cx, cz);
            var dependencies = region.generatingStep.directDependencies();
            if (distance >= dependencies.size()) return false;
            ChunkStatus required = dependencies.get(distance);
            if (required == null) return false;
            GenerationChunkHolder holder = region.cache.get(cx, cz);
            if (holder != null && holder.getChunkIfPresentUnchecked(required) != null) return true;
            return preview(region) && previewed(region, cx, cz);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Whether a chunk the region can read has land yet. The step keeps chunks farther off that have only got their structure starts: those are empty. */
    public static boolean hasLand(WorldGenRegion region, int cx, int cz) {
        if (!readable(region, cx, cz)) return false;
        if (preview(region)) return true;
        var dependencies = region.generatingStep.directDependencies();
        ChunkStatus required = dependencies.get(region.getCenter().getChessboardDistance(cx, cz));
        if (required.isOrAfter(ChunkStatus.NOISE)) return true;
        var chunk = region.cache.get(cx, cz).getChunkIfPresentUnchecked(required);
        return chunk != null && chunk.getPersistedStatus().isOrAfter(ChunkStatus.NOISE);
    }

    /**
     * The level's own chunk where the region had one and the game has let go of it, or null. That happens only after the region's step: while it runs the
     * game holds every chunk the step depends on. A mod may keep the world its generator was handed and read it later from a thread of its own (Mystcraft
     * profiles the chunks it generated), where 1.7.10 and 1.12 had the live world. Read as {@link org.kylebeep.legacyconnector.core.ReadyChunks#now}, without waiting.
     */
    public static net.minecraft.world.level.chunk.LevelChunk letGo(net.minecraft.world.level.LevelReader level, int cx, int cz) {
        if (!(level instanceof WorldGenRegion region) || !region.hasChunk(cx, cz)) return null;
        try {
            int distance = region.getCenter().getChessboardDistance(cx, cz);
            var dependencies = region.generatingStep.directDependencies();
            ChunkStatus required = distance >= dependencies.size() ? null : dependencies.get(distance);
            GenerationChunkHolder holder = required == null ? null : region.cache.get(cx, cz);
            if (holder == null || holder.getChunkIfPresentUnchecked(required) != null || preview(region) && previewed(region, cx, cz)) return null;
            return org.kylebeep.legacyconnector.core.ReadyChunks.now(region.getLevel(), cx, cz);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Whether a generation step may write into the chunk: one beside the region's centre, and with a population that runs in another chunk's step
     * ({@link LatePopulation}) one that step holds. Blocks for any other chunk wait for it, and what is read there comes from {@code GenerationFarReads}.
     */
    public static boolean writable(WorldGenRegion region, int cx, int cz) {
        return region.getCenter().getChessboardDistance(cx, cz) <= 1 && (!(region instanceof LateRegion late) || late.holds(cx, cz));
    }

    /**
     * Whether the old game populated the region's centre already. The game generates a chunk of an old world again for what lies below its old floor
     * ({@code BelowZeroRetrogen}), up to the step the old game had reached, and refuses blocks above that floor meanwhile. So a chunk that is still being
     * upgraded in its features step had its mods' generators run in the old game: run again they would build over what stands there, fill chests a second
     * time and leave entities. Asked in the chunk's own step: later the mark can be gone ({@code target_status} features).
     */
    public static boolean populatedBefore(net.minecraft.world.level.LevelReader level) {
        ChunkAccess centre = centre(level);
        return centre != null && centre.isUpgrading();
    }

    /** Whether the block lies in old land the region must not change: its centre is being upgraded, which gives it ground below the old floor only. */
    public static boolean oldLand(WorldGenRegion region, int y) {
        ChunkAccess centre = centre(region);
        return centre != null && centre.isUpgrading() && centre.getHeightAccessorForGeneration().isOutsideBuildHeight(y);
    }

    /**
     * {@link #oldLand(WorldGenRegion, int)} for a block past what the running step holds, which would wait for its chunk: also one for a chunk beside the
     * centre that was finished before the centre was made. The chunk's own step dropped such a block; a later step must not bring it after all.
     */
    public static boolean oldLand(WorldGenRegion region, net.minecraft.core.BlockPos pos) {
        return oldLand(region, pos.getY()) || region instanceof LateRegion late && late.stoodBefore(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static ChunkAccess centre(net.minecraft.world.level.LevelReader level) {
        if (!(level instanceof WorldGenRegion region)) return null;
        try {
            var at = region.getCenter();
            return region.getChunk(at.x, at.z, ChunkStatus.EMPTY, false);
        } catch (RuntimeException e) {
            return null; // a preview of another mod without the chunk
        }
    }

    /**
     * Whether the region generates copies that never become the level's chunks: a mod that draws land far away before anyone goes there runs the
     * generator on chunks it keeps itself (Distant Horizons). Such a region is a class of its own over holders without chunks, while the holder of the
     * center has its chunk in every region of the game. Legacy code run on one reads and writes the copies as usual, but nothing of it may reach the
     * level: neither blocks past the region nor the blocks that wait for the level's own chunk.
     */
    public static boolean preview(net.minecraft.world.level.LevelReader level) {
        if (!(level instanceof WorldGenRegion region) || region.getClass() == WorldGenRegion.class) return false;
        try {
            var center = region.getCenter();
            GenerationChunkHolder holder = region.cache.get(center.x, center.z);
            return holder == null || holder.getChunkIfPresentUnchecked(ChunkStatus.EMPTY) == null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Whether an entity a generator spawns belongs to a {@link #preview}. It is given to the copies when it stands in one of them, and that is all: it never
     * joins the level, so nobody may wait for it, take it for one that stands there already, or put it into the level past the copies.
     */
    public static boolean spawnedInPreview(net.minecraft.world.level.LevelAccessor target, net.minecraft.world.entity.Entity entity) {
        if (!(target instanceof WorldGenRegion region) || !preview(region)) return false;
        if (readable(region, entity.getBlockX() >> 4, entity.getBlockZ() >> 4)) region.addFreshEntity(entity);
        return true;
    }

    /** Whether a preview has the chunk with its terrain. It is asked without the wish to load, which it answers with null instead of an error. */
    private static boolean previewed(WorldGenRegion region, int cx, int cz) {
        var chunk = region.getChunk(cx, cz, ChunkStatus.EMPTY, false);
        return chunk != null && chunk.getPersistedStatus().isOrAfter(ChunkStatus.NOISE);
    }

    private static final ThreadLocal<Boolean> PREVIEWING = new ThreadLocal<>();

    /** Whether this thread generates a preview ({@link #preview}), inside {@link #previewing}. */
    public static boolean inPreview() {
        return PREVIEWING.get() != null;
    }

    /** Runs a generation step of {@code level}. When it is a preview, what the step wants to do outside its own chunks is dropped with it. */
    public static void previewing(net.minecraft.world.level.LevelReader level, Runnable step) {
        if (inPreview() || !preview(level)) {
            step.run();
            return;
        }
        PREVIEWING.set(Boolean.TRUE);
        try {
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.dropped(step);
        } finally {
            PREVIEWING.remove();
        }
    }

    /**
     * The ground of a column as an {@link OreSpread.Ground}: the terrain as the noise and the carvers left it, which no feature changes, so every pass of a
     * generator is told the same. Unknown outside a generation region and past its chunks.
     */
    public static int ground(net.minecraft.world.level.LevelReader level, int x, int z) {
        if (!(level instanceof WorldGenRegion region) || !readable(region, x >> 4, z >> 4)) return Integer.MAX_VALUE;
        return region.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, x, z);
    }

    /**
     * Whether a read at these block coordinates would throw because a generation region does not have the chunk. The old games' empty chunk stands for one
     * that is not there: air everywhere, no light, no sky ({@code EmptyChunk} of 1.7.10 and 1.12.2).
     */
    public static boolean outOfReach(net.minecraft.world.level.LevelReader level, int x, int z) {
        return level instanceof WorldGenRegion && !readable(level, x >> 4, z >> 4);
    }

    /**
     * Whether the chunk is loaded in the sense legacy code gives the word: its terrain exists. For a level that is not a generation region
     * this is {@code hasChunk}. A generation region also hands out chunks up to eight away that only know which structures start in them;
     * 1.12 had no such chunk, there a generator saw a chunk with its terrain or none at all. A generator that asks whether everything around a
     * place is loaded before it puts something there (a group of mobs with its distance to the next group) would otherwise never be told no.
     *
     * <p>Only in a dimension a mod's own chunk provider makes ({@link LegacyPopulation}). In the others every chunk in reach counts as loaded: there
     * a generator can run a second time for its deep ores only, and work it had postponed until its neighbours are loaded could fall into that run
     * and be lost (slime islands).
     *
     * <p>The features step guarantees the terrain of the chunks beside the center only. Whether a chunk further out has its terrain depends on how far the
     * other worker threads are, so it is not asked: a generator that tries a place only when all of it is loaded took another way through its random
     * numbers from one run to the next. Further out 1.12's order answers ({@link #madeBefore}), or that the chunk was finished long ago. A read there gets
     * the terrain the chunk will have ({@code GenerationFarReads}).
     */
    public static boolean hasTerrain(net.minecraft.world.level.LevelReader level, int cx, int cz) {
        if (level instanceof WorldGenRegion region && !legacyPopulation(region)) return region.hasChunk(cx, cz);
        if (!readable(level, cx, cz)) return false;
        if (!(level instanceof WorldGenRegion region)) return true;
        var center = region.getCenter();
        if (center.x == cx && center.z == cz) return true;
        if (center.getChessboardDistance(cx, cz) > 1) return finished(region, cx, cz) || orderedBefore(region, cx, cz);
        try {
            GenerationChunkHolder holder = region.cache.get(cx, cz);
            var chunk = holder == null ? null : holder.getChunkIfPresentUnchecked(ChunkStatus.EMPTY);
            return chunk != null && terrainDone(chunk.getPersistedStatus());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Whether 1.7.10 called the chunk loaded while the region's center was populated: a chunk was in its map with its finished terrain or not at all. The
     * center and the chunks beside it have theirs, as the features step asks for it; further out a chunk that is all done counts, whose blocks a read
     * there returns. One that other threads still work on does not: it has no surface or caves yet, or may get them while the generator runs.
     */
    public static boolean madeForPopulation(WorldGenRegion region, int cx, int cz) {
        if (!region.hasChunk(cx, cz)) return false;
        return madeForPopulation(region.getCenter().getChessboardDistance(cx, cz)) || finished(region, cx, cz);
    }

    static boolean madeForPopulation(int distance) {
        return distance <= 1;
    }

    /**
     * Whether 1.12's chunk provider would have had the chunk while a generator populated the region's center. 1.12 made chunks one after another,
     * nearest to the player first, and populated a chunk as soon as the three beside it in +x and +z stood. So those four were loaded, a chunk made
     * before the last of them was, and one made later was not. Here the terrain of a wide area stands before the first chunk of it is populated, and
     * a generator that asks for the chunks around a place (to keep its groups of mobs apart) was told yes where 1.12 said no. A chunk that is all
     * done counts whatever the order says (the player came from there); one that is only populated does not, as worker threads reach some chunks sooner
     * than 1.12 did. Without a player near there is no order: a populated chunk and the four count.
     */
    public static boolean generatedBefore(net.minecraft.world.level.LevelReader level, int cx, int cz) {
        if (!hasTerrain(level, cx, cz)) return false;
        if (!(level instanceof WorldGenRegion region) || !legacyPopulation(region)) return true;
        var center = region.getCenter();
        if (populatedTogether(cx - center.x, cz - center.z) || center.getChessboardDistance(cx, cz) > 1) return true;
        try {
            GenerationChunkHolder holder = region.cache.get(cx, cz);
            var chunk = holder == null ? null : holder.getChunkIfPresentUnchecked(ChunkStatus.EMPTY);
            if (chunk == null) return false;
            if (region.getLevel().players().isEmpty()) return chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES);
        } catch (RuntimeException e) {
            return false;
        }
        return finished(region, cx, cz) || orderedBefore(region, cx, cz);
    }

    /**
     * 1.12.2's {@code World.isChunkGeneratedAt} while a chunk is populated: whether the chunk was made before, in this session or in the save. A
     * generation region has everything within eight chunks, also where nothing but the starts of structures is known. Where old chunk providers make no
     * land that stays the answer to "is it loaded" (see {@link #hasTerrain}); this question is another one. A mod that keeps notes with its chunks asks it
     * to find out whether there are notes to take over, and took the empty ones of a chunk without ground: GregTech's ore veins begin with the height of
     * the land noted there, which was 0, and none was made.
     *
     * <p>A chunk 1.12 would have made earlier (see {@link #generatedBefore}) but nobody has made yet has no notes either, so it does not count. One the
     * mods' generators are done with does, also when the game never finished it (the ring at the edge of what the players saw, or one still on its way to
     * light): 1.12 had no such state, and the notes are saved with it. One whose generators still wait or run has none yet. A preview's neighbours are
     * copies without notes.
     */
    public static boolean madeEarlier(WorldGenRegion region, int cx, int cz) {
        var center = region.getCenter();
        if (populatedTogether(cx - center.x, cz - center.z)) return true;
        if (preview(region) || waits(region, cx, cz)) return false;
        if (finished(region, cx, cz) || org.kylebeep.legacyconnector.core.SavedChunks.has(region.getLevel(), cx, cz)) return true;
        // a chunk in reach is loaded and tells more than its save, which may be from the middle of its generators' work
        return region.hasChunk(cx, cz) ? populated(region, cx, cz) : org.kylebeep.legacyconnector.core.SavedChunks.populated(region.getLevel(), cx, cz);
    }

    /** Whether the mods' generators still have to run for a chunk of the region: also for a finished one, in a world from before {@link LatePopulation#leftOver}. */
    private static boolean waits(WorldGenRegion region, int cx, int cz) {
        if (!region.hasChunk(cx, cz)) return false;
        try {
            GenerationChunkHolder holder = region.cache.get(cx, cz);
            return holder != null && LatePopulation.waits(region.getLevel(), holder.getChunkIfPresentUnchecked(ChunkStatus.EMPTY));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Whether the mods' generators are done with a chunk of the region, finished or not. */
    private static boolean populated(WorldGenRegion region, int cx, int cz) {
        try {
            GenerationChunkHolder holder = region.cache.get(cx, cz);
            var chunk = holder == null ? null : holder.getChunkIfPresentUnchecked(ChunkStatus.EMPTY);
            return legacyPopulation(region) ? PopulationOrder.populated(chunk) : LatePopulation.over(region.getLevel(), chunk);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** A chunk that is all done, not one another thread is at work on: the player came from there. */
    private static boolean finished(WorldGenRegion region, int cx, int cz) {
        try {
            GenerationChunkHolder holder = region.cache.get(cx, cz);
            return holder != null && holder.getChunkIfPresentUnchecked(ChunkStatus.FULL) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** {@link #madeBefore} for the player nearest to the region's center; false without a player. */
    private static boolean orderedBefore(WorldGenRegion region, int cx, int cz) {
        var center = region.getCenter();
        var server = region.getLevel();
        double[] player = nearestPlayer(server, center.getMiddleBlockX(), center.getMiddleBlockZ());
        return player != null && madeBefore(player[0], player[1], server.getServer().getPlayerList().getViewDistance(), center.x, center.z, cx, cz);
    }

    /** The x and z of the player nearest to a place, or null without one. Read from generation threads: a list that changes meanwhile gives none. */
    static double[] nearestPlayer(net.minecraft.server.level.ServerLevel level, double x, double z) {
        double[] best = null;
        double distance = Double.MAX_VALUE;
        try {
            var players = level.players();
            for (int i = 0; i < players.size(); i++) {
                var p = players.get(i);
                if (p == null) continue;
                double px = p.getX(), pz = p.getZ(), d = (px - x) * (px - x) + (pz - z) * (pz - z);
                if (d < distance) {
                    distance = d;
                    best = new double[] {px, pz};
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
        return best;
    }

    /**
     * Whether 1.12 made chunk (qx, qz) no later than the last of the 2x2 chunks that let (x, z) be populated, for a player at (px, pz) who sees
     * {@code view} chunks far: its player chunk map sorted the missing chunks by the distance of their middle, then by x and z.
     */
    static boolean madeBefore(double px, double pz, int view, int x, int z, int qx, int qz) {
        int playerX = (int) Math.floor(px) >> 4, playerZ = (int) Math.floor(pz) >> 4;
        if (Math.abs(qx - playerX) > view || Math.abs(qz - playerZ) > view) return false;
        int lastX = x, lastZ = z;
        for (int i = 1; i < 4; i++) {
            int nx = x + (i & 1), nz = z + (i >> 1);
            if (inOrder(px, pz, lastX, lastZ, nx, nz)) {
                lastX = nx;
                lastZ = nz;
            }
        }
        return inOrder(px, pz, qx, qz, lastX, lastZ);
    }

    static boolean inOrder(double px, double pz, int ax, int az, int bx, int bz) {
        double a = distance(px, pz, ax, az), b = distance(px, pz, bx, bz);
        return a != b ? a < b : ax != bx ? ax < bx : az <= bz;
    }

    static double distance(double px, double pz, int cx, int cz) {
        double dx = cx * 16 + 8 - px, dz = cz * 16 + 8 - pz;
        return dx * dx + dz * dz;
    }

    /** The 2x2 chunks 1.12 needed before it populated the first of them. */
    static boolean populatedTogether(int dx, int dz) {
        return (dx == 0 || dx == 1) && (dz == 0 || dz == 1);
    }

    private static boolean legacyPopulation(WorldGenRegion region) {
        return region.getLevel().getChunkSource().getGenerator() instanceof LegacyPopulation;
    }

    /** The first status at which a chunk is what 1.12's {@code generateChunk} returned: terrain, surface and caves, not populated yet. */
    static boolean terrainDone(ChunkStatus status) {
        return status != null && status.isOrAfter(ChunkStatus.CARVERS);
    }
}
