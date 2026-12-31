package legacyconnector.v1_7_10.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 1.7.10: trackedEntities holds one entry per tracked entity, from addEntityToTracker until removeEntityFromAllTrackingPlayers. */
class EntityTrackerEntriesTest {
    @Test
    void theSetFollowsWhatIsTracked() {
        List<Integer> tracked = new ArrayList<>();
        Set<String> entries = EntityTracker.mcc$entriesOf(() -> List.copyOf(tracked), id -> "entry" + id);
        assertEquals(0, entries.size());
        tracked.add(4);
        tracked.add(7);
        assertEquals(Set.of("entry4", "entry7"), entries);
        for (String e : entries) tracked.remove(Integer.valueOf(4)); // untracking inside the loop does not break it
        assertEquals(Set.of("entry7"), entries);
        entries.add("own"); // a mod's own entry
        assertEquals(Set.of("entry7", "own"), entries);
        entries.remove("own");
        assertEquals(Set.of("entry7"), entries);
    }

    @Test
    void whatAModAddedGoesEveryWay() {
        Set<String> entries = EntityTracker.mcc$entriesOf(() -> List.of(7), id -> "entry" + id);
        entries.add("own");
        for (var it = entries.iterator(); it.hasNext();) if (it.next().equals("own")) it.remove();
        assertEquals(Set.of("entry7"), entries);
        entries.add("own");
        entries.removeIf("own"::equals);
        assertEquals(Set.of("entry7"), entries);
        entries.add("own");
        entries.clear();
        assertEquals(Set.of("entry7"), entries); // still tracked by the game
    }

    private static final class Numbered extends Entity {
        int id;

        private Numbered() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        static EntityTrackerEntry entry(int id) throws ReflectiveOperationException {
            Numbered e = org.kylebeep.legacyconnector.Allocated.of(Numbered.class);
            e.id = id;
            return new EntityTrackerEntry(e);
        }

        @Override
        public int getEntityId() {
            return id;
        }
    }

    @Test
    void anEntryIsItsEntitysNumber() throws ReflectiveOperationException {
        assertEquals(Numbered.entry(3), Numbered.entry(3));
        assertEquals(3, Numbered.entry(3).hashCode());
        org.junit.jupiter.api.Assertions.assertNotEquals(Numbered.entry(3), Numbered.entry(4));
    }
}
