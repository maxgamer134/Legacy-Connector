package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.serialization.Lifecycle;
import java.lang.reflect.Proxy;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;

/**
 * 1.12.2's height map, which {@code World.getHeight} and {@code Chunk.getHeightValue} both answer: above the topmost block whose light opacity is
 * not 0. Plants, torches, snow layers, glass and fences do not count, leaves, cobwebs, water, ice and slabs do, and a mod's block decides itself.
 */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class WorldHeight1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The column 3, 5 of chunk 0, 0: stone up to y 70, then the given blocks. */
    private record Column(World world, Chunk chunk) {
        void is(int height, String what) {
            assertEquals(height, world.getHeight(3, 5), what + " (world)");
            assertEquals(height, world.getHeight(new BlockPos(3, 9, 5)).getY(), what + " (world, position)");
            assertEquals(height, chunk.getHeightValue(3, 5), what + " (chunk)");
        }
    }

    private static Column column(BlockState... above) {
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        Registry.register(biomes, Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(true).temperature(.8F).downfall(.4F)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(1).waterColor(1).waterFogColor(1).skyColor(1).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build());
        biomes.freeze();
        var proto = new ProtoChunk(new net.minecraft.world.level.ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256), biomes, null);
        var p = new net.minecraft.core.BlockPos.MutableBlockPos(3, 0, 5);
        for (int y = 0; y <= 70; y++) proto.setBlockState(p.setY(y), Blocks.STONE.defaultBlockState(), false ? 64 : 0);
        for (int i = 0; i < above.length; i++) proto.setBlockState(p.setY(71 + i), above[i], false ? 64 : 0);
        var access = (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> proto.getBlockState((net.minecraft.core.BlockPos) args[0]);
                    // a finished chunk keeps its maps up to date, a proto chunk of no status does not
                    case "getHeight" -> args == null || args.length == 0 ? 256
                            : fresh(proto, (net.minecraft.world.level.levelgen.Heightmap.Types) args[0]).getHeight((net.minecraft.world.level.levelgen.Heightmap.Types) args[0], (int) args[1] & 15, (int) args[2] & 15) + 1;
                    case "getMaxBuildHeight" -> 256;
                    default -> method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0 : null;
                });
        var world = new World(access) {};
        return new Column(world, Chunk.mcc$of(world, proto));
    }

    private static ProtoChunk fresh(ProtoChunk chunk, net.minecraft.world.level.levelgen.Heightmap.Types type) {
        net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(type));
        return chunk;
    }

    private static void counts(boolean yes, Block... blocks) {
        for (var block : blocks) column(block.defaultBlockState()).is(yes ? 72 : 71, block.toString());
    }

    @Test
    void theBareGroundCounts() {
        column().is(71, "stone");
    }

    @Test
    void plantsTorchesAndSnowLayersDoNotCount() {
        counts(false, Blocks.SHORT_GRASS, Blocks.DANDELION, Blocks.TORCH, Blocks.OAK_SAPLING, Blocks.SUGAR_CANE, Blocks.CACTUS, Blocks.SNOW);
        column(Blocks.TALL_GRASS.defaultBlockState(), Blocks.TALL_GRASS.defaultBlockState()).is(71, "tall grass");
        var layers = net.minecraft.world.level.block.SnowLayerBlock.LAYERS;
        column(Blocks.SNOW.defaultBlockState().setValue(layers, 5)).is(71, "five snow layers");
    }

    @Test
    void glassAndFencesDoNotCount() {
        counts(false, Blocks.GLASS, Blocks.GLASS_PANE, Blocks.WHITE_STAINED_GLASS, Blocks.OAK_FENCE, Blocks.IRON_BARS);
    }

    @Test
    void leavesCobwebsWaterIceAndSlabsCount() {
        counts(true, Blocks.OAK_LEAVES, Blocks.COBWEB, Blocks.WATER, Blocks.ICE, Blocks.SMOOTH_STONE_SLAB, Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.SNOW_BLOCK);
    }

    /** 1.12.2 never gave lava an opacity (water has 3), and a block that is not a full cube starts with 0. */
    @Test
    void lavaDoesNotCount() {
        counts(false, Blocks.LAVA);
    }

    @Test
    void aGapIsLookedThrough() {
        var air = Blocks.AIR.defaultBlockState();
        column(air, air, Blocks.GLASS.defaultBlockState(), Blocks.TORCH.defaultBlockState()).is(71, "a glass roof");
        column(air, air, Blocks.OAK_LEAVES.defaultBlockState(), Blocks.TORCH.defaultBlockState()).is(74, "leaves over a gap");
    }

    /** Every kind of write is seen by the next question: through the chunk, and past it straight into a section. */
    @Test
    void aBlockWrittenLaterIsSeen() {
        var column = column();
        var chunk = column.chunk().mcc$access();
        var p = new net.minecraft.core.BlockPos.MutableBlockPos(3, 0, 5);
        column.is(71, "before");
        chunk.setBlockState(p.setY(90), Blocks.OAK_LEAVES.defaultBlockState(), false ? 64 : 0);
        column.is(91, "leaves put above");
        chunk.setBlockState(p.setY(90), Blocks.GLASS.defaultBlockState(), false ? 64 : 0);
        column.is(71, "turned to glass");
        chunk.setBlockState(p.setY(70), Blocks.AIR.defaultBlockState(), false ? 64 : 0);
        column.is(70, "the ground dug away");
        chunk.setBlockState(p.setY(90), Blocks.AIR.defaultBlockState(), false ? 64 : 0);
        column.is(70, "the glass gone");
        for (int y = 48; y < 70; y++) chunk.setBlockState(p.setY(y), Blocks.AIR.defaultBlockState(), false ? 64 : 0);
        column.is(48, "a hole through whole sections");
        chunk.getSection(chunk.getSectionIndex(130)).setBlockState(3, 130 & 15, 5, Blocks.STONE.defaultBlockState(), false);
        assertEquals(131, column.chunk().getHeightValue(3, 5), "written past the chunk's height maps");
    }

    /** A finished chunk is handed to its generating neighbours in a wrapper whose own sections are empty. */
    @Test
    void aChunkThatStandsForAnotherAnswersThatOne() {
        var real = column(Blocks.TORCH.defaultBlockState()).chunk().mcc$access();
        var stand = new ProtoChunk(real.getPos(), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256), new MappedRegistry<>(Registries.BIOME, Lifecycle.stable()) {{
            Registry.register(this, Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(true).temperature(.8F).downfall(.4F)
                    .specialEffects(new BiomeSpecialEffects.Builder().fogColor(1).waterColor(1).waterFogColor(1).skyColor(1).build())
                    .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build());
        }}, null) {
            @Override
            public net.minecraft.world.level.chunk.LevelChunkSection[] getSections() {
                return real.getSections();
            }

            @Override
            public BlockState getBlockState(net.minecraft.core.BlockPos pos) {
                return real.getBlockState(pos);
            }
        };
        assertEquals(71, Chunk.mcc$lightHeight(null, stand, 3, 5));
    }

    /** A mod's block, asked with its world and position as a loaded chunk asked it. */
    public static class ModBlock extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        final int opacity;
        BlockPos asked;

        ModBlock(int opacity) {
            super(Material.ROCK);
            this.opacity = opacity;
        }

        @Override
        public int getLightOpacity(IBlockState state, IBlockAccess world, BlockPos pos) {
            asked = pos;
            return opacity;
        }
    }

    @Test
    void aModsBlockDecidesItself() {
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze(); // a block is made; left open, as the other tests that make blocks do
        for (int opacity : new int[] {0, 3}) {
            var mod = new ModBlock(opacity);
            var modern = new Legacy1122PlainBlock(mod, BlockBehaviour.Properties.of());
            column(modern.defaultBlockState()).is(opacity == 0 ? 71 : 72, "a mod's block of opacity " + opacity);
            assertEquals(new BlockPos(3, 71, 5), mod.asked);
            mod.asked = null;
            column(modern.defaultBlockState()).chunk().getHeightValue(3, 5);
            assertEquals(new BlockPos(3, 71, 5), mod.asked, "asked every time, nothing of a mod's block is remembered");
        }
    }

    /** Rain and snow stop at what blocks movement or is a liquid, whatever light does. */
    @Test
    void precipitationDoesNotAskForLight() {
        assertEquals(72, column(Blocks.GLASS.defaultBlockState()).chunk().getPrecipitationHeight(new BlockPos(3, 0, 5)).getY());
        assertEquals(71, column(Blocks.COBWEB.defaultBlockState()).chunk().getPrecipitationHeight(new BlockPos(3, 0, 5)).getY());
        assertEquals(71, column(Blocks.TORCH.defaultBlockState()).chunk().getPrecipitationHeight(new BlockPos(3, 0, 5)).getY());
    }

    @Test
    void aGeneratorsChunkHasTheSameMap() {
        var world = column().world();
        var primer = new ChunkPrimer();
        for (int y = 0; y <= 60; y++) primer.setBlockState(3, y, 5, legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState());
        primer.setBlockState(3, 61, 5, legacyconnector.v1_12_2.net.minecraft.init.Blocks.TALLGRASS.getDefaultState());
        Chunk built = new Chunk(world, primer, 0, 0);
        assertEquals(0, built.getHeightValue(3, 5), "1.12 filled the map in generateSkylightMap, which every generator calls");
        built.generateSkylightMap();
        assertEquals(61, built.getHeightValue(3, 5));
        assertEquals(1, new Chunk(null, 0, 0).getHeightValue(3, 5), "the stand-in of a chunk that is not loaded keeps its answer");
    }
}
