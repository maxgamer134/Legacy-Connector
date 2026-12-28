package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import legacyconnector.v1_12_2.net.minecraft.world.WorldSettings;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.WorldEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.kylebeep.legacyconnector.core.worldgen.LegacySearches;
import org.kylebeep.legacyconnector.v1_12_2.dimension.SwitchGenerator1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacySpawn1710;
import org.kylebeep.legacyconnector.v1_15_2.world.ModDimensions1152;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The first spawn point of an overworld that a 1.12.2 mod shapes, by its world type or a world provider of its own: {@code WorldEvent.CreateSpawnPosition}, then
 * the biome provider's pick and a walk to a column the world provider accepts ({@code canCoordinateBeSpawn}), as {@code WorldServer.createSpawnPosition} did
 * (the 1.7.10 twin is {@link LegacySpawn1710}). Also how far from it new players appear ({@code WorldType.getSpawnFuzz}). Plain worlds keep the modern search.
 */
public final class LegacySpawn1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Spawn");

    private LegacySpawn1122() {}

    /**
     * Where a player without a bed appears in a level whose legacy provider or dimension places players itself, else null (the game's own search).
     * The old player constructor asked it, on joining and on respawning: {@code WorldProvider.getRandomizedSpawnPoint} up to 1.12.2,
     * {@code Dimension.findSpawn(x, z, checkValid)} for each column around the spawn in 1.13 to 1.15.
     */
    public static BlockPos playerSpot(ServerLevel level, Entity player) {
        if (!level.getServer().isSameThread() || player instanceof net.neoforged.neoforge.common.util.FakePlayer) return null;
        try {
            BlockPos spot = playerSpot1122(level, player);
            if (spot == null) spot = LegacySpawn1710.playerSpot(level, player);
            return spot != null ? spot : ModDimensions1152.playerSpot(level, player);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The spawn place a mod gives players in {} failed; the game's own is used: {}", level.dimension().identifier(), e.toString());
            return null;
        }
    }

    private static BlockPos playerSpot1122(ServerLevel level, Entity player) {
        WorldProvider provider = World.mcc$get$provider(WorldBridge1122.wrap(level));
        if (provider == null || !Hosts1122.overrides(provider.getClass(), "getRandomizedSpawnPoint") && !Hosts1122.overrides(provider.getClass(), "getSpawnPoint")) return null;
        var spot = LegacySearches.action(LegacySearches.Action.REQUEST, provider::getRandomizedSpawnPoint);
        return spot == null ? null : LegacySpawn1710.clear(level, player, spot.mcc$modern());
    }

    static void onCreateSpawn(LevelEvent.CreateSpawnPosition e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        try {
            if (MinecraftForge.EVENT_BUS.mcc$hasListeners(WorldEvent.CreateSpawnPosition.class)) {
                World world = WorldBridge1122.wrap(level);
                if (MinecraftForge.EVENT_BUS.post(new WorldEvent.CreateSpawnPosition(world, new WorldSettings(world.getWorldInfo())))) {
                    e.setCanceled(true);
                    return;
                }
            }
            if (level.dimension() != Level.OVERWORLD) return;
            WorldType type = WorldType.mcc$of(level);
            if (type.mcc$owner == null && !SwitchGenerator1122.replaced()) return;
            World world = WorldBridge1122.wrap(level);
            WorldProvider provider = World.mcc$get$provider(world);
            BlockPos spawn = find(level, provider);
            if (spawn == null) return;
            e.getSettings().setSpawn(spawn, 0.0F);
            LegacySpawn1710.bonusChest(level, spawn);
            e.setCanceled(true);
            LOG.info("World type {} ({}): spawn at {} {} {}, chosen by the mod", type.getName(), provider.getClass().getName(), spawn.getX(), spawn.getY(), spawn.getZ());
        } catch (RuntimeException | LinkageError failure) {
            LOG.warn("The spawn search of a 1.12.2 world failed; the modern spawn search is used: {}", failure.toString());
        }
    }

    private static BlockPos find(ServerLevel level, WorldProvider provider) {
        if (!provider.canRespawnHere()) return BlockPos.ZERO.above(provider.getAverageGroundLevel());
        BiomeProvider biomes = provider.getBiomeProvider();
        if (biomes == null) return null;
        List<Biome> spawnBiomes = biomes.getBiomesToSpawnIn();
        int[] xz = LegacySpawn1710.Search.choose(level.getSeed(), pick(biomes, spawnBiomes), provider::canCoordinateBeSpawn, new LegacySpawn1710.Ground(level));
        return new BlockPos(xz[0], LegacySpawn1710.height(level, xz[0], xz[1], provider.getAverageGroundLevel()), xz[1]);
    }

    /** The provider's pick under the lock of the biome source, for one that searches in layers of its own; the walk after it loads chunks and holds no lock. */
    static LegacySpawn1710.Search.BiomePosition pick(BiomeProvider biomes, List<Biome> spawnBiomes) {
        return (x, z, range, random) -> {
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos found;
            if (biomes.mcc$asksItsWorld()) {
                found = biomes.findBiomePosition(x, z, range, spawnBiomes, random);
            } else {
                synchronized (biomes) {
                    found = biomes.findBiomePosition(x, z, range, spawnBiomes, random);
                }
            }
            return found == null ? null : new int[] {found.getX(), found.getZ()};
        };
    }

    /** The spawn radius of the overworld: half the fuzz (a width) of a mod's world type that has one of its own, else the game rule. */
    public static int radius(ServerLevel level, int gameRule) {
        if (level.dimension() != Level.OVERWORLD) return gameRule;
        try {
            WorldType type = WorldType.mcc$of(level);
            if (type.mcc$owner != null && Hosts1122.overrides(type.getClass(), "getSpawnFuzz", WorldServer.class, MinecraftServer.class)
                    && WorldBridge1122.wrap(level) instanceof WorldServer world) {
                return Math.max(0, type.getSpawnFuzz(world, world.getMinecraftServer()) / 2);
            }
            var old = legacyconnector.v1_7_10.net.minecraft.world.storage.WorldInfo.mcc$overworldType;
            if (old != null && old.mcc$owner != null && org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(old.getClass(), "getSpawnFuzz")) {
                return Math.max(0, old.getSpawnFuzz() / 2);
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("getSpawnFuzz failed: {}", e.toString());
        }
        return gameRule;
    }
}
