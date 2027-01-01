package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.IWorldGenerator;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.neoforge.common.Tags;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityBlock;
import testmod1122.Seeded1122;

/** The ores of a mod's own dimension lie where its generators put them, once, whatever their class. As in 1.7.10's dimensions. */
@ExtendWith(NumberTablesReset.class)
class OwnDimensionOres1122Test {
    @TempDir
    static Path saves;

    /** One block for a moon's ores, its rock (4) and, with a tile entity, its spawner (15). */
    private static final class Moon extends Block {
        static final PropertyInteger KIND = PropertyInteger.create("kind", 0, 15);

        Moon() {
            super(Material.ROCK);
        }

        @Override public BlockStateContainer createBlockState() { return new BlockStateContainer(this, KIND); }
        @Override public int getMetaFromState(IBlockState state) { return state.getValue(KIND); }
        @Override public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(KIND, meta); }
        @Override public boolean hasTileEntity(IBlockState state) { return state.getValue(KIND) == 15; }
    }

    private static List<TagKey<net.minecraft.world.level.block.Block>> bind(net.minecraft.world.level.block.Block block, List<TagKey<net.minecraft.world.level.block.Block>> tags) throws ReflectiveOperationException {
        var before = block.builtInRegistryHolder().tags().toList();
        var m = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        m.setAccessible(true);
        m.invoke(block.builtInRegistryHolder(), tags);
        return before;
    }

    @SuppressWarnings("unchecked")
    private static List<IWorldGenerator> generators() throws ReflectiveOperationException {
        var field = GameRegistry.class.getDeclaredField("WORLD_GENERATORS");
        field.setAccessible(true);
        return (List<IWorldGenerator>) field.get(null);
    }

    private static void veins(World world, Moon moon) {
        var random = new Random(5);
        var vein = new WorldGenMinable(moon.getStateFromMeta(0), 8, s -> s.getBlock() == moon ? moon.getMetaFromState(s) == 4 : s.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE);
        for (int i = 0; i < 40; i++) {
            vein.generate(world, random, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(random.nextInt(16), random.nextInt(60), random.nextInt(16)));
        }
    }

    private static TreeSet<String> written(GenRegionForTests region, Map<BlockPos, net.minecraft.world.level.block.state.BlockState> land) {
        var out = new TreeSet<String>();
        region.blocks.forEach((p, s) -> {
            if (land.get(p) != s) out.add(p.toShortString() + " " + s);
        });
        return out;
    }

    @Test
    void everyOreWhereItWasPut() throws Exception {
        GameForTests.boot();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).unfreeze();
        var moon = new Moon();
        moon.setRegistryName(new ResourceLocation("ores", "moon"));
        var host = new Legacy1122EntityBlock(moon, BlockBehaviour.Properties.of());
        moon.mcc$modern = host;
        var land = new HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (int x = -16; x < 32; x++) for (int z = -16; z < 32; z++) for (int y = 0; y < 70; y++) {
            land.put(new BlockPos(x, y, z), x < 12 ? host.defaultBlockState().setValue(Legacy1122BlockCore.META, 4) : Blocks.STONE.defaultBlockState());
        }
        var stone = bind(Blocks.STONE, List.of(BlockTags.BASE_STONE_OVERWORLD));
        var others = List.copyOf(generators());
        try (var access = LevelStorageSource.createDefault(saves).createAccess("a")) {
            var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
            Allocated.set(level.getServer(), MinecraftServer.class, "storageSource", access);
            World.mcc$set$provider(WorldBridge1122.wrap(level), new Seeded1122(() -> 4711L));
            for (var tags : List.of(List.<TagKey<net.minecraft.world.level.block.Block>>of(), List.of(Tags.Blocks.ORES))) {
                bind(host, tags);
                var plain = GenRegionForTests.empty().in(level);
                plain.blocks = new HashMap<>(land);
                try (var step = WorldBridge1122.generation(plain)) {
                    veins(step.world(), moon); // what the generator writes by itself
                }
                var expected = written(plain, land);
                assertTrue(expected.size() > 100, expected.size() + " ores");

                var runs = new ArrayList<Integer>();
                generators().clear();
                GameRegistry.registerWorldGenerator((random, x, z, world, made, provider) -> {
                    runs.add(x);
                    veins(world, moon);
                }, 0);
                var region = GenRegionForTests.empty().in(level);
                region.blocks = new HashMap<>(land);
                WorldGenBridge1122.decorateModDimension(region, 0, 0);
                assertEquals(1, runs.size(), "the generator runs once");
                assertEquals(expected, written(region, land));
            }
        } finally {
            generators().clear();
            generators().addAll(others);
            bind(Blocks.STONE, stone);
        }
    }
}
