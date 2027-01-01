package legacyconnector.v1_12_2.net.minecraft.world;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;

/**
 * 1.12.2 mob spawning helpers. Natural spawning is the modern game's; {@link #performWorldGenSpawning} (mod chunk generators call it
 * when they populate a chunk) runs the modern chunk-generation spawning for that chunk.
 */
public final class WorldEntitySpawner {
    public static final int MOB_COUNT_DIV = (int) Math.pow(17.0D, 2.0D);

    /** One more pass of natural spawning; the game makes its own every tick without asking this. */
    public int findChunksForSpawning(WorldServer worldServerIn, boolean spawnHostileMobs, boolean spawnPeacefulMobs, boolean spawnOnSetTickRate) {
        return worldServerIn == null ? 0 : org.kylebeep.legacyconnector.core.entity.NaturalSpawnPass.run(worldServerIn.mcc$serverLevel(), spawnHostileMobs, spawnPeacefulMobs, spawnOnSetTickRate);
    }

    /** Whether a creature placed this way may spawn at the position: inside the world border, and the type's own rule. */
    public static boolean canCreatureTypeSpawnAtLocation(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.SpawnPlacementType spawnPlacementTypeIn, World worldIn, BlockPos pos) {
        if (spawnPlacementTypeIn == null || worldIn == null || pos == null) return false;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldSynth1122.canCreatureTypeSpawnAtLocation(spawnPlacementTypeIn, worldIn, pos);
    }

    /**
     * The rule of the game's own placement types. In water: water here and below, no full block above. Else on the ground: the block below lets
     * it (Forge's {@code Block.canCreatureSpawn}, a solid top unless the block says otherwise) and is neither bedrock nor barrier, and the two
     * places above it are free.
     */
    public static boolean canCreatureTypeSpawnBody(legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.SpawnPlacementType type, World world, BlockPos pos) {
        IBlockState here = world.getBlockState(pos);
        if (type == legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.SpawnPlacementType.IN_WATER) {
            return here.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER
                    && world.getBlockState(pos.down()).getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER
                    && !world.getBlockState(pos.up()).isNormalCube();
        }
        BlockPos below = pos.down();
        IBlockState ground = world.getBlockState(below);
        if (!ground.getBlock().canCreatureSpawn(ground, world, below, type)) return false;
        return ground.getBlock() != legacyconnector.v1_12_2.net.minecraft.init.Blocks.BEDROCK && ground.getBlock() != legacyconnector.v1_12_2.net.minecraft.init.Blocks.BARRIER
                && isValidEmptySpawnBlock(here) && isValidEmptySpawnBlock(world.getBlockState(pos.up()));
    }

    /** Room for a creature's body: no full block, nothing that gives power, no liquid, no rail. */
    public static boolean isValidEmptySpawnBlock(IBlockState state) {
        return state == null || !state.isBlockNormalCube() && !state.canProvidePower() && !state.getMaterial().isLiquid()
                && !legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase.isRailBlock(state);
    }

    /**
     * Spawns the creatures a newly generated chunk starts with: for a mod's biome as 1.12.2 did, else the modern chunk-generation spawning
     * with the creatures of the biome given, for the chunk at {@code centerX, centerZ}.
     */
    public static void performWorldGenSpawning(World worldIn, Biome biomeIn, int centerX, int centerZ, int diameterX, int diameterZ, Random randomIn) {
        if (worldIn == null) return;
        var access = worldIn.mcc$access();
        if (!(access instanceof net.minecraft.world.level.ServerLevelAccessor server)) return;
        try {
            var pos = new net.minecraft.core.BlockPos(centerX + 8, worldIn.getSeaLevel(), centerZ + 8);
            var chunk = new net.minecraft.world.level.ChunkPos(pos);
            var draws = randomIn == null ? new Random(0L) : randomIn;
            var modern = mcc$biome(worldIn, server, biomeIn, pos);
            var there = org.kylebeep.legacyconnector.core.worldgen.NetherAdditions.asOldCallsKnowIt(server, modern);
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.NewChunkAnimals1122.own(biomeIn)) {
                org.kylebeep.legacyconnector.v1_12_2.bridge.NewChunkAnimals1122.place(worldIn, biomeIn, centerX, centerZ, diameterX, diameterZ, draws);
                if (modern.is(org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.modernId(biomeIn))) {
                    org.kylebeep.legacyconnector.v1_12_2.bridge.NewChunkAnimals1122.others(server, there, biomeIn, chunk);
                }
                return;
            }
            net.minecraft.world.level.NaturalSpawner.spawnMobsForChunkGeneration(server, there, chunk,
                    org.kylebeep.legacyconnector.core.worldgen.DrawnRandom.of(draws));
        } catch (RuntimeException | LinkageError e) {
            // generation must not fail for its creatures
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("performWorldGenSpawning", biomeIn, e, null);
        }
    }

    /**
     * The modern biome whose creatures are meant: the one at the place when it is what the caller names (several modern biomes read as one
     * 1.12.2 biome), else the named biome's own; a biome the game has none for falls back to the place's.
     */
    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> mcc$biome(World world, net.minecraft.world.level.ServerLevelAccessor server,
            Biome named, net.minecraft.core.BlockPos pos) {
        var there = server.getBiome(pos);
        if (named == null || world.getBiome(new BlockPos(pos.getX(), pos.getY(), pos.getZ())) == named) return there;
        var id = org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.modernId(named);
        if (id == null) return there;
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id);
        var own = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getHolder(key);
        return own.isPresent() ? own.get() : there;
    }
}
