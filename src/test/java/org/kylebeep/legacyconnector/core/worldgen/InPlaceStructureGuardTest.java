package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** What an old generator may do where a village stands: build on the open ground around the houses, and hear of it when its build is undone. */
class InPlaceStructureGuardTest {
    private static final List<String> GONE = new ArrayList<>();
    /** What stood in the place of each block that was told, with its tile entity. */
    private static final List<String> SEEN = new ArrayList<>();
    private static Told told;
    private static Ore ore;
    private static Runnable onGone;

    /** A block with a tile entity that notes what it is told. */
    private static final class Told extends Block implements EntityBlock, InPlaceStructureGuard.TakenBack {
        Told() {
            super(BlockBehaviour.Properties.of());
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return null;
        }

        @Override
        public void mcc$takenBack(WorldGenRegion region, BlockPos pos, BlockState state) {
            if (onGone != null) onGone.run();
            SEEN.add((region.getBlockState(pos).is(this) ? "itself " : region.getBlockState(pos).isAir() ? "air " : "another ") + region.getChunk(pos).getBlockEntity(pos));
            GONE.add(pos.toShortString() + " " + (InPlaceStructureGuard.refusedTile(region, pos, s -> null) == null ? "placed" : "refused"));
        }
    }

    /** Immersive Engineering's ore block (1.7.10): of a class with tile entities, and none in any state. */
    private static final class Ore extends Block implements EntityBlock, InPlaceStructureGuard.TakenBack {
        Ore() {
            super(BlockBehaviour.Properties.of());
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return null;
        }

        @Override
        public void mcc$takenBack(WorldGenRegion region, BlockPos pos, BlockState state) {
        }

        @Override
        public boolean mcc$holdsTileEntity(BlockState state) {
            return false;
        }
    }

    private static final class House extends StructurePiece {
        House(BoundingBox box) {
            super(null, 0, box);
        }

        @Override protected void addAdditionalSaveData(net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext c, net.minecraft.nbt.CompoundTag t) { }
        @Override public void postProcess(net.minecraft.world.level.WorldGenLevel l, net.minecraft.world.level.StructureManager m, net.minecraft.world.level.chunk.ChunkGenerator g,
                                          net.minecraft.util.RandomSource r, BoundingBox b, ChunkPos c, BlockPos p) { }
    }

