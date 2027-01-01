package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.RandomPositionGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Strollers1122;

/** {@code EntityAIWander} of 1.12.2 sends the mob through its own navigator, and so does everything else that sends it. */
class Strolls1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Strollers1122.Mob mob(BlocksLevel level) throws Exception {
        var host = Allocated.of(MobHost1122.class);
        var mob = Allocated.of(Strollers1122.Mob.class);
        Allocated.set(host, MobHost1122.class, "legacy", mob);
        Allocated.set(mob, Entity.class, "mcc$entity", host);
        Allocated.set(host, net.minecraft.world.entity.Entity.class, "position", new Vec3(0.5D, 64.0D, 0.5D));
        Allocated.set(host, net.minecraft.world.entity.Entity.class, "blockPosition", new BlockPos(0, 64, 0));
        Allocated.set(host, net.minecraft.world.entity.Entity.class, "level", level);
        Allocated.set(host, net.minecraft.world.entity.Mob.class, "restrictCenter", BlockPos.ZERO);
        Allocated.set(host, net.minecraft.world.entity.Mob.class, "restrictRadius", -1.0F);
        mob.dice = new Random(3);
        return mob;
    }

    /** The navigation of the host, which the game's own goals ask. */
    private static PathNavigation game(Strollers1122.Mob mob) throws Exception {
        var game = (PathNavigation) Allocated.of(Class.forName(HostNavigations1122.class.getName() + "$1"));
        Allocated.set(game, PathNavigation.class, "mob", mob.mcc$entity);
        Allocated.set(mob.mcc$entity, net.minecraft.world.entity.Mob.class, "navigation", game);
        return game;
    }

    @Test
    void aStrollGoesThroughTheModsNavigator() throws Exception {
        var mob = mob(BlocksLevel.of(Map.of()));
        var navigator = new Strollers1122.Noting(mob, null);
        mob.own = navigator;
        var task = new Strollers1122.There(mob, 0.75D);
        assertEquals(1, task.getMutexBits());
        assertTrue(task.shouldExecute());
        task.startExecuting();
        assertEquals(List.of("place 5.0 64.0 7.0 at 0.75"), navigator.sent);
        assertFalse(task.shouldContinueExecuting(), "the navigator has no path");
        navigator.none = false;
        assertTrue(task.shouldContinueExecuting());
    }

    @Test
    void theGamesOwnGoalsGoThroughItToo() throws Exception {
        var mob = mob(BlocksLevel.of(Map.of()));
        var navigator = new Strollers1122.Noting(mob, null);
        mob.own = navigator;
        var game = game(mob);
        assertTrue(game.moveTo(1.0D, 2.0D, 3.0D, 0.5D));
        var path = new Path(List.of(new Node(0, 0, 0), new Node(1, 0, 0)), new BlockPos(1, 0, 0), true);
        assertTrue(game.moveTo(path, 1.5D));
        navigator.way = legacyconnector.v1_12_2.net.minecraft.pathfinding.Path.mcc$of(path);
        assertSame(path, game.createPath(new BlockPos(4, 5, 6), 1));
        assertEquals(List.of("place 1.0 2.0 3.0 at 0.5", "path of 2 at 1.5", "asked for 4 5 6"), navigator.sent);
    }

    private static Map<BlockPos, BlockState> filled(int bottom, int top, BlockState state) {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (BlockPos at : BlockPos.betweenClosed(-12, bottom, -12, 12, top, 12)) blocks.put(at.immutable(), state);
        return blocks;
    }

    @Test
    void aPlaceOnLandIsNotInWater() throws Exception {
        var mob = mob(BlocksLevel.of(filled(50, 80, Blocks.WATER.defaultBlockState())).withServer());
        mob.own = new Strollers1122.Noting(mob, null);
        assertNull(RandomPositionGenerator.getLandPos(mob, 10, 7));
        assertNotNull(RandomPositionGenerator.findRandomTarget(mob, 10, 7), "water does where it is not refused");
        // solid ground with water on it is no land, and one with air on it is
        var flooded = filled(50, 75, Blocks.STONE.defaultBlockState());
        flooded.putAll(filled(76, 76, Blocks.WATER.defaultBlockState()));
        mob = mob(BlocksLevel.of(flooded).withServer());
        mob.own = new Strollers1122.Noting(mob, null);
        assertNull(RandomPositionGenerator.getLandPos(mob, 10, 7));
        mob = mob(BlocksLevel.of(filled(50, 75, Blocks.STONE.defaultBlockState())).withServer());
        mob.own = new Strollers1122.Noting(mob, null);
        assertNotNull(RandomPositionGenerator.getLandPos(mob, 10, 7));
    }

    /** {@code PathNavigateGround.getPathToPos}: from a place in the air to the ground below, from one in the ground to the first free one above. */
    @Test
    void aSearchOfTheModStartsFromTheGround() throws Exception {
        var mob = mob(BlocksLevel.of(filled(50, 60, Blocks.STONE.defaultBlockState())).withServer());
        var navigator = new Strollers1122.Searching(mob, null);
        mob.own = navigator;
        Strollers1122.Searching.SEARCHED.clear();
        navigator.getPathToPos(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 70, 2));
        navigator.getPathToPos(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 55, 2));
        assertEquals(List.of("3 61 2", "3 61 2"), Strollers1122.Searching.SEARCHED);
    }
}
