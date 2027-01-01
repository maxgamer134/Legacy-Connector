package org.kylebeep.legacyconnector.api.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.api.LegacyItemGroups;
import org.kylebeep.legacyconnector.api.LegacyItemGroups.Group;
import org.kylebeep.legacyconnector.api.LegacyItemGroups.Grouped;
import org.kylebeep.legacyconnector.api.LegacyItemGroups.Listed;

/** An addon finds groups for EMI's list; without one the layer has those of the pack's file and of the mods alone. */
class ItemGroupFinderTest {
    private static final ResourceLocation A = ResourceLocation.parse("m:a"), B = ResourceLocation.parse("m:b"), C = ResourceLocation.parse("m:c");
    private static final List<Listed> ITEMS = List.of(listed(A, Grouped.NOT), listed(B, Grouped.BY_PACK), listed(C, Grouped.BY_TAG));

    private static Listed listed(ResourceLocation id, Grouped grouped) {
        return new Listed(id, List.of(), id, Set.of(), grouped);
    }

    @AfterEach
    void forget() {
        ItemGroupFinder.forget();
    }

    @Test
    void withoutAnAddonThereAreNone() {
        assertFalse(ItemGroupFinder.asked());
        assertEquals(List.of(), ItemGroupFinder.find(ITEMS, false));
    }

    @Test
    void anItemIsInOneGroupAndThoseOfThePackStayThere() {
        LegacyItemGroups.findWith((items, file) -> {
            assertEquals(ITEMS, items);
            assertTrue(file);
            return List.of(new Group("item/a", "A", List.of(A, B)), new Group("item/b", "B", List.of(B)), new Group("item/c", "C", List.of(C, A, ResourceLocation.parse("m:gone"))));
        });
        assertTrue(ItemGroupFinder.asked());
        assertEquals(List.of(new Group("item/a", "A", List.of(A)), new Group("item/c", "C", List.of(C))), ItemGroupFinder.find(ITEMS, true));
    }

    @Test
    void aBadAnswerCostsOnlyItself() {
        LegacyItemGroups.findWith((items, file) -> List.of(new Group("No path", "x", List.of(A)), new Group("a", "A", List.of(A)), new Group("a", "again", List.of(C))));
        assertEquals(List.of(new Group("a", "A", List.of(A))), ItemGroupFinder.find(ITEMS, false));
        ItemGroupFinder.forget();
        LegacyItemGroups.findWith((items, file) -> {
            throw new IllegalStateException("for the test");
        });
        assertEquals(List.of(), ItemGroupFinder.find(ITEMS, false));
    }

    @Test
    void oneAddonFindsThem() {
        LegacyItemGroups.findWith((items, file) -> List.of());
        assertThrows(IllegalStateException.class, () -> LegacyItemGroups.findWith((items, file) -> List.of()));
    }
}