    private GenRegionForTests region;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        told = new Told();
        ore = new Ore();
    }

    /** An ore vein in stone is no building, whatever class its block has: it became a place /locate finds in every chunk until recording stopped. */
    @Test
    void anOreOfAClassWithTileEntitiesIsNoBuildingInStone() {
        var stone = Blocks.STONE.defaultBlockState();
        assertTrue(ore.defaultBlockState().hasBlockEntity());
        assertEquals(false, InPlaceStructureGuard.isBuild(stone, ore.defaultBlockState()));
        assertTrue(InPlaceStructureGuard.isBuild(stone, told.defaultBlockState()));
        assertTrue(InPlaceStructureGuard.isBuild(Blocks.AIR.defaultBlockState(), ore.defaultBlockState()));
        var seen = new LegacyGeneratorStructures.Observation(null, null, null);
        for (int x = 0; x < 110; x++) seen.record(new BlockPos(x, 10, 0), stone, ore.defaultBlockState());
        assertEquals(0, seen.builds);
        assertEquals(0, seen.made);
    }

    /** A mod's own ice with a few spawn blocks in it (a dragon's lair) is a structure when a structure class of the mod built it. */
    @Test
    void aStructureClassNeedsOneBlockThatIsNotNatural() {
        assertEquals(false, LegacyGeneratorStructures.isStructure(131, 4, 131, false));
        assertTrue(LegacyGeneratorStructures.isStructure(131, 4, 131, true));
        assertEquals(false, LegacyGeneratorStructures.isStructure(131, 0, 131, true)); // a glacier
        assertEquals(false, LegacyGeneratorStructures.isStructure(10, 4, 10, true));
        assertEquals(false, LegacyGeneratorStructures.isStructure(60, 1, 60, true)); // a tree with an odd block
    }

    /** Gravel ground at y 9 under the whole chunk, a cobblestone path at x 0, and a village piece whose box takes in x 0-7 from y 5 to 40. */
    @BeforeEach
    void village() throws ReflectiveOperationException {
        GONE.clear();
        SEEN.clear();
        onGone = null;
        region = GenRegionForTests.readable();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) region.blocks.put(new BlockPos(x, 9, z), (x == 0 ? Blocks.COBBLESTONE : Blocks.GRAVEL).defaultBlockState());
        var structure = Allocated.of(JigsawStructure.class);
        var start = new StructureStart(structure, new ChunkPos(0, 0), 0, new PiecesContainer(List.of(new House(new BoundingBox(0, 5, 0, 7, 40, 15)))));
        region.getChunk(0, 0).setAllReferences(Map.of(structure, new LongOpenHashSet(new long[] {ChunkPos.asLong(0, 0)})));
        region.getChunk(0, 0).setStartForStructure(structure, start);
    }

    private boolean place(int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        return InPlaceStructureGuard.allowWrite(region, pos, state) && region.setBlock(pos, state, 2);
    }

    /** A write that left its generation region and waited for the chunk is asked when it is placed: it had passed by the rule, and it cleared buildings. */
    @Test
    void aWriteThatWaitedForTheChunkDoesNotClearTheHouse() {
        InPlaceStructureGuard.run(region, this, () -> { });
        BlockPos wall = new BlockPos(3, 12, 3);
        region.blocks.put(wall, Blocks.OAK_PLANKS.defaultBlockState());
        var air = Blocks.AIR.defaultBlockState();
        assertTrue(InPlaceStructureGuard.refusesHeld(region.getLevel(), region, wall, air));
        assertEquals(false, InPlaceStructureGuard.refusesHeld(region.getLevel(), region, new BlockPos(12, 12, 3), air), "beside the house");
        assertEquals(false, InPlaceStructureGuard.refusesHeld(region.getLevel(), region, new BlockPos(5, 30, 5), Blocks.STONE.defaultBlockState()), "open ground");
    }

    @Test
    void openGroundAroundTheHousesIsBuiltOn() {
        int[] placed = {0};
        InPlaceStructureGuard.run(region, this, () -> {
            for (int y = 10; y < 40; y++) if (place(3, y, 3, Blocks.STONE.defaultBlockState())) placed[0]++;
        });
        assertEquals(30, placed[0]);
        assertTrue(region.getBlockState(new BlockPos(3, 39, 3)).is(Blocks.STONE));
        assertTrue(GONE.isEmpty());
    }

    /** A block that marks a place, starts what belongs there and takes itself away (or turns into another) did so beside a mineshaft too: it never stayed. */
    @Test
    void aMarkerInTheRockOfAStructureGoesAgain() {
        BlockPos gone = new BlockPos(3, 9, 3), turned = new BlockPos(4, 9, 3), told = new BlockPos(5, 9, 3), wall = new BlockPos(0, 9, 3);
        InPlaceStructureGuard.run(region, this, () -> {
            assertTrue(place(3, 9, 3, Blocks.GOLD_BLOCK.defaultBlockState()));
            place(3, 9, 3, Blocks.AIR.defaultBlockState());
            assertTrue(place(4, 9, 3, Blocks.GOLD_BLOCK.defaultBlockState()));
            assertTrue(place(4, 9, 3, Blocks.MOSSY_COBBLESTONE.defaultBlockState()), "the rock may turn into another block, in two steps too");
            assertTrue(place(5, 9, 3, InPlaceStructureGuardTest.told.defaultBlockState()));
            place(5, 9, 3, Blocks.AIR.defaultBlockState());
            assertEquals(false, place(0, 9, 3, Blocks.AIR.defaultBlockState()), "the structure's own block");
        });
        assertTrue(region.getBlockState(gone).is(Blocks.GRAVEL), () -> "" + region.getBlockState(gone));
        assertTrue(region.getBlockState(turned).is(Blocks.MOSSY_COBBLESTONE));
        assertTrue(region.getBlockState(told).is(Blocks.GRAVEL));
        assertEquals(1, GONE.size(), "a block with a tile entity hears that it goes, once");
        assertTrue(region.getBlockState(wall).is(Blocks.COBBLESTONE));
    }

    /** What the call built on open ground it may also take down again. */
    @Test
    void aBlockOnOpenGroundMayBeTakenAwayAgain() {
        InPlaceStructureGuard.run(region, this, () -> {
            for (int y = 10; y < 16; y++) assertTrue(place(3, y, 3, Blocks.STONE.defaultBlockState()));
            for (int y = 10; y < 15; y++) assertTrue(place(3, y, 3, Blocks.AIR.defaultBlockState()));
        });
        assertTrue(region.getBlockState(new BlockPos(3, 12, 3)).isAir());
        assertTrue(region.getBlockState(new BlockPos(3, 15, 3)).is(Blocks.STONE));
    }

    @Test
    void aPathIsNotAndTheBuildIsUndoneAndTold() {
        var made = new ArrayList<BlockEntity>();
        InPlaceStructureGuard.run(region, this, () -> {
            for (int y = 10; y < 13; y++) place(0, y, 3, Blocks.STONE.defaultBlockState());
            place(10, 10, 3, told.defaultBlockState());
            BlockPos core = new BlockPos(0, 20, 4);
            assertTrue(!place(0, 20, 4, told.defaultBlockState()));
            for (int i = 0; i < 2; i++) made.add(InPlaceStructureGuard.refusedTile(region, core, s -> new SignBlockEntity(core, Blocks.OAK_SIGN.defaultBlockState()) {
                @Override public BlockState getBlockState() { return s; }
            }));
            for (int y = 11; y < 40; y++) place(10, y, 3, Blocks.STONE.defaultBlockState());
        });
        assertSame(made.get(0), made.get(1), "the generator sets up one tile entity and hands on the same");
        assertEquals(List.of("10, 10, 3 placed", "0, 20, 4 refused"), GONE);
        assertTrue(region.getBlockState(new BlockPos(10, 10, 3)).isAir());
        assertNull(InPlaceStructureGuard.refusedAt(region, new BlockPos(0, 20, 4)));
    }

    @Test
    void aGeneratorIsStoppedOnceItsBuildIsLost() {
        class Notes {
            final List<String> built = new ArrayList<>();
            boolean working;
        }
        var notes = new Notes();
        InPlaceStructureGuard.run(region, notes, () -> InPlaceStructureGuard.generating(notes, () -> {
            notes.working = true;
            for (int y = 10; y < 40; y++) place(10, y, 3, Blocks.STONE.defaultBlockState());
            for (int y = 10; y < 40; y++) place(0, y, 3, Blocks.STONE.defaultBlockState());
            notes.built.add("a tower");
            notes.working = false;
        }));
        assertTrue(notes.built.isEmpty(), "what never stands is not noted down");
        assertTrue(!notes.working, "a flag for the time of the run is cleared");
        assertTrue(region.getBlockState(new BlockPos(10, 10, 3)).isAir());
    }

    @Test
    void onlyTheModsOwnCallIsStopped() {
        class Flag {
            boolean on;
        }
        var flag = new Flag();
        int[] after = {0};
        InPlaceStructureGuard.run(region, flag, () -> {
            flag.on = true; // another thread's run, before this one has the lock
            InPlaceStructureGuard.generating(flag, () -> flag.on = false);
            for (int y = 10; y < 40; y++) place(0, y, 3, Blocks.STONE.defaultBlockState());
            after[0]++;
        });
        assertEquals(1, after[0]);
        assertTrue(!flag.on, "a run that was not stopped keeps its flags as it left them");
    }

    @Test
    void whatABlockWritesWhenToldStopsNothing() {
        // three refused builds: the call is kept; the callback of the refused core writes past both thresholds
        onGone = () -> {
            for (int y = 10; y < 40; y++) place(0, y, 5, Blocks.STONE.defaultBlockState());
        };
        InPlaceStructureGuard.run(region, this, () -> InPlaceStructureGuard.generating(this, () -> {
            place(0, 20, 4, told.defaultBlockState());
            InPlaceStructureGuard.refusedTile(region, new BlockPos(0, 20, 4), s -> new SignBlockEntity(new BlockPos(0, 20, 4), Blocks.OAK_SIGN.defaultBlockState()));
            place(10, 10, 3, Blocks.STONE.defaultBlockState());
        }));
        assertEquals(1, GONE.size());
        assertTrue(region.getBlockState(new BlockPos(10, 10, 3)).is(Blocks.STONE), "kept");
    }

    /** {@code Chunk.func_150807_a} and {@code setBlockState} put the new block down, called breakBlock, and then took the tile entity away. */
    @Test
    void aBlockIsToldOnceItsPlaceIsGivenBackAndStillHasItsTileEntity() {
        region.withTiles();
        BlockPos core = new BlockPos(10, 10, 3);
        InPlaceStructureGuard.run(region, this, () -> InPlaceStructureGuard.generating(this, () -> {
            place(10, 10, 3, told.defaultBlockState());
            region.getChunk(core).setBlockEntity(new SignBlockEntity(core, Blocks.OAK_SIGN.defaultBlockState()) {
                @Override public String toString() { return "its tile"; }
            });
            for (int y = 11; y < 40; y++) place(10, y, 3, Blocks.STONE.defaultBlockState());
            for (int y = 10; y < 40; y++) place(0, y, 3, Blocks.STONE.defaultBlockState());
        }));
        assertEquals(List.of("air its tile"), SEEN);
        assertNull(region.getChunk(core).getBlockEntity(core), "gone afterwards");
        assertTrue(region.getBlockState(core).isAir());
    }

    /** A pyramid stands bare in its box: what is built on it was taken for a build on open land. */
    @Test
    void aPyramidIsNoOpenGroundAndTheBadlandsAre() throws ReflectiveOperationException {
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        bind.invoke(Blocks.ORANGE_TERRACOTTA.builtInRegistryHolder(), List.of(net.minecraft.tags.BlockTags.TERRACOTTA));
        for (boolean badlands : new boolean[] {false, true}) {
            village(); // without what the round before built
            region.blocks.put(new BlockPos(3, 9, 3), Blocks.SANDSTONE.defaultBlockState());
            region.blocks.put(new BlockPos(4, 9, 3), Blocks.ORANGE_TERRACOTTA.defaultBlockState());
            region.biome = biome(badlands);
            InPlaceStructureGuard.run(region, this, () -> {
                assertTrue(!place(3, 10, 3, Blocks.STONE.defaultBlockState()), "sandstone");
                assertEquals(badlands, place(4, 10, 3, Blocks.STONE.defaultBlockState()), "terracotta");
                assertTrue(place(5, 10, 3, Blocks.STONE.defaultBlockState()), "gravel");
                // rock turned into something else is no question of open ground
                assertTrue(place(3, 9, 3, Blocks.IRON_ORE.defaultBlockState()));
            });
        }
    }

    @SuppressWarnings("unchecked")
    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome(boolean badlands) {
        return (net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>) java.lang.reflect.Proxy.newProxyInstance(InPlaceStructureGuardTest.class.getClassLoader(),
                new Class<?>[] {net.minecraft.core.Holder.class}, (self, m, args) -> badlands && args[0] == net.neoforged.neoforge.common.Tags.Biomes.IS_BADLANDS);
    }

    /** Walls the layer had held back are placed after the generator's last line: its run is over, and what it left in its fields stays. */
    @Test
    void whatTheLayerPlacesAfterTheRunStopsNothing() {
        class Notes {
            boolean built;
        }
        var notes = new Notes();
        int[] settled = {0};
        InPlaceStructureGuard.run(region, notes, () -> InPlaceStructureGuard.generating(notes, () -> {
            notes.built = true;
            InPlaceStructureGuard.settling(() -> {
                for (int y = 10; y < 40; y++) place(10, y, 3, Blocks.STONE.defaultBlockState());
                for (int y = 10; y < 40; y++) place(0, y, 3, Blocks.STONE.defaultBlockState());
                settled[0]++;
            });
        }));
        assertEquals(1, settled[0]);
        assertTrue(notes.built);
        assertTrue(region.getBlockState(new BlockPos(10, 10, 3)).isAir(), "undone all the same");
    }

    @Test
    void theStopOfARunAroundAnotherLeavesNothingBehind() {
        var stop = new StoppedRun("a run around it");
        assertSame(stop, org.junit.jupiter.api.Assertions.assertThrows(StoppedRun.class, () -> InPlaceStructureGuard.run(region, this, () -> {
            assertTrue(!place(0, 20, 4, Blocks.STONE.defaultBlockState()));
            throw stop;
        })));
        assertNull(InPlaceStructureGuard.refusedAt(region, new BlockPos(0, 20, 4)), "no journal is left on the thread");
        assertTrue(place(0, 20, 4, Blocks.STONE.defaultBlockState()));
    }

    @Test
    void theOtherListenersOfAnEventStillRun() {
        int[] done = {0};
        InPlaceStructureGuard.run(region, "populate events", () -> {
            for (int y = 10; y < 40; y++) place(0, y, 3, Blocks.STONE.defaultBlockState());
            done[0]++;
        });
        assertEquals(1, done[0]);
    }

    @Test
    void anEventBeforeTheStructuresLeavesTheWholeBoxAlone() {
        InPlaceStructureGuard.run(region, "populate events", () -> assertTrue(!place(3, 10, 3, Blocks.STONE.defaultBlockState())));
    }

    @Test
    void aNeighbourWhoseHousesAreStillToComeIsNoOpenGround() {
        region.blocks.put(new BlockPos(-3, 9, 3), Blocks.GRAVEL.defaultBlockState());
        var piece = new BoundingBox(-8, 5, 0, 7, 40, 15);
        var structure = region.getChunk(0, 0).getAllReferences().keySet().iterator().next();
        region.getChunk(0, 0).setStartForStructure(structure, new StructureStart(structure, new ChunkPos(0, 0), 0, new PiecesContainer(List.of(new House(piece)))));
        InPlaceStructureGuard.run(region, this, () -> assertTrue(!place(-3, 10, 3, Blocks.STONE.defaultBlockState())));
    }
}
