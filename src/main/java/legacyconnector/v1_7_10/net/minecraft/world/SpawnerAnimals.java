package legacyconnector.v1_7_10.net.minecraft.world;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;

/** Mob spawning. Legacy world generators call {@link #performWorldGenSpawning} to place a chunk's initial animals. */
public final class SpawnerAnimals {
    public SpawnerAnimals() {}

    /**
     * Whether a mob of the type could spawn at the block: water creatures in water two deep, the others on a solid top that lets the
     * type spawn (not bedrock) with two blocks of non-solid, dry room.
     */
    public static boolean canCreatureTypeSpawnAtLocation(legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type, World world, int x, int y, int z) {
        if (type == null || world == null) return false;
        if (type == legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.waterCreature) {
            return world.getBlock(x, y, z).getMaterial().isLiquid() && world.getBlock(x, y - 1, z).getMaterial().isLiquid()
                    && !world.getBlock(x, y + 1, z).isNormalCube();
        }
        if (!World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)) return false;
        var below = world.getBlock(x, y - 1, z);
        if (!below.canCreatureSpawn(type, world, x, y - 1, z) || below == legacyconnector.v1_7_10.net.minecraft.init.Blocks.bedrock) return false;
        var here = world.getBlock(x, y, z);
        return !here.isNormalCube() && !here.getMaterial().isLiquid() && !world.getBlock(x, y + 1, z).isNormalCube();
    }

    /** One more pass of natural spawning; the game makes its own every tick without asking this. */
    public int findChunksForSpawning(legacyconnector.v1_7_10.net.minecraft.world.WorldServer world, boolean hostile, boolean peaceful, boolean animals) {
        return world == null ? 0 : org.kylebeep.legacyconnector.core.entity.NaturalSpawnPass.run(world.mcc$spawnLevel(), hostile, peaceful, animals);
    }

    /**
     * The initial animals of a chunk a legacy generator populates: the modern chunk-generation spawning of the generation region, with the
     * creature list and creature probability of the biome given (entities are added the way vanilla does it for a freshly generated chunk). A mod's biome
     * gets the old pass with its own list ({@code NewChunkAnimals1710}).
     */
    public static void performWorldGenSpawning(World world, BiomeGenBase biome, int x, int z, int width, int height, Random random) {
        if (world == null) return;
        if (!(world.mcc$access() instanceof net.minecraft.world.level.ServerLevelAccessor server)) return;
        try {
            var pos = new net.minecraft.core.BlockPos(x + width / 2, server.getSeaLevel(), z + height / 2);
            var chunk = new net.minecraft.world.level.ChunkPos(pos);
            var draws = random == null ? new Random(0L) : random;
            var modern = mcc$biome(world, server, biome, pos);
            var there = org.kylebeep.legacyconnector.core.worldgen.NetherAdditions.asOldCallsKnowIt(server, modern);
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.NewChunkAnimals1710.own(biome)) {
                org.kylebeep.legacyconnector.v1_7_10.bridge.NewChunkAnimals1710.place(world, biome, x, z, width, height, draws);
                var id = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.modernBiome(biome);
                if (id != null && modern.is(id)) org.kylebeep.legacyconnector.v1_7_10.bridge.NewChunkAnimals1710.others(server, there, biome, chunk);
                return;
            }
            net.minecraft.world.level.NaturalSpawner.spawnMobsForChunkGeneration(server, there, chunk,
                    org.kylebeep.legacyconnector.core.worldgen.DrawnRandom.of(draws));
        } catch (RuntimeException | LinkageError e) {
            // generation must not fail for its animals
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("performWorldGenSpawning", biome, e, null);
        }
    }

    /**
     * The modern biome whose animals are meant: the one at the place when it is what the caller names (several modern biomes read as one
     * 1.7.10 biome), else the named biome's own; a biome the game has none for falls back to the place's.
     */
    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> mcc$biome(World world, net.minecraft.world.level.ServerLevelAccessor server,
            BiomeGenBase named, net.minecraft.core.BlockPos pos) {
        var there = server.getBiome(pos);
        if (named == null || world.getBiomeGenForCoords(pos.getX(), pos.getZ()) == named) return there;
        var id = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.modernBiome(named);
        if (id == null) return there;
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id);
        var own = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getHolder(key);
        return own.isPresent() ? own.get() : there;
    }
}
