package org.kylebeep.legacyconnector.compat.forestry.genetics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** What a player found out in one world is not known in the next. */
class BeeTrackersTest {
    @Test
    void eachWorldStartsWithItsOwn() {
        int[] left = {0};
        var trackers = new BeeTrackers(() -> left[0]++);
        var player = new GameProfile(new UUID(1, 2), "Player");
        var found = trackers.of(player);
        var common = trackers.of(null);
        assertSame(found, trackers.of(new GameProfile(new UUID(1, 2), "Player")));
        WorldStateReset.serverStopped();
        assertNotSame(found, trackers.of(player));
        assertNotSame(common, trackers.of(null));
        assertEquals(1, left[0]);
        found = trackers.of(player);
        WorldStateReset.clientLoggedOut();
        assertNotSame(found, trackers.of(player), "a player who leaves another one's server");
    }

    /** The bee root mods ask is the one that forgets. */
    @Test
    void ofTheBeeRoot() {
        var before = legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager.alleleRegistry;
        BeeRoot root;
        try {
            legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager.alleleRegistry = new AlleleRegistry();
            root = new BeeRoot();
        } finally {
            legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager.alleleRegistry = before;
        }
        var player = new GameProfile(new UUID(3, 4), "Other");
        var found = root.getBreedingTracker(null, player);
        root.setBeekeepingMode(null, "HARD");
        assertSame(found, root.getBreedingTracker(null, player));
        assertSame(root.getBeekeepingMode("HARD"), root.getBeekeepingMode((legacyconnector.v1_7_10.net.minecraft.world.World) null));
        WorldStateReset.serverStopped();
        assertNotSame(found, root.getBreedingTracker(null, player));
        assertSame(root.getBeekeepingMode("NORMAL"), root.getBeekeepingMode((legacyconnector.v1_7_10.net.minecraft.world.World) null));
    }
}
