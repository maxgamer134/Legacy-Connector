package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.Tags;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A wall is an untagged block beside the room its own generator run opened; everything else stays a vein. */
class StructureWallsTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static BlockPos at(int x, int y, int z) {
        return new BlockPos(x, y, z);
    }

    private static boolean ask(StructureWalls w, BlockPos p, String what) {
        w.block(p);
        return w.ask(p, what);
    }

    private static List<String> walls(StructureWalls w) {
        List<String> out = new ArrayList<>();
        w.decide(k -> false, true, (p, what, wall) -> {
            if (wall) out.add((String) what);
        });
        return out;
    }

    @Test
    void aRoomMakesWallsWhicheverIsWrittenFirst() {
        var w = new StructureWalls("test");
        ask(w, at(0, 10, 0), "before");
        w.air(at(1, 10, 0), Blocks.STONE.defaultBlockState());
        ask(w, at(1, 9, 0), "after");
        assertEquals(List.of("before", "after"), walls(w));
    }

    @Test
    void aCaveThatWasThereAlreadyMakesNoWall() {
        var w = new StructureWalls("test");
        ask(w, at(0, 10, 0), "vein");
        w.air(at(1, 10, 0), Blocks.CAVE_AIR.defaultBlockState());
        w.air(at(0, 11, 0), Blocks.AIR.defaultBlockState());
        w.air(at(0, 9, 0), Blocks.WATER.defaultBlockState());
        assertEquals(List.of(), walls(w));
    }

    @Test
    void theSecondLayerCountsOnlyThroughABlockOfTheRun() {
        var w = new StructureWalls("test");
        w.opened(at(0, 10, 0));
        ask(w, at(2, 10, 0), "gap");
        assertEquals(List.of(), walls(w));
        w.block(at(1, 10, 0));
        ask(w, at(3, 10, 0), "third layer");
        assertEquals(List.of("gap"), walls(w));
    }

    @Test
    void aBlockWrittenOverIsNotDecidedOn() {
        var w = new StructureWalls("test");
        w.opened(at(0, 10, 0));
        ask(w, at(1, 10, 0), "old");
        w.forget(at(1, 10, 0));
        assertEquals(List.of(), walls(w));
    }

    @Test
    void theLastWriteCountsWithTheMetadataWrittenToItSince() {
        var w = new StructureWalls("test");
        w.opened(at(0, 10, 0));
        ask(w, at(1, 10, 0), "stone");
        ask(w, at(1, 10, 0), "bricks");
        w.change(at(1, 10, 0), what -> what + " mossy");
        w.change(at(0, 11, 0), what -> what + " never asked");
        assertEquals(List.of("bricks mossy"), walls(w));
    }

    @Test
    void aBoxFilledAndThenHollowedOutIsWallsWithItsInside() {
        var w = new StructureWalls("test");
        for (BlockPos p : BlockPos.betweenClosed(0, 10, 0, 2, 12, 2)) ask(w, p.immutable(), "wall");
        w.air(at(1, 11, 1), Blocks.STONE_BRICKS.defaultBlockState());
        assertEquals(27, walls(w).size());
    }

    @Test
    void airPastTheRegionIsPredictedOnlyBesideAnOwnBlock() {
        var w = new StructureWalls("test");
        w.maybeOpened(at(1, 10, 0));
        w.maybeOpened(at(50, 10, 0));
        ask(w, at(0, 10, 0), "wall");
        List<Long> predicted = new ArrayList<>();
        List<Object> out = new ArrayList<>();
        w.decide(k -> predicted.add(k), false, (p, what, wall) -> {
            if (wall) out.add(what);
        });
        assertEquals(List.of("wall"), out);
        assertEquals(List.of(at(1, 10, 0).asLong()), predicted);
    }

    @Test
    void aRunThatOpenedNothingAnswersEveryVeinBlockAsItWasWritten() {
        var w = new StructureWalls("test");
        ask(w, at(0, 10, 0), "one");
        ask(w, at(1, 10, 0), "two");
        ask(w, at(0, 10, 0), "one again");
        w.change(at(1, 10, 0), what -> what + " changed");
        List<Object> veins = new ArrayList<>();
        w.decide(k -> false, true, (p, what, wall) -> {
            assertFalse(wall);
            veins.add(what);
        });
        assertEquals(List.of("one", "two", "one again"), veins);
        w.decide(k -> false, false, (p, what, wall) -> {
            throw new AssertionError("only walls were asked for");
        });
        // what was written over is not answered, with or without a room
        w.forget(at(1, 10, 0));
        veins.clear();
        w.decide(k -> false, true, (p, what, wall) -> veins.add(what));
        assertEquals(List.of("one again"), veins);
    }

    /** A vein nobody looked at joins the wall that stands beside a room; it is asked about what stood there when it was drawn, and only where there is a room. */
    @Test
    void aVeinLeftToAnotherPassIsLookedAtWhenThereIsARoom() {
        var seen = new java.util.ArrayList<String>();
        for (boolean room : new boolean[] {false, true}) {
            seen.clear();
            var w = new StructureWalls("test");
            w.wrote(at(5, 10, 0), Blocks.STONE.defaultBlockState()); // before the first of them: nothing to tell
            w.leave((stood, block) -> {
                seen.add("first " + stood.get(at(1, 10, 0).asLong()) + " " + stood.get(at(5, 10, 0).asLong()));
                block.accept(at(1, 10, 0));
            });
            w.wrote(at(1, 10, 0), Blocks.STONE.defaultBlockState());
            w.leave((stood, block) -> seen.add("second " + stood.get(at(1, 10, 0).asLong())));
            w.wrote(at(1, 10, 0), Blocks.GRANITE.defaultBlockState());
            ask(w, at(2, 10, 0), "beside it");
            if (room) w.opened(at(0, 10, 0));
            assertEquals(room ? List.of("beside it") : List.of(), walls(w));
            assertEquals(room ? List.of("second " + Blocks.GRANITE.defaultBlockState(), "first " + Blocks.STONE.defaultBlockState() + " null") : List.of(), seen);
        }
    }

    @Test
    void pastTheBoundNothingMoreIsRemembered() {
        var w = new StructureWalls("test", 2);
        w.opened(at(0, 10, 0));
        assertTrue(ask(w, at(1, 10, 0), "one"));
        assertTrue(ask(w, at(0, 11, 0), "two"));
        assertFalse(ask(w, at(0, 9, 0), "three"));
        assertEquals(List.of("one", "two"), walls(w));
    }

    @Test
    void aTaggedOreIsNeverAskedAbout() {
        bind(Blocks.STONE, BlockTags.BASE_STONE_OVERWORLD);
        bind(Blocks.IRON_ORE, Tags.Blocks.ORES);
        var stone = Blocks.STONE.defaultBlockState();
        assertFalse(StructureWalls.veinOrWall(Blocks.IRON_ORE.defaultBlockState(), stone));
        assertTrue(StructureWalls.veinOrWall(Blocks.STONE_BRICKS.defaultBlockState(), stone));
        assertFalse(StructureWalls.veinOrWall(Blocks.STONE_BRICKS.defaultBlockState(), Blocks.DIRT.defaultBlockState()));
        assertFalse(StructureWalls.veinOrWall(Blocks.CHEST.defaultBlockState(), stone));
        assertFalse(StructureWalls.veinOrWall(Blocks.AIR.defaultBlockState(), stone));
    }

    /** Tags are bound when a world's data loads; here by hand, for the blocks of this test. */
    private static void bind(Block block, net.minecraft.tags.TagKey<Block> tag) {
        try {
            var m = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
            m.setAccessible(true);
            m.invoke(block.builtInRegistryHolder(), List.of(tag));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
