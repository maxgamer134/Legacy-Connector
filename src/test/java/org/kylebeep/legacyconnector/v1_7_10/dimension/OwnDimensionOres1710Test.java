package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator;
import legacyconnector.v1_7_10.net.minecraft.block.BlockContainer;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.WorldGenBridge;

/** The ores of a mod's own dimension lie where its generators put them, once: no pass below the ground and no share of them elsewhere, whatever their class. */
@ExtendWith(NumberTablesReset.class)
class OwnDimensionOres1710Test {
    private static final Map<Block, List<TagKey<Block>>> BEFORE = new HashMap<>();
    private static Moon moon;
    private static java.lang.reflect.Field hostType;
    private static Object hostTypeBefore;

    /** One block for a moon's ores, its rock (4) and, with a tile entity, its spawner (15): as Galacticraft's BlockBasicMoon. */
    private static final class Moon extends BlockContainer {
        Moon() {
            super(Material.rock);
        }

        @Override public boolean hasTileEntity(int metadata) { return metadata == 15; }
        @Override public TileEntity createNewTileEntity(World world, int metadata) { return null; }

        @Override
        public boolean isReplaceableOreGen(World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block target) {
            return target == legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone && world.getBlockMetadata(x, y, z) == 4;
        }
    }

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).unfreeze();
        moon = new Moon();
        moon.mcc$modern = LegacyBlockAdapter.create(moon).block();
        // the host of old tile entities, which the game makes at the end of loading
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        hostType = TileEntityBridge.class.getDeclaredField("type");
        hostType.setAccessible(true);
        hostTypeBefore = hostType.get(null);
        hostType.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, moon.mcc$modern).build(null));
        for (int meta : new int[] {0, 4}) {
            var state = BlockBridge.toModern(moon, meta);
            if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
        }
        bind(Blocks.STONE, List.of(BlockTags.BASE_STONE_OVERWORLD));
    }

    @AfterAll
    static void unbind() throws ReflectiveOperationException {
        hostType.set(null, hostTypeBefore);
        BEFORE.forEach(OwnDimensionOres1710Test::bindNow);
        moon = null;
    }

    private static void bind(Block block, List<TagKey<Block>> tags) {
        BEFORE.putIfAbsent(block, block.builtInRegistryHolder().tags().toList());
        bindNow(block, tags);
    }

    private static void bindNow(Block block, List<TagKey<Block>> tags) {
        try {
            var m = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            m.setAccessible(true);
            m.invoke(block.builtInRegistryHolder(), tags);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** The moon's rock in the west, plain stone in the east. */
    private static GenRegionForTests land() throws ReflectiveOperationException {
        var region = GenRegionForTests.empty();
        // its server keeps what waits for a chunk outside the step
        Allocated.set(region.getLevel().getServer(), net.minecraft.util.thread.BlockableEventLoop.class, "pendingRunnables", new java.util.concurrent.ConcurrentLinkedQueue<>());
        for (int x = -16; x < 32; x++) for (int z = -16; z < 32; z++) for (int y = 0; y < 70; y++) {
            region.blocks.put(new BlockPos(x, y, z), x < 12 ? BlockBridge.toModern(moon, 4) : Blocks.STONE.defaultBlockState());
        }
        return region;
    }

    private static void veins(World world, long seed) {
        var random = new Random(seed);
        var vein = new WorldGenMinable(moon, 0, 8, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone);
        for (int i = 0; i < 40; i++) vein.generate(world, random, random.nextInt(16), random.nextInt(60), random.nextInt(16));
        world.setBlock(9, 65, 9, moon, 15, 2);
    }

    private static TreeSet<String> written(GenRegionForTests region) throws ReflectiveOperationException {
        var before = land().blocks;
        var out = new TreeSet<String>();
        region.blocks.forEach((p, s) -> {
            if (before.get(p) != s) out.add(p.toShortString() + " " + s);
        });
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Class<?> owner) throws ReflectiveOperationException {
        var f = owner.getDeclaredField("GENERATORS");
        f.setAccessible(true);
        return (List<Object>) f.get(null);
    }

    private static void everyOreWhereItWasPut() throws Exception {
        Class<?> deepLayer = Class.forName(WorldGenBridge.class.getPackageName() + ".DeepLayer1710");
        var normal = new ArrayList<>(list(WorldGenBridge.class));
        var deep = new ArrayList<>(list(deepLayer));
        list(WorldGenBridge.class).clear();
        list(deepLayer).clear();
        try {
            // what the two generators write by themselves
            var plain = land();
            veins(World.mcc$wrap(plain), 5);
            veins(World.mcc$wrap(plain), 6);
            var expected = written(plain);
            assertTrue(expected.stream().anyMatch(s -> Integer.parseInt(s.substring(0, s.indexOf(','))) < 12), "ores in the moon's rock");
            assertTrue(expected.stream().anyMatch(s -> Integer.parseInt(s.substring(0, s.indexOf(','))) >= 12), "ores in stone");

            var region = land();
            int[] runs = new int[2];
            var provider = (IChunkProvider) Proxy.newProxyInstance(OwnDimensionOres1710Test.class.getClassLoader(), new Class<?>[] {IChunkProvider.class}, (proxy, method, args) -> switch (method.getName()) {
                case "populate" -> {
                    runs[0]++;
                    veins(World.mcc$wrap(region), 5);
                    yield null;
                }
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "a moon's provider";
                default -> null;
            });
            IWorldGenerator other = (random, x, z, world, made, loaded) -> {
                runs[1]++;
                veins(world, 6);
            };
            WorldGenBridge.register(other, 0);
            var generator = new LegacyChunkGenerator(100, null);
            Allocated.set(generator, LegacyChunkGenerator.class, "legacy", provider);
            generator.populate(region, region.getChunk(0, 0), true);
            assertEquals("1 1", runs[0] + " " + runs[1], "each generator runs once");
            assertEquals(expected, written(region));
        } finally {
            list(WorldGenBridge.class).clear();
            list(WorldGenBridge.class).addAll(normal);
            list(deepLayer).clear();
            list(deepLayer).addAll(deep);
            var lines = WorldGenBridge.class.getDeclaredField("lines");
            lines.setAccessible(true);
            lines.set(null, null);
        }
    }

    @Test
    void untagged() throws Exception {
        everyOreWhereItWasPut();
    }

    @Test
    void taggedAsOres() throws Exception {
        bindNow(moon.mcc$modern, List.of(Tags.Blocks.ORES));
        everyOreWhereItWasPut();
    }

    /** Past the chunks its populator may write the ore waits for its chunk, in the rock that waits there. */
    @Test
    void pastTheChunksOfThePopulator() throws Exception {
        for (var tags : List.of(List.<TagKey<Block>>of(), List.of(Tags.Blocks.ORES))) {
            bindNow(moon.mcc$modern, tags);
            var region = land();
            World world = World.mcc$wrap(region);
            BlockState rock = BlockBridge.toModern(moon, 4), ore = BlockBridge.toModern(moon, 0);
            var far = new BlockPos(40, 30, 5);
            world.setBlock(40, 30, 5, moon, 4, 2);
            assertSame(rock, DeferredGenWrites.pendingState(region.getLevel(), far));
            world.setBlock(40, 30, 5, moon, 0, 2);
            assertSame(ore, DeferredGenWrites.pendingState(region.getLevel(), far));
        }
    }
}
