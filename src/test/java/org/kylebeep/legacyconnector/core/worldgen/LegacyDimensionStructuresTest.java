package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenerator;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureBoundingBox;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureComponent;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureStart;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceOrTagKeyArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/**
 * {@code /locate} in a dimension a mod generates itself: one populate builds ores, trees and several buildings, and each building is found where it stands.
 * The classes here say {@code enter} and {@code exit} as the loader writes it into a mod's ({@code BuildingMarks}).
 */
class LegacyDimensionStructuresTest {
    private static final ResourceLocation TOWER = id("tower"), HALL = id("hall"), MINE = id("mine");
    private static final long NONE = Long.MIN_VALUE;

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mymod", path);
    }

    /** A cube of a block, each side {@code size} long. */
    private static class Cube extends WorldGenerator {
        final Block block;
        final int size;

        Cube(Block block, int size) {
            this.block = block;
            this.size = size;
        }

        /** As a village of a mod calls its houses: not through {@code generate}. */
        boolean build(World world, Random random, int x, int y, int z) {
            LegacyDimensionStructures.enter(this);
            try {
                for (int i = 0; i < size * size * size; i++) world.setBlock(x + i % size, y + i / size % size, z + i / size / size, block, 0, 2);
                more(world, random, x, y, z);
                return true;
            } finally {
                LegacyDimensionStructures.exit(this);
            }
        }

        void more(World world, Random random, int x, int y, int z) {
        }

        @Override
        public boolean generate(World world, Random random, int x, int y, int z) {
            return build(world, random, x, y, z);
        }
    }

    private static final class Tower extends Cube {
        Tower() {
            super(Blocks.brick_block, 4);
        }
    }

    /** Has a tower at its side. */
    private static final class Hall extends Cube {
        Hall() {
            super(Blocks.brick_block, 4);
        }

        @Override
        void more(World world, Random random, int x, int y, int z) {
            new Tower().generate(world, random, x + 4, y, z);
        }
    }

    private static final class Broken extends Cube {
        Broken() {
            super(Blocks.brick_block, 4);
        }

        @Override
        void more(World world, Random random, int x, int y, int z) {
            throw new IllegalStateException("the mod's bug");
        }
    }

    /** A structure class of no id: an ore, a tree. */
    private static final class Vein extends Cube {
        Vein() {
            super(Blocks.brick_block, 4);
        }
    }

    private static final class Shaft extends StructureComponent {
        Shaft(int x1, int x2) {
            boundingBox = new StructureBoundingBox(x1, 20, 0, x2, 25, 5);
        }

        @Override public void writeStructureToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) { }
        @Override public void readStructureFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) { }

        @Override
        public boolean addComponentParts(World world, Random random, StructureBoundingBox box) {
            LegacyDimensionStructures.enter(this);
            for (int x = Math.max(box.minX, boundingBox.minX); x <= Math.min(box.maxX, boundingBox.maxX); x++) {
                for (int y = 20; y <= 25; y++) for (int z = 0; z <= 5; z++) world.setBlock(x, y, z, Blocks.brick_block, 0, 2);
            }
            LegacyDimensionStructures.exit(this);
            return true;
        }
    }

    private static final class Mine extends StructureStart {
        @SuppressWarnings("unchecked")
        Mine() {
            components.add(new Shaft(0, 15));
            components.add(new Shaft(16, 31));
            updateBoundingBox();
        }
    }

    private static Object generatorType, markerType;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        generatorType = LegacyGeneratorStructure.TYPE;
        markerType = LegacyMarkerPiece.TYPE;
        if (LegacyGeneratorStructure.TYPE == null) LegacyGeneratorStructure.TYPE = () -> LegacyGeneratorStructure.CODEC;
        if (LegacyMarkerPiece.TYPE == null) LegacyMarkerPiece.TYPE = (context, tag) -> null;
        LegacyStructureClasses.known(Map.of(Tower.class.getName(), TOWER, Broken.class.getName(), TOWER, Hall.class.getName(), HALL, Shaft.class.getName(), MINE));
    }

    @AfterAll
    @SuppressWarnings("unchecked")
    static void restore() {
        LegacyGeneratorStructure.TYPE = (net.minecraft.world.level.levelgen.structure.StructureType<LegacyGeneratorStructure>) generatorType;
        LegacyMarkerPiece.TYPE = (net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType) markerType;
        LegacyStructureClasses.known(Map.of());
    }

    private final Random random = new Random(1);
    private GenRegionForTests region;
    private LegacyStructureIndex index;
    private World world;

    @BeforeEach
    void chunk() throws Exception {
        region = GenRegionForTests.empty();
        world = World.mcc$wrap(region);
        LegacyStructureIndex.open(region.getLevel(), index = new LegacyStructureIndex());
    }

    @AfterEach
    void nothingIsLeftOnTheThread() {
        assertNull(LegacyDimensionStructures.suspend());
        assertNull(LegacyGeneratorStructures.observed());
        assertFalse(LegacyStructureFiles.noting(region));
    }

    private void populate(Runnable build) {
        var scope = LegacyDimensionStructures.begin(region, null);
        try {
            build.run();
        } finally {
            LegacyDimensionStructures.end(scope);
        }
    }

    private String found(ResourceLocation id, int x, int z) {
        long at = index.nearest(id, x, z);
        return at == NONE ? "none" : BlockPos.getX(at) + " " + BlockPos.getZ(at);
    }

    @Test
    void eachBuildingOfOnePopulateIsFoundWhereItStands() {
        populate(() -> {
            new Vein().generate(world, random, 0, 5, 0);
            new Tower().build(world, random, 0, 70, 0);
            new Tower().generate(world, random, 10, 70, 10);
            new Hall().generate(world, random, 0, 70, 10);
        });
        assertEquals("1 1", found(TOWER, 0, 0));
        assertEquals("11 11", found(TOWER, 12, 12));
        assertEquals("3 11", found(HALL, 0, 10), "the tower at its side is part of it");
        assertEquals("1 1", found(TOWER, 5, 6), "and no tower of its own");
    }

    @Test
    void oresTreesAndSmallThingsAreNotRecorded() {
        populate(() -> {
            new Vein().generate(world, random, 0, 5, 0);
            new Cube(Blocks.log, 4).generate(world, random, 0, 70, 0);
            for (int i = 0; i < 60; i++) world.setBlock(i % 16, 80, i / 16, Blocks.brick_block, 0, 2); // a road the provider lays itself
        });
        for (var id : List.of(TOWER, HALL, MINE)) assertEquals("none", found(id, 0, 0));
    }

    @Test
    void outsideAPopulateNothingIsRecorded() {
        new Tower().generate(world, random, 0, 70, 0);
        assertEquals("none", found(TOWER, 0, 0));
    }

    @Test
    void theBlocksAreTheSame() throws Exception {
        Runnable all = () -> {
            new Vein().generate(world, random, 0, 5, 0);
            new Hall().generate(world, random, 0, 70, 10);
            new Mine().generateStructure(world, random, new StructureBoundingBox(0, 0, 15, 15));
        };
        all.run();
        Map<BlockPos, BlockState> plain = new HashMap<>(region.blocks);
        chunk();
        populate(all);
        assertEquals(plain, region.blocks);
    }

    @Test
    void aBuildingThatFailsEndsAndTheNextIsItsOwn() {
        populate(() -> {
            assertThrows(IllegalStateException.class, () -> new Broken().generate(world, random, 0, 70, 0));
            new Hall().generate(world, random, 0, 70, 10);
        });
        assertEquals("1 1", found(TOWER, 0, 0), "what stands of it");
        assertEquals("3 11", found(HALL, 0, 0));
    }

    /** A legacy start builds its pieces chunk by chunk. */
    @Test
    void aStartOfSeveralChunksIsOneStructure() {
        Mine mine = new Mine();
        populate(() -> mine.generateStructure(world, random, new StructureBoundingBox(0, 0, 15, 15)));
        assertEquals("15 2", found(MINE, 0, 0));
        populate(() -> mine.generateStructure(world, random, new StructureBoundingBox(16, 0, 31, 15)));
        assertEquals("15 2", found(MINE, 0, 0));
        assertEquals("15 2", found(MINE, 31, 0));
    }

    @Test
    void aCallThatWasUndoneIsNotRecorded() {
        populate(() -> {
            new Tower().generate(world, random, 0, 70, 0);
            int mark = LegacyDimensionStructures.mark();
            new Hall().generate(world, random, 0, 70, 10);
            LegacyDimensionStructures.undone(region, mark);
        });
        assertEquals("1 1", found(TOWER, 0, 0));
        assertEquals("none", found(HALL, 0, 0));
    }

    /** A chunk populated from inside another's populate (a mod that loads a chunk) does not take its building along. */
    @Test
    void aPopulateInsideAnother() throws Exception {
        GenRegionForTests other = GenRegionForTests.empty();
        var there = new LegacyStructureIndex();
        LegacyStructureIndex.open(other.getLevel(), there);
        World otherWorld = World.mcc$wrap(other);
        populate(() -> {
            var scope = LegacyDimensionStructures.begin(other, null);
            new Hall().generate(otherWorld, random, 0, 70, 0);
            LegacyDimensionStructures.end(scope);
            new Tower().generate(world, random, 0, 70, 0);
        });
        assertEquals("1 1", found(TOWER, 0, 0));
        assertEquals("none", found(HALL, 0, 0));
        assertFalse(there.nearest(HALL, 0, 0) == NONE);
    }

    @Test
    void chunksOfSeveralThreads() throws Exception {
        List<Thread> threads = new ArrayList<>();
        List<Throwable> failed = java.util.Collections.synchronizedList(new ArrayList<>());
        for (int t = 0; t < 6; t++) {
            GenRegionForTests own = GenRegionForTests.empty();
            Allocated.set(own, GenRegionForTests.class, "level", region.getLevel());
            int at = t;
            Thread thread = new Thread(() -> {
                try {
                    World w = World.mcc$wrap(own);
                    for (int i = 0; i < 40; i++) {
                        var scope = LegacyDimensionStructures.begin(own, null);
                        new Tower().generate(w, new Random(i), at, 40 + i, at);
                        new Hall().generate(w, new Random(i), at, 40 + i, at + 8);
                        LegacyDimensionStructures.end(scope);
                        own.blocks.clear();
                    }
                } catch (Throwable e) {
                    failed.add(e);
                }
            });
            threads.add(thread);
            thread.start();
        }
        for (Thread thread : threads) thread.join();
        assertEquals(List.of(), failed);
        for (int t = 0; t < 6; t++) assertEquals((t + 1) + " " + (t + 1), found(TOWER, t + 1, t + 1));
    }

    // ------------------------------------------------------------------ the command

    /** The game's command counts here how often it is asked. */
    private final AtomicInteger walks = new AtomicInteger();
    private final List<String> answers = new ArrayList<>();

    private CommandDispatcher<CommandSourceStack> dispatcher(Class<?> generator) throws Exception {
        ServerLevel level = region.getLevel();
        var chunks = Allocated.of(ServerChunkCache.class);
        var map = Allocated.of(ChunkMap.class);
        Allocated.set(map, ChunkMap.class, "worldGenContext", new net.minecraft.world.level.chunk.status.WorldGenContext(level,
                (net.minecraft.world.level.chunk.ChunkGenerator) Allocated.of(generator), null, null, null));
        Allocated.set(chunks, ServerChunkCache.class, "chunkMap", map);
        Allocated.set(level, ServerLevel.class, "chunkSource", chunks);

        var structures = new MappedRegistry<Structure>(Registries.STRUCTURE, com.mojang.serialization.Lifecycle.stable());
        var settings = new Structure.StructureSettings(HolderSet.direct());
        structures.register(key("tower"), new LegacyGeneratorStructure(settings, "class:tower"), RegistrationInfo.BUILT_IN);
        var temple = structures.register(key("temple"), Allocated.of(net.minecraft.world.level.levelgen.structure.structures.DesertPyramidStructure.class), RegistrationInfo.BUILT_IN);
        var mine = structures.register(key("mine"), new LegacyStructure(settings, "mine"), RegistrationInfo.BUILT_IN);
        structures.freeze();
        structures.bindTags(Map.of(tag("ours"), List.of(structures.getHolderOrThrow(key("tower")), mine), tag("mixed"), List.of(mine, temple)));
        Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "registries",
                new net.minecraft.core.LayeredRegistryAccess<>(List.of(RegistryLayer.values())).replaceFrom(RegistryLayer.WORLDGEN, new RegistryAccess.ImmutableRegistryAccess(List.of(structures)).freeze()));

        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        dispatcher.register(Commands.literal("locate").then(Commands.literal("structure")
                .then(Commands.argument("structure", ResourceOrTagKeyArgument.resourceOrTagKey(Registries.STRUCTURE)).executes(c -> -walks.incrementAndGet()))));
        LegacyStructureIndex.wrap(dispatcher);
        return dispatcher;
    }

    private static ResourceKey<Structure> key(String path) {
        return ResourceKey.create(Registries.STRUCTURE, id(path));
    }

    private static TagKey<Structure> tag(String path) {
        return TagKey.create(Registries.STRUCTURE, id(path));
    }

    private CommandSourceStack source() {
        return new CommandSourceStack(new CommandSource() {
            @Override public void sendSystemMessage(Component message) { answers.add(message.toString()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        }, new Vec3(0, 70, 0), Vec2.ZERO, region.getLevel(), 2, "test", Component.literal("test"), region.getLevel().getServer(), null);
    }

    @Test
    void locateInAModsDimensionAnswersFromTheIndexAlone() throws Exception {
        var dispatcher = dispatcher(org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.class);
        for (String asked : List.of("mymod:tower", "mymod:mine", "#mymod:ours")) {
            var e = assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("locate structure " + asked, source()));
            // only the mod's own code builds the tower: the answer says that it may still come
            String answer = asked.equals("mymod:tower") ? LegacyStructureIndex.NOT_BUILT : "commands.locate.structure.not_found";
            assertTrue(e.getRawMessage().toString().contains(answer), e.getRawMessage().toString());
        }
        assertEquals(0, walks.get(), "no walk over the chunks for what no chunk has");
        LegacyStructureIndex.record(region.getLevel(), id("mine"), 30, 40);
        assertEquals(50, dispatcher.execute("locate structure mymod:mine", source()));
        assertEquals(50, dispatcher.execute("locate structure #mymod:ours", source()));
        assertEquals(2, answers.size());
        // what the index does not know all of stays the game's
        assertEquals(-1, dispatcher.execute("locate structure mymod:temple", source()));
        assertEquals(-2, dispatcher.execute("locate structure #mymod:mixed", source()));
        assertEquals(-3, dispatcher.execute("locate structure mymod:no_such_thing", source()));
    }

    @Test
    void elsewhereTheGameIsAskedAsBefore() throws Exception {
        var dispatcher = dispatcher(net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class);
        assertEquals(-1, dispatcher.execute("locate structure mymod:mine", source()));
        // every build of the tower is recorded, in the game's dimensions too: nothing to search for
        var e = assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("locate structure mymod:tower", source()));
        assertTrue(e.getRawMessage().toString().contains(LegacyStructureIndex.NOT_BUILT), e.getRawMessage().toString());
        assertEquals(1, walks.get());
        LegacyStructureIndex.record(region.getLevel(), TOWER, 30, 40);
        assertEquals(50, dispatcher.execute("locate structure mymod:tower", source()));
    }
}
