package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenScatteredFeature;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenStructure;
import legacyconnector.v1_7_10.net.minecraft.world.gen.structure.MapGenVillage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** 1.7.10's structure finders answered from the saved starts of the world; the modern game builds those structures and keeps each start in its chunk only. */
@Timeout(60)
class KnownStartsTest {
    private static final String[] NAMES = {"desert_pyramid", "swamp_hut", "village_plains", "igloo"};
    private BlocksLevel level;
    private World world;
    private final Map<String, Structure> structures = new HashMap<>();
    private StructureStart standing;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static class Piece extends StructurePiece {
        Piece(BoundingBox box) {
            super(StructurePieceType.DESERT_PYRAMID_PIECE, 0, box);
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {}

        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pos) {}
    }

    /** The game's own question, answered with the one building that stands. */
    private static class Standing extends StructureManager {
        private KnownStartsTest of;

        private Standing() {
            super(null, null, null);
        }

        @Override
        public List<StructureStart> startsForStructure(SectionPos at, Structure structure) {
            return of.standing != null && of.standing.getStructure() == structure ? List.of(of.standing) : List.of();
        }
    }

    @BeforeEach
    void aWorld() throws Exception {
        level = BlocksLevel.of(new HashMap<>()).withServer().withWorldData();
        var registry = new MappedRegistry<Structure>(Registries.STRUCTURE, Lifecycle.stable());
        for (String name : NAMES) {
            Structure s = OwnLandForTests.fossil(OwnLandForTests.biome(), Map.of());
            structures.put(name, s);
            registry.register(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.withDefaultNamespace(name)), s, RegistrationInfo.BUILT_IN);
        }
        Allocated.set(level, BlocksLevel.class, "registries", new RegistryAccess.ImmutableRegistryAccess(List.of(registry)));
        var manager = Allocated.of(Standing.class);
        manager.of = this;
        Allocated.set(level, ServerLevel.class, "structureManager", manager);
        KnownStarts.open(level, new KnownStarts());
        world = new WorldServer(level) {};
        level.legacyconnector$setSlot1710(world);
    }

    private StructureStart start(String name, int cx, int cz, int y) {
        int x = cx * 16, z = cz * 16;
        return new StructureStart(structures.get(name), new ChunkPos(cx, cz), 0, new PiecesContainer(List.of(new Piece(new BoundingBox(x, y, z, x + 20, y + 10, z + 20)))));
    }

    private void laidOut(StructureStart start) throws Exception {
        var chunk = GenRegionForTests.empty().getChunk(start.getChunkPos().x, start.getChunkPos().z);
        chunk.setStartForStructure(start.getStructure(), start);
        KnownStarts.available(level, chunk);
    }

    private static String at(ChunkPosition p) {
        return p == null ? "none" : p.chunkPosX + " " + p.chunkPosY + " " + p.chunkPosZ;
    }

    @Test
    void theFinderKnowsTheGamesBuildings() throws Exception {
        assertEquals("none", at(new MapGenScatteredFeature().getNearestInstance(world, 0, 64, 0)));
        laidOut(start("desert_pyramid", 50, 7, 64));
        laidOut(start("swamp_hut", 20, 7, 64));
        laidOut(start("village_plains", 1, 1, 64));
        laidOut(start("igloo", 2, 2, 64));
        assertEquals("330 69 122", at(new MapGenScatteredFeature().getNearestInstance(world, 0, 64, 0)), "the nearer of the two that 1.7.10 had");
        assertEquals("810 69 122", at(new MapGenScatteredFeature().getNearestInstance(world, 900, 64, 0)));
        assertEquals("26 69 26", at(new MapGenVillage().getNearestInstance(world, 0, 64, 0)));
    }

    /** A generator asks while land is made, from the thread that makes it; nothing is loaded for the answer. */
    @Test
    void aGeneratorMayAskWhileLandIsMade() throws Exception {
        laidOut(start("desert_pyramid", 50, 7, 64));
        World region = World.mcc$wrap(GenRegionForTests.empty().in(level));
        var found = new AtomicReference<String>();
        Thread worker = new Thread(() -> found.set(at(new MapGenScatteredFeature().getNearestInstance(region, 0, 64, 0))));
        worker.setDaemon(true);
        worker.start();
        worker.join(20_000);
        assertEquals("810 69 122", found.get());
    }

    @Test
    void aBuildingTakenOutAgainIsNotKnown() throws Exception {
        StructureStart start = start("desert_pyramid", 50, 7, 64);
        laidOut(start);
        KnownStarts.available(level, GenRegionForTests.empty().getChunk(50, 7));
        assertEquals("none", at(new MapGenScatteredFeature().getNearestInstance(world, 0, 64, 0)));
    }

    /** The game writes a piece's moved box into its start when it builds it: a mod that notes buildings by their place would see a second one. */
    @Test
    void aBuildingKeepsThePlaceItWasFirstGiven() throws Exception {
        laidOut(start("desert_pyramid", 50, 7, 64));
        laidOut(start("desert_pyramid", 50, 7, 80));
        assertEquals("810 69 122", at(new MapGenScatteredFeature().getNearestInstance(world, 0, 64, 0)));
    }

    @Test
    void theListIsSaved() throws Exception {
        var known = new KnownStarts();
        KnownStarts.open(level, known);
        laidOut(start("desert_pyramid", 50, -7, 64));
        assertTrue(known.isDirty());
        KnownStarts.open(level, KnownStarts.load(known.save(new CompoundTag(), null), null));
        assertEquals("810 69 -102", at(new MapGenScatteredFeature().getNearestInstance(world, 0, 64, 0)));
    }

    /** OpenModsLib and others read the finders out of the overworld's generator. */
    @Test
    void theOverworldsGeneratorHasItsFinders() throws Exception {
        laidOut(start("village_plains", 1, 1, 64));
        laidOut(start("desert_pyramid", 50, 7, 64));
        var generator = (legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderGenerate) org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaChunkProvider1710.providerFor(world);
        assertEquals("26 69 26", at(generator.villageGenerator.getNearestInstance(world, 0, 64, 0)));
        assertEquals("810 69 122", at(generator.scatteredFeatureGenerator.getNearestInstance(world, 0, 64, 0)));
        assertEquals("none", at(generator.mineshaftGenerator.getNearestInstance(world, 0, 64, 0)));
        standing = start("village_plains", 1, 1, 64);
        assertTrue(generator.villageGenerator.hasStructureAt(20, 66, 20), "it knows its world before the first search");
    }

    private static class OfAMod extends MapGenScatteredFeature {
        @Override public boolean canSpawnStructureAtCoords(int x, int z) { return false; }
    }

    @Test
    void aModsOwnGeneratorAnswersForItself() throws Exception {
        laidOut(start("desert_pyramid", 50, 7, 64));
        assertEquals("none", at(new OfAMod().getNearestInstance(world, 0, 64, 0)));
    }

    @Test
    void whetherAPlaceIsInside() {
        var own = new MapGenScatteredFeature();
        assertFalse(own.hasStructureAt(805, 66, 120), "no world yet");
        MapGenStructure.mcc$of(world, own);
        standing = start("desert_pyramid", 50, 7, 64);
        assertTrue(own.hasStructureAt(805, 66, 120));
        assertFalse(own.hasStructureAt(805, 90, 120), "above it");
        assertTrue(own.func_142038_b(805, 90, 120), "its column");
        assertFalse(own.func_143030_a(805, 66, 120), "no witch hut");
        standing = start("swamp_hut", 50, 7, 64);
        assertTrue(own.func_143030_a(805, 66, 120));
    }

    /** 1.7.10 answered 0 for the height in a chunk that is not loaded, and a building known ahead of its chunk got nothing put on top. */
    @Test
    void landThatIsNotThereHasHeightNought() throws Exception {
        var region = GenRegionForTests.readable().in(level);
        level.asking(new ChunkPos(9, 0));
        region.blocks.put(new BlockPos(20, 70, 3), Blocks.STONE.defaultBlockState());
        World making = World.mcc$wrap(region);
        // as in the game: on the server thread a region whose step isn't running is over
        var heights = new AtomicReference<String>();
        Thread worker = new Thread(() -> heights.set(making.getHeightValue(20, 3) + " " + making.getHeightValue(35, 3) + " " + making.getHeightValue(147, 3)));
        worker.setDaemon(true);
        worker.start();
        worker.join(20_000);
        assertEquals("71 0 0", heights.get(), "the chunk beside has land, the next one only its structure starts, and the region has no chunk of the last");
    }
}
