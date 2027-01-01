package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * 1.7.10's EntityPlayer.onUpdate never touches noClip (read in its bytecode: only moveEntity, pushOutOfBlocks and the server's movement check
 * read it), so a mod that sets it in PlayerTickEvent's END walks through walls in the next tick.
 */
class PlayerNoClip1710Test {
    private net.minecraft.world.entity.player.Player player;
    private Entity view;

    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @BeforeEach
    void player() throws ReflectiveOperationException {
        player = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        view = EntityBridge.wrap(player);
    }

    /** Player.tick up to its super.tick() call, where the listeners are asked. */
    private void startOfTick() {
        player.noPhysics = player.isSpectator();
        assertFalse(EventBridge1710.keepNoClip(player));
    }

    @Test
    void whatAModSetHoldsUntilItIsTakenBack() {
        Entity.mcc$set$noClip(view, true);
        for (int tick = 0; tick < 3; tick++) {
            startOfTick();
            assertTrue(player.noPhysics);
            assertTrue(Entity.mcc$get$noClip(view));
        }
        Entity.mcc$set$noClip(view, false);
        assertFalse(player.noPhysics);
        startOfTick();
        assertFalse(player.noPhysics);
    }

    @Test
    void aPlayerNoModTouchedCollides() {
        startOfTick();
        assertFalse(player.noPhysics);
    }

    /** What others set (a mod of a later version) goes with the tick, as it does there. */
    @Test
    void anothersNoPhysicsIsNotKept() {
        player.noPhysics = true;
        startOfTick();
        assertFalse(player.noPhysics);
    }
}
