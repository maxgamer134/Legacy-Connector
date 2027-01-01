package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;

/** Which entities a removal by hand takes out of the level. */
class LevelMovesTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.entities();
    }

    private static Entity in(Level level) throws ReflectiveOperationException {
        var entity = Allocated.of(net.minecraft.world.entity.Marker.class);
        Allocated.set(entity, Entity.class, "level", level);
        return entity;
    }

    @Test
    void anEntityOfTheLevelLeavesAPlayerAndAStrangerDoNot() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var other = BlocksLevel.of(Map.of());
        assertTrue(LevelMoves.leaves(level, in(level)));
        assertFalse(LevelMoves.leaves(level, in(other)));
        assertFalse(LevelMoves.leaves(level, Allocated.of(AServerPlayer.class)));
        assertFalse(LevelMoves.leaves(null, in(level)));
    }

    @Test
    void theSameObjectSpawnedInTheOtherWorldLivesThere() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var other = BlocksLevel.of(Map.of());
        var moved = new net.minecraft.world.entity.projectile.Snowball(net.minecraft.world.entity.EntityType.SNOWBALL, level);
        LevelMoves.leave(level, moved);
        assertTrue(moved.isRemoved());
        LevelMoves.arrive(other, moved);
        assertFalse(moved.isRemoved());
        assertSame(other, moved.level());

        moved.discard(); // gone for another reason: it stays gone
        LevelMoves.arrive(level, moved);
        assertTrue(moved.isRemoved());
        assertSame(other, moved.level());
    }
}
