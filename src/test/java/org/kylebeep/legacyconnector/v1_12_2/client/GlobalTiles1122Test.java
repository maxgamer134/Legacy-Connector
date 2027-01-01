package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.client.ParticleCount;

/** {@code RenderGlobal.setTileEntities}: a tile entity comes once when its renderer says it is global and goes when it does not or is gone. */
class GlobalTiles1122Test {
    private static final class Beam extends TileEntity {}

    private final GlobalTiles1122 tiles = new GlobalTiles1122();
    private final List<String> told = new ArrayList<>();
    private final Set<TileEntity> away = new HashSet<>();

    private void tick() {
        tiles.tick(t -> !away.contains(t), (gone, come) -> told.add("-" + gone.size() + " +" + come.size()));
    }

    @Test
    void eachComesOnceAndGoes() {
        assertTrue(tiles.idle());
        var one = new Beam();
        var two = new Beam();
        tiles.note(one, true);
        tiles.note(one, true); // its chunk was compiled twice
        tiles.note(two, false);
        tick();
        assertEquals(List.of("-0 +1"), told);
        tick();
        assertEquals(1, told.size(), "nothing new");
        tiles.note(two, true);
        tick();
        tiles.note(two, false);
        tick();
        assertEquals(List.of("-0 +1", "-0 +1", "-1 +0"), told);
        assertFalse(tiles.idle());
        away.add(one);
        tick();
        assertEquals("-1 +0", told.get(3));
        assertTrue(tiles.idle());
        // gone before it was told of
        var three = new Beam();
        away.add(three);
        tiles.note(three, true);
        tick();
        assertEquals("-1 +0", told.get(4));
    }

    @Test
    void theEnginesNumberIsRead() {
        assertEquals(17, ParticleCount.of("17"));
        assertEquals(0, ParticleCount.of(null));
        assertEquals(0, ParticleCount.of("12 (+3)"));
    }
}
