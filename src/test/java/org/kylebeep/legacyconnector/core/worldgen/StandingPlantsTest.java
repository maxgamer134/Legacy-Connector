package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.TagsForTests;

/**
 * An old mod that ticks the game's own plant, as growth accelerators do, does not break it where the game lets it stand; asked where it may be put, the same plant
 * still gives the old game's answer.
 */
class StandingPlantsTest {
    private static final BlockPos GROUND = new BlockPos(0, 63, 0), FOOT = new BlockPos(0, 64, 0), HEAD = new BlockPos(0, 65, 0);
    private static TagsForTests tags;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        tags = OldGenerators.tags();
    }

    @AfterAll
    static void untag() {
        tags.close();
    }

    private static BlockState upper(BlockState state) {
        return state.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER);
    }

    /** A plant, its ground and what stands on it, and which of the two halves is ticked. */
    private record Case(String name, BlockState ground, BlockState foot, BlockState head, BlockPos ticked) {}

    private static List<Case> cases() {
        var air = Blocks.AIR.defaultBlockState();
        var lilac = Blocks.LILAC.defaultBlockState();
        var grass = Blocks.GRASS_BLOCK.defaultBlockState();
        return List.of(new Case("dead bush on grass", grass, Blocks.DEAD_BUSH.defaultBlockState(), air, FOOT),
                new Case("flower on moss", Blocks.MOSS_BLOCK.defaultBlockState(), Blocks.DANDELION.defaultBlockState(), air, FOOT),
                new Case("sapling on moss", Blocks.MOSS_BLOCK.defaultBlockState(), Blocks.OAK_SAPLING.defaultBlockState(), air, FOOT),
                new Case("upper half", grass, lilac, upper(lilac), HEAD), new Case("lower half on moss", Blocks.MOSS_BLOCK.defaultBlockState(), lilac, upper(lilac), FOOT));
    }

    private static BlocksLevel level(Case c) {
        try {
            var level = BlocksLevel.of(Map.of()).withServer().writable();
            level.light = 7; // too dark for a sapling to grow
            level.sky = true;
            level.put(GROUND, c.ground);
            level.put(FOOT, c.foot);
            level.put(HEAD, c.head);
            return level;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void tick1710(BlocksLevel level, BlockPos p) {
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        world.getBlock(p.getX(), p.getY(), p.getZ()).updateTick(world, p.getX(), p.getY(), p.getZ(), new Random(1));
    }

    private static void tick1122(BlocksLevel level, BlockPos p) {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(p.getX(), p.getY(), p.getZ());
        var state = world.getBlockState(pos);
        state.getBlock().updateTick(world, pos, state, new Random(1));
    }

    @Test
    void aTickedPlantStaysWhereTheGameLetsItStand() {
        var fell = new ArrayList<String>();
        for (var c : cases()) {
            for (String version : List.of("1.7.10", "1.12.2")) {
                var level = level(c);
                String error = "";
                try {
                    if (version.equals("1.7.10")) tick1710(level, c.ticked);
                    else tick1122(level, c.ticked);
                } catch (RuntimeException e) {
                    error = " " + e; // its item had nowhere to go: it was dropped
                }
                boolean stands = level.getBlockState(FOOT) == c.foot && level.getBlockState(HEAD) == c.head && error.isEmpty();
                System.out.println("STANDING " + version + " " + c.name + ": " + (stands ? "stays" : "falls") + error);
                if (!stands) fell.add(version + " " + c.name);
            }
        }
        assertEquals(List.of(), fell);
    }

    /** Placing follows the original: neither a dead bush on grass nor a flower on moss is put there by a mod that asks. */
    @Test
    void askedWhereItMayGoItAnswersAsTheOldGame() {
        for (var c : cases().subList(0, 2)) {
            var level = level(new Case(c.name, c.ground, Blocks.AIR.defaultBlockState(), c.head, c.ticked));
            boolean bush = c.name.startsWith("dead");
            var old = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            var plant = bush ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.deadbush : legacyconnector.v1_7_10.net.minecraft.init.Blocks.yellow_flower;
            assertFalse(plant.canPlaceBlockAt(old, 0, 64, 0), "1.7.10 " + c.name);
            assertFalse(plant.canBlockStay(old, 0, 64, 0), "1.7.10 " + c.name);
            var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
            var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0);
            legacyconnector.v1_12_2.net.minecraft.block.BlockBush of = bush ? legacyconnector.v1_12_2.net.minecraft.init.Blocks.DEADBUSH : legacyconnector.v1_12_2.net.minecraft.init.Blocks.YELLOW_FLOWER;
            assertFalse(of.canPlaceBlockAt(world, pos), "1.12.2 " + c.name);
            assertFalse(of.canBlockStay(world, pos, of.getDefaultState()), "1.12.2 " + c.name);
        }
    }

    private static boolean stands(boolean old, net.minecraft.world.level.LevelAccessor level, BlockPos p) {
        if (old) {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            return world.getBlock(p.getX(), p.getY(), p.getZ()).mcc$standsToday(world, p.getX(), p.getY(), p.getZ());
        }
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(p.getX(), p.getY(), p.getZ());
        try {
            var asked = legacyconnector.v1_12_2.net.minecraft.block.Block.class.getDeclaredMethod("mcc$standsToday", legacyconnector.v1_12_2.net.minecraft.world.World.class, pos.getClass());
            asked.setAccessible(true);
            return (boolean) asked.invoke(world.getBlockState(pos).getBlock(), world, pos);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new AssertionError("thrown: " + e.getCause(), e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** While land is made nothing past the region is asked for: a vine at its edge whose wall is in the next chunk, and any plant out there. */
    @Test
    void whileLandIsMadeOnlyTheRegionIsAsked() throws ReflectiveOperationException {
        var vine = Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.EAST, true);
        var region = org.kylebeep.legacyconnector.GenRegionForTests.empty(); // its step reads the chunks beside the middle
        region.ends = true;
        BlockPos edge = new BlockPos(31, 70, 5), inside = new BlockPos(20, 70, 5), flower = new BlockPos(31, 70, 9);
        region.setBlock(edge, vine, 2);
        region.setBlock(inside, vine, 2);
        region.setBlock(inside.east(), Blocks.STONE.defaultBlockState(), 2);
        region.setBlock(flower, Blocks.DANDELION.defaultBlockState(), 2);
        region.setBlock(flower.below(), Blocks.MOSS_BLOCK.defaultBlockState(), 2);
        for (boolean old : new boolean[] {true, false}) {
            String version = old ? "1.7.10" : "1.12.2";
            assertTrue(stands(old, region, inside), version);
            assertTrue(stands(old, region, flower), version + ": a flower looks down only");
            assertFalse(stands(old, region, edge), version);
        }
        assertFalse(StandsToday.at(region, null, new BlockPos(40, 70, 5)));
        assertFalse(StandsToday.at(region, Blocks.DANDELION.defaultBlockState(), new BlockPos(40, 70, 5)));
    }

    /** What neither game lets stand is not kept, and a mod's own plant has the old rule alone. */
    @Test
    void onlyTheGamesOwnPlantAndOnlyWhereItStands() {
        class Own extends legacyconnector.v1_7_10.net.minecraft.block.BlockBush {}
        var stone = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level(new Case("", Blocks.STONE.defaultBlockState(), Blocks.DEAD_BUSH.defaultBlockState(), Blocks.AIR.defaultBlockState(), FOOT)));
        var grass = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level(cases().getFirst()));
        var bush = legacyconnector.v1_7_10.net.minecraft.init.Blocks.deadbush;
        assertTrue(bush.mcc$standsToday(grass, 0, 64, 0));
        assertFalse(bush.mcc$standsToday(stone, 0, 64, 0));
        assertFalse(bush.mcc$standsToday(grass, 0, 65, 0), "it is not there");
        assertFalse(new Own().mcc$standsToday(grass, 0, 64, 0));
    }
}
