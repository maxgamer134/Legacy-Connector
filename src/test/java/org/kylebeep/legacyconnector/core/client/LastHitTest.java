package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyHits;

/** {@code Minecraft.objectMouseOver} was a field: whoever reads it, and the highlight event, gets one and the same object until the crosshair moves on. */
class LastHitTest {
    private static BlockHitResult hit(int x) {
        return new BlockHitResult(new Vec3(x + 0.5, 1, 0.5), Direction.UP, new BlockPos(x, 0, 0), false);
    }

    @Test
    void oneObjectForOneHit() {
        var hits = new LastHit<Object>();
        var first = hit(1);
        Object old = hits.of(first, h -> new Object(), h -> h);
        assertSame(old, hits.of(first, h -> new Object(), h -> h));
        assertNotSame(old, hits.of(hit(1), h -> new Object(), h -> h));
        assertNull(hits.of(null, h -> new Object(), h -> h));
    }

    /** A mod's block that reads the crosshair's object while it is asked for it gets the plain one, and does not ask itself again. */
    @Test
    void readWhileItIsMade() {
        var hits = new LastHit<Object>();
        var at = hit(1);
        var inside = new java.util.ArrayList<Object>();
        java.util.function.Function<net.minecraft.world.phys.HitResult, Object>[] block = new java.util.function.Function[1];
        block[0] = h -> {
            if (inside.size() > 3) throw new AssertionError("asks itself again");
            inside.add(null);
            inside.set(inside.size() - 1, hits.of(at, block[0], p -> "plain"));
            return "own";
        };
        assertEquals("own", hits.of(at, block[0], p -> "plain"));
        assertEquals(java.util.List.of("plain"), inside);
        assertEquals("own", hits.of(at, h -> "another", p -> "plain"), "the plain one is not kept");
        var next = hit(2);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> hits.of(next, h -> {
            throw new IllegalStateException("a mod's fault");
        }, p -> "plain"));
        assertEquals("own", hits.of(next, h -> "own", p -> "plain"), "a fault does not leave it in between");
    }

    /** The world is left: nothing of it is kept by what the crosshair was on. */
    @Test
    void theWorldIsLeft() {
        var at = hit(5);
        Object old = LegacyHits.of(at), old12 = org.kylebeep.legacyconnector.v1_12_2.client.HitsForTests.hit(at);
        assertSame(old12, org.kylebeep.legacyconnector.v1_12_2.client.HitsForTests.hit(at));
        org.kylebeep.legacyconnector.core.WorldStateReset.clientLoggedOut();
        assertNotSame(old, LegacyHits.of(at));
        assertNotSame(old12, org.kylebeep.legacyconnector.v1_12_2.client.HitsForTests.hit(at));
    }

    @Test
    void theOldGamesObject() {
        var at = hit(4);
        var old = LegacyHits.of(at);
        assertSame(old, LegacyHits.of(at));
        assertEquals(4, old.blockX);
        assertEquals(1, old.sideHit);
        assertNull(LegacyHits.of(BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO)));
        assertNull(LegacyHits.of(null));
    }
}
