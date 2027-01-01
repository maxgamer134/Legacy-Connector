package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Legacy code that runs while a chunk generates reads and writes through the generation region, never the real level (RealLevelGuard
 * reported both sites in the prehistoric1122 and thaumcraft1122 suites): a falling block placed during generation schedules its tick on
 * the region, and a loot container filled during generation keeps its table for the first look on the running level, as vanilla's
 * RandomizableContainer does.
 */
class GenerationRegionReads1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A world generating through a region: block access goes to the accessor, and asking for the real level fails the test. */
    private static final class RegionWorld extends World {
        RegionWorld(LevelAccessor access) {
            super(access);
        }

        @Override
        public net.minecraft.world.level.Level mcc$level() {
            throw new AssertionError("the real level was read during generation");
        }
    }

    private static LevelAccessor region(List<String> calls) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (proxy, method, args) -> {
            calls.add(method.getName());
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) return 0;
            if (method.getReturnType() == long.class) return 0L;
            return null;
        });
    }

    @Test
    void fallingBlockPlacedDuringGenerationSchedulesOnTheRegion() {
        List<String> calls = new ArrayList<>();
        var world = new RegionWorld(region(calls));
        var sand = new legacyconnector.v1_12_2.net.minecraft.block.BlockFalling();
        sand.mcc$modern = net.minecraft.world.level.block.Blocks.SAND;
        sand.onBlockAdded(world, new BlockPos(3, 70, 5), sand.getDefaultState());
        assertTrue(calls.contains("scheduleTick"), "the fall tick goes to the region: " + calls);
    }

    @Test
    void lootContainerFilledDuringGenerationKeepsItsTable() {
        var world = new RegionWorld(region(new ArrayList<>()));
        var chest = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest();
        chest.setWorld(world);
        var table = new ResourceLocation("genfixture", "chests/ruin");
        chest.setLootTable(table, 42L);
        chest.fillWithLoot(null);
        assertEquals(table.toString(), String.valueOf(chest.getLootTable()), "rolled later, on the running level");
        // reading a slot (1.12 rolls the table there too) does not reach the real level either
        assertTrue(chest.getStackInSlot(0).isEmpty());
    }

    /** An entity whose chunk never finished waits for a join that does not come: with its entry the closed level and the region stayed in memory. */
    @Test
    @SuppressWarnings("unchecked")
    void nothingWaitsForItsChunkOnceTheServerStopped() throws Exception {
        var field = World.class.getDeclaredField("PENDING");
        field.setAccessible(true);
        var pending = (java.util.Map<java.util.UUID, Object>) field.get(null);
        var type = Class.forName(World.class.getName() + "$Pending").getDeclaredConstructors()[0];
        type.setAccessible(true);
        pending.put(new java.util.UUID(7, 7), type.newInstance(null, null, null, null, 0L));
        org.kylebeep.legacyconnector.core.WorldStateReset.serverStopped();
        assertTrue(pending.isEmpty());
    }

    /** A mob set up before it has its place stands at 0, 0, 0, where the region may hold no chunk: 1.12.2 left out the chunk's time and the moon. */
    @Test
    void theDifficultyOutsideTheRegionHasNoChunkPart() {
        var hard = net.minecraft.world.Difficulty.HARD;
        for (boolean inside : new boolean[] {false, true}) {
            var there = new net.minecraft.world.DifficultyInstance(hard, 2400000L, inside ? 3600000L : 0L, inside ? 1.0F : 0.0F);
            var world = new RegionWorld((LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "hasChunk" -> inside;
                        case "getDifficulty" -> hard;
                        case "dayTime" -> 2400000L;
                        case "getCurrentDifficultyAt" -> {
                            if (!inside) throw new RuntimeException("We are asking a region for a chunk out of bound");
                            yield there;
                        }
                        default -> method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0 : null;
                    }));
            assertEquals(there.getEffectiveDifficulty(), world.getDifficultyForLocation(new BlockPos(0, 0, 0)).mcc$modern().getEffectiveDifficulty());
        }
    }

    /** The End's void, as 1.12 showed it to a generator: no ground under y=0, and no surface (#307: structures were built at y=0 there). */
    @Test
    void aGeneratorSeesNoGroundInAVoidColumn() {
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        var world = new RegionWorld((LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
                (proxy, method, args) -> method.getName().equals("getBlockState") ? air : method.getReturnType() == boolean.class ? (Object) false
                        : method.getReturnType() == int.class ? (Object) 0 : null));
        var under = new BlockPos(3, -1, 5);
        assertTrue(world.isAirBlock(under));
        assertFalse(world.isSideSolid(under, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP));
        assertFalse(world.isBlockNormalCube(under, false));
        assertEquals(-1, world.getTopSolidOrLiquidBlock(new BlockPos(3, 0, 5)).getY());
        assertEquals(-1, world.getPrecipitationHeight(new BlockPos(3, 0, 5)).getY());
        assertEquals(0, world.getHeight(3, 5));
    }

    /** A region around chunk 0, 0 whose other chunks have not come far enough: a read of one makes the game write a crash report before it throws. */
    private static class Lone extends net.minecraft.server.level.WorldGenRegion {
        int reads;
        net.minecraft.server.level.ServerLevel level;

        Lone() { super(null, null, null, null); }

        @Override public net.minecraft.world.level.ChunkPos getCenter() { return new net.minecraft.world.level.ChunkPos(0, 0); }
        @Override public boolean hasChunk(int x, int z) { return false; }
        @Override public net.minecraft.server.level.ServerLevel getLevel() { return level; }
        @Override public int getMinBuildHeight() { return -64; }
        @Override public int getMaxBuildHeight() { return 320; }
        @Override public int getSeaLevel() { return 63; }
        @Override public net.minecraft.world.level.border.WorldBorder getWorldBorder() { return new net.minecraft.world.level.border.WorldBorder(); }
        @Override public net.minecraft.world.level.chunk.ChunkAccess getChunk(int x, int z) { throw read(); }
        @Override public net.minecraft.world.level.chunk.ChunkAccess getChunk(int x, int z, net.minecraft.world.level.chunk.status.ChunkStatus status, boolean must) { throw read(); }
        @Override public net.minecraft.world.level.block.state.BlockState getBlockState(net.minecraft.core.BlockPos pos) { throw read(); }
        @Override public net.minecraft.world.level.material.FluidState getFluidState(net.minecraft.core.BlockPos pos) { throw read(); }
        @Override public int getHeight(net.minecraft.world.level.levelgen.Heightmap.Types type, int x, int z) { throw read(); }

        /** Counted too: some callers catch it. */
        private RuntimeException read() {
            reads++;
            return new IllegalStateException("Requested chunk unavailable during world generation");
        }
    }

    private static Lone lone() throws ReflectiveOperationException {
        var region = org.kylebeep.legacyconnector.Allocated.of(Lone.class);
        region.level = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.level.ServerLevel.class);
        org.kylebeep.legacyconnector.Allocated.set(region.level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.END); // its sea level needs no generator
        return region;
    }

    /** World with this access and nothing of the real level behind it. */
    private static World over(LevelAccessor access) {
        return new World((LevelAccessor) null) {
            @Override public LevelAccessor mcc$access() { return access; }
        };
    }

    @Test
    void aChunkThatIsNotThereHasNoSkyAndNoWater() throws Exception {
        var region = lone();
        var world = new RegionWorld(region);
        var at = new BlockPos(20, 100, 4);
        assertFalse(world.canSeeSky(at));
        assertFalse(world.canBlockSeeSky(at));
        assertFalse(world.isWater(at));
        assertEquals(0, region.reads);
    }

    @Test
    void nothingSpawnsInAChunkThatIsNotThere() throws Exception {
        var region = lone();
        var at = new BlockPos(20, 100, 4);
        for (var type : legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.SpawnPlacementType.values()) {
            assertFalse(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldSynth1122.canCreatureTypeSpawnAtLocation(type, over(region), at));
            assertFalse(org.kylebeep.legacyconnector.v1_12_2.bridge.RuntimeApis1122.placementAllows(type, over(region), at));
        }
        org.kylebeep.legacyconnector.v1_12_2.bridge.VanillaGeometry1122.bounds(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, null, over(region), at, true);
        assertEquals(0, region.reads);
    }

    /** The tries that fall outside place nothing; all of the original's random numbers are drawn, so what is generated next is the same. */
    @Test
    void aPlantPatchDrawsAllItsRandomNumbers() throws Exception {
        var region = lone();
        var at = new BlockPos(20, 100, 4);
        var random = new java.util.Random(7);
        new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenTallGrass().generate(over(region), random, at);
        assertEquals(after(7, 128), random.nextLong());
        random = new java.util.Random(7);
        var tall = new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenDoublePlant();
        tall.mcc$setPlantType("ROSE");
        assertFalse(tall.generate(over(region), random, at));
        assertEquals(after(7, 64), random.nextLong());
        assertEquals(0, region.reads);
    }

    private static long after(long seed, int tries) {
        var random = new java.util.Random(seed);
        for (int i = 0; i < tries; i++) for (int bound : new int[] {8, 8, 4, 4, 8, 8}) random.nextInt(bound);
        return random.nextLong();
    }
}
