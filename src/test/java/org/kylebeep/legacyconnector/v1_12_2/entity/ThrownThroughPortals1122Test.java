package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityThrowable;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.12.2 mod's thrown thing goes through a portal it flies into, as the game's own thrown things do. */
class ThrownThroughPortals1122Test {
    private static final BlockPos AT = new BlockPos(0, 64, 0);

    @BeforeAll
    static void game() {
        GameForTests.boot();
        GameForTests.living();
    }

    public static class Ball extends EntityThrowable {
        RayTraceResult hit;

        public Ball(World world) {
            super(world);
        }

        @Override
        public void onImpact(RayTraceResult result) {
            hit = result;
        }
    }

    private static Ball in(Block block) throws ReflectiveOperationException {
        var state = block.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withWorldData().withServer();
        if (block == Blocks.END_GATEWAY) {
            level.madeTiles = new HashMap<>(Map.of(AT, new TheEndGatewayBlockEntity(AT, state)));
            // the gateway tells the players near that it has taken something
            Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "blockEvents", new it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet<>());
        }
        var ball = HostedMob1122.thing(Ball.class, level, EntityType.SNOWBALL);
        ball.setPosition(0.5D, 64.5D, 0.5D);
        Entity.mcc$set$motionX(ball, 0.25D);
        return ball;
    }

    private static void entered(Block block) throws ReflectiveOperationException {
        var ball = in(block);
        ball.onUpdate();
        var portal = ball.mcc$entity.portalProcess;
        assertNotNull(portal, "the game has been told that it is in the portal");
        assertTrue(portal.isSamePortal((Portal) block));
        assertEquals(AT, portal.getEntryPosition());
        assertNull(ball.hit, "a portal is no impact");
        assertEquals(0.75D, ball.mcc$entity.getX(), 1.0E-6D, "it flies on");
    }

    @Test
    void aNetherPortalTakesItAlong() throws ReflectiveOperationException {
        entered(Blocks.NETHER_PORTAL);
    }

    @Test
    void soDoesAnEndPortal() throws ReflectiveOperationException {
        entered(Blocks.END_PORTAL);
    }

    @Test
    void andAnEndGateway() throws ReflectiveOperationException {
        entered(Blocks.END_GATEWAY);
    }

    @Test
    void noOtherBlockDoes() throws ReflectiveOperationException {
        var ball = in(Blocks.SHORT_GRASS);
        ball.onUpdate();
        assertNull(ball.mcc$entity.portalProcess);
        assertNull(ball.hit);
        assertFalse(ball.mcc$entity.isRemoved());
    }
}
