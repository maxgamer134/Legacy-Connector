package legacyconnector.v1_12_2.net.minecraft.world.chunk;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.serialization.Lifecycle;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LevelAccessor;
import java.lang.reflect.Proxy;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ChunkOreView1122Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ProtoChunk nativeChunk() {
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        var biome = new Biome.BiomeBuilder().hasPrecipitation(true).temperature(.8F).downfall(.4F)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(1).waterColor(1).waterFogColor(1).skyColor(1).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build();
        Registry.register(biomes, Biomes.PLAINS, biome);
        biomes.freeze();
        return new ProtoChunk(new net.minecraft.world.level.ChunkPos(-2, 3), UpgradeData.EMPTY,
                LevelHeightAccessor.create(-64, 384), biomes, null);
    }

    private static class TrackingWorld extends World {
        Chunk chunk;
        TrackingWorld(LevelAccessor access) { super(access); }
        @Override public IBlockState getBlockState(BlockPos pos) { return chunk.getBlockState(pos); }
        @Override public boolean setBlockState(BlockPos pos, IBlockState state, int flags) { chunk.setBlockState(pos, state); return true; }
        @Override public net.minecraft.world.level.block.state.BlockState mcc$state(net.minecraft.core.BlockPos pos) { throw new AssertionError("virtual state read"); }
        @Override public boolean isOutsideBuildHeight(BlockPos pos) { throw new AssertionError("virtual height check"); }
    }

    @Test void shiftedChunkReadsMapPositionAndDeepslateWithoutVirtualRecursion() {
        var read = new net.minecraft.core.BlockPos[1];
        var written = new net.minecraft.core.BlockPos[1];
        LevelAccessor access = (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
                new Class<?>[]{LevelAccessor.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getBlockState")) {
                        read[0] = (net.minecraft.core.BlockPos) args[0];
                        return net.minecraft.world.level.block.Blocks.DEEPSLATE.defaultBlockState();
                    }
                    if (method.getName().equals("setBlock")) {
                        written[0] = (net.minecraft.core.BlockPos) args[0];
                        return true;
                    }
                    // a 1.21 overworld's height: reads below its bottom (-64) are the legacy under-world floor, not the level
                    if (method.getName().equals("getMinBuildHeight")) return -64;
                    if (method.getName().equals("getHeight")) return 384;
                    if (method.getName().equals("getMaxBuildHeight")) return 320;
                    if (method.getReturnType() == boolean.class) return false;
                    if (method.getReturnType() == int.class) return 0;
                    return null;
                });
        var world = new TrackingWorld(access);
        var chunk = Chunk.mcc$of(world, nativeChunk());
        world.chunk = chunk;
        try {
            World.mcc$enterShifted(-64);
            var state = chunk.getBlockState(new BlockPos(5, 40, 6));
            assertEquals(new net.minecraft.core.BlockPos(-27, -24, 54), read[0]);
            assertEquals(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, state.getBlock());
            assertNotNull(chunk.setBlockState(new BlockPos(5, 40, 6), null));
            assertEquals(new net.minecraft.core.BlockPos(-27, -24, 54), written[0]);
        } finally {
            World.mcc$leaveShifted();
        }
    }

    @Test void partitionRefusesOppositeWritesInEachPass() throws Exception {
        var partition = World.class.getDeclaredMethod("mcc$refuseOrePartition", net.minecraft.world.level.block.state.BlockState.class,
                net.minecraft.world.level.block.state.BlockState.class, boolean.class);
        partition.setAccessible(true);
        var bedrock = net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState();
        var ore = net.minecraft.world.level.block.Blocks.DIAMOND_ORE.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        assertEquals(false, partition.invoke(null, bedrock, ore, true));
        assertEquals(true, partition.invoke(null, bedrock, ore, false));
        assertEquals(true, partition.invoke(null, bedrock, air, true));
        assertEquals(false, partition.invoke(null, bedrock, air, false));
        // a block with a block entity is no ore: the normal pass keeps it where the generator put it, the shifted pass does not (#339)
        var spawner = net.minecraft.world.level.block.Blocks.SPAWNER.defaultBlockState();
        var stone = net.minecraft.world.level.block.Blocks.DEEPSLATE.defaultBlockState();
        assertEquals(false, partition.invoke(null, stone, spawner, false));
        assertEquals(true, partition.invoke(null, stone, spawner, true));
        assertEquals(false, partition.invoke(null, bedrock, spawner, false));
        assertEquals(true, partition.invoke(null, bedrock, spawner, true));
    }

    /** Has a tile entity below 10. */
    private static final class SomeTiles extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        static final legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger KIND =
                legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger.create("kind", 0, 15);

        SomeTiles() {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
        }

        @Override public legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer createBlockState() {
            return new legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer(this, KIND);
        }

        @Override public int getMetaFromState(IBlockState state) {
            return state.getValue(KIND);
        }

        @Override public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(KIND, meta);
        }

        @Override public boolean hasTileEntity(IBlockState state) {
            return state.getValue(KIND) < 10;
        }
    }

    @Test void onlyAStateWithATileEntityIsNoOre() throws Exception {
        var partition = World.class.getDeclaredMethod("mcc$refuseOrePartition", net.minecraft.world.level.block.state.BlockState.class,
                net.minecraft.world.level.block.state.BlockState.class, boolean.class);
        partition.setAccessible(true);
        var old = new SomeTiles();
        old.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("ores", "some"));
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).unfreeze();
        var host = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityBlock(old, net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
        old.mcc$modern = host;
        var meta = org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.META;
        var with = host.defaultBlockState().setValue(meta, 3);
        var without = host.defaultBlockState().setValue(meta, 12);
        assertTrue(without.hasBlockEntity(), "its class has tile entities");
        var bedrock = net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState();
        assertEquals(false, partition.invoke(null, bedrock, with, false));
        assertEquals(true, partition.invoke(null, bedrock, with, true));
        assertEquals(true, partition.invoke(null, bedrock, without, false), "an ore of the floor");
        assertEquals(false, partition.invoke(null, bedrock, without, true));
    }

    @Test void ordinaryAndPrimerReadsDoNotUseGeneratorView() {
        var world = new TrackingWorld(null);
        var chunk = Chunk.mcc$of(world, nativeChunk());
        chunk.getBlockState(5, 40, 6);
        assertNull(world.chunk);
        var primerChunk = new Chunk(world, new ChunkPrimer(), -2, 3);
        try {
            World.mcc$enterShifted(-64);
            primerChunk.getBlockState(5, 40, 6);
            assertNull(world.chunk);
        } finally {
            World.mcc$leaveShifted();
        }
    }
}
