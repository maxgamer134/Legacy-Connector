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
        Object old = hits.of(first, h -> new Object());
        assertSame(old, hits.of(first, h -> new Object()));
        assertNotSame(old, hits.of(hit(1), h -> new Object()));
        assertNull(hits.of(null, h -> new Object()));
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
