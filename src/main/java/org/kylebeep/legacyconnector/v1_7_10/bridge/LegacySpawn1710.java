package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;
import legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.MiscOverworldFeatures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.worldgen.LegacySearches;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyGeneration;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The first spawn point of an overworld that a legacy world type shapes: 1.7.10's {@code WorldServer.createSpawnPosition}.
 * The world type's chunk manager picks a column in one of its spawn biomes ({@code findBiomePosition(0, 0, 256,
 * getBiomesToSpawnIn(), new Random(seed))}, which such types override). The search then walks from there until the
 * world provider accepts the column ({@code canCoordinateBeSpawn}: grass on top in the overworld), at most 1,000 steps in 1.7.10, here
 * at most {@link Search#MAX_CHUNKS} chunks.
 * The modern spawn search follows the climate sampler. A world type with its own terrain generator has no relation to
 * that sampler, and a type that only places biomes keeps its own spawn biomes, so neither would get the type's spawn.
 * Plain worlds (no legacy world type) keep the modern search.
 */
public final class LegacySpawn1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Spawn");

    private LegacySpawn1710() {}

    /**
     * Runs after the mods' own {@code WorldEvent.CreateSpawnPosition} and sets the spawn when the overworld belongs to a legacy
     * world type; true when it did, so the caller cancels the modern search. Any failure leaves the modern search in charge.
     */
    public static boolean create(ServerLevel level, ServerLevelData data) {
        if (level.dimension() != Level.OVERWORLD) return false;
        WorldType type = WorldInfo.mcc$overworldType;
        boolean replaced = org.kylebeep.legacyconnector.v1_7_10.dimension.ReplacedOverworld.provider() != null; // a mod's own provider chooses for any type
        if (replaced && type == null) type = WorldType.DEFAULT;
        if (!replaced && (type == null || type == WorldType.DEFAULT || !LegacyWorldPresets.modTypes().contains(type))) return false;
        try {
            World world = World.mcc$wrap(level);
            WorldProvider provider = World.mcc$get$provider(world);
            if (!provider.canRespawnHere()) {
                data.setSpawn(new BlockPos(0, provider.getAverageGroundLevel(), 0), 0.0F);
                return true;
            }
            // a provider that leaves the terrain to the game leaves its biomes too: they are the ones to look in
            WorldChunkManager manager = provider.worldChunkMgr != null && !(provider.worldChunkMgr instanceof WorldChunkManager.WorldView) ? provider.worldChunkMgr
                    : LegacyWorldPresets.modTypes().contains(type) ? type.getChunkManager(world) : world.getWorldChunkManager();
            if (manager == null) return false;
            List<?> spawnBiomes = manager.getBiomesToSpawnIn();
            int[] xz = Search.choose(level.getSeed(), pick(manager, spawnBiomes), provider::canCoordinateBeSpawn, new Ground(level));
            int y = height(level, xz[0], xz[1], type.getMinimumSpawnHeight(world));
            BlockPos spawn = new BlockPos(xz[0], y, xz[1]);
            data.setSpawn(spawn, 0.0F);
            bonusChest(level, spawn);
            LOG.info("World type {}: spawn at {} {} {}, chosen by its biome provider", type.getWorldTypeName(), spawn.getX(), spawn.getY(), spawn.getZ());
            return true;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("World type {}: its spawn search failed; the modern spawn search is used: {}", type.getWorldTypeName(), e.toString());
            return false;
        }
    }

    /** The manager's pick under the locks of the biome source, in its order; the walk after it loads chunks and holds none. A view of the world needs none. */
    static Search.BiomePosition pick(WorldChunkManager manager, List<?> spawnBiomes) {
        return (x, z, range, random) -> {
            ChunkPosition p;
            if (manager instanceof WorldChunkManager.WorldView) {
                p = manager.findBiomePosition(x, z, range, spawnBiomes, random);
            } else {
                synchronized (LegacyGeneration.monitor(manager)) {
                    synchronized (manager) {
                        p = manager.findBiomePosition(x, z, range, spawnBiomes, random);
                    }
                }
            }
            return p == null ? null : new int[] {p.chunkPosX, p.chunkPosZ};
        };
    }

    /**
     * Where a player without a bed appears in a level whose 1.7.10 provider places players itself ({@code getRandomizedSpawnPoint}, or a spawn point of its
     * own), else null. The old player constructor asked it, on joining and on respawning.
     */
    public static BlockPos playerSpot(ServerLevel level, Entity player) {
        WorldProvider provider = World.mcc$get$provider(World.mcc$wrap(level));
        if (provider == null || !LegacyHosts.overrides(provider.getClass(), "getRandomizedSpawnPoint") && !LegacyHosts.overrides(provider.getClass(), "getSpawnPoint")) return null;
        BlockPos[] spot = new BlockPos[1];
        LegacySearches.action(LegacySearches.Action.REQUEST, () -> World.mcc$loadingReads(() -> {
            var c = provider.getRandomizedSpawnPoint();
            if (c != null) spot[0] = new BlockPos(c.posX, c.posY, c.posZ);
        }));
        return spot[0] == null ? null : clear(level, player, spot[0]);
    }

    /** The first height from {@code spot} up where the player fits, as the old constructor moved it; null for a spot in the void below the level. */
    public static BlockPos clear(ServerLevel level, Entity player, BlockPos spot) {
        if (spot.getY() < level.getMinBuildHeight() || !level.getWorldBorder().isWithinBounds(spot)) return null;
        level.getChunk(spot);
        AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.ZERO);
        while (spot.getY() < level.getMaxBuildHeight() && !level.noCollision(player, box.move(spot.getBottomCenter()))) spot = spot.above();
        return spot;
    }

    /** The top of a column; a column of a sky or void world has none, and the type's own spawn height serves. */
    public static int height(ServerLevel level, int x, int z, int without) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        return y > level.getMinBuildHeight() ? y : without;
    }

    /** The modern search placed the bonus chest after the spawn; the canceled search does not, so it is placed here. */
    public static void bonusChest(ServerLevel level, BlockPos spawn) {
        var server = level.getServer();
        if (server != null && server.getWorldData().worldGenOptions().generateBonusChest()) {
            level.registryAccess().registry(Registries.CONFIGURED_FEATURE)
                    .flatMap(r -> r.getHolder(MiscOverworldFeatures.BONUS_CHEST))
                    .ifPresent(h -> h.value().place(level, level.getChunkSource().getGenerator(), level.random, spawn));
        }
    }

    /** The columns of a level that is being created: legacy reads do not load a chunk, so the search loads each column's before the provider sees it. */
    public record Ground(ServerLevel level) implements Search.Terrain {
        @Override
        public void load(int chunkX, int chunkZ) {
            level.getChunk(chunkX, chunkZ);
        }

        @Override
        public boolean dry(int x, int z) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            return y > level.getMinBuildHeight() && level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty();
        }
    }

    /** The search itself, free of game types (unit tested); 1.12.2 kept it. */
    public static final class Search {
        private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Spawn");

        /** Each step of the walk is usually another chunk, generated for the question: about a third of what the modern search may load. */
        static final int MAX_CHUNKS = 48;
        static final long MAX_MILLIS = 20_000;

        private Search() {}

        /** The biome provider's pick: a column {x, z}, or null when no spawn biome is in range. */
        public interface BiomePosition {
            int[] find(int x, int z, int range, Random random);
        }

        public interface Column {
            boolean canSpawn(int x, int z);
        }

        public interface Terrain {
            void load(int chunkX, int chunkZ);

            /** Whether the column has ground that is not under a fluid; its chunk is loaded. */
            boolean dry(int x, int z);
        }

        /**
         * {x, z} as 1.7.10 chose it: one random of the world seed serves the biome pick and then the walk. When the provider accepts no column of
         * the chunks the search may load, the first one on dry land serves, else the biome provider's own.
         */
        public static int[] choose(long seed, BiomePosition biomes, Column column, Terrain terrain) {
            return choose(seed, biomes, column, terrain, MAX_MILLIS);
        }

        static int[] choose(long seed, BiomePosition biomes, Column column, Terrain terrain, long maxMillis) {
            Random random = new Random(seed);
            int[] found = biomes.find(0, 0, 256, random);
            int x = 0;
            int z = 0;
            if (found != null) {
                x = found[0];
                z = found[1];
            } else {
                LOG.warn("Unable to find spawn biome");
            }
            int[] first = {x, z};
            int[] dry = null;
            java.util.Set<Long> chunks = new java.util.HashSet<>();
            long start = System.nanoTime();
            for (int tries = 0; tries < 1000; tries++) {
                if (chunks.add((long) (x >> 4) << 32 | (z >> 4) & 0xFFFFFFFFL)) {
                    if (chunks.size() > MAX_CHUNKS || System.nanoTime() - start > maxMillis * 1_000_000L) break;
                    terrain.load(x >> 4, z >> 4);
                    // the level's first chunk also waits for the places of all strongholds, once and wherever the search goes
                    if (chunks.size() == 1) start = System.nanoTime();
                }
                if (column.canSpawn(x, z)) return new int[] {x, z};
                if (dry == null && terrain.dry(x, z)) dry = new int[] {x, z};
                x += random.nextInt(64) - random.nextInt(64);
                z += random.nextInt(64) - random.nextInt(64);
            }
            int[] answer = dry != null ? dry : first;
            LOG.warn("The world provider accepted no spawn column in {} chunks ({} ms); the spawn is at {} {}, {}", Math.min(chunks.size(), MAX_CHUNKS),
                    (System.nanoTime() - start) / 1_000_000L, answer[0], answer[1], dry != null ? "the first dry land of the search" : "where the search began");
            return answer;
        }
    }
}
