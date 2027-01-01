package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The order of a level's trades up to 1.20.1: a {@code HashSet} of the drawn numbers, walked ({@code AbstractVillager.addOffersFromItemListings}). */
class OfferOrder1201Test {
    private static List<Integer> draw(int count, int most, Random random, Set<Integer> without) {
        return new ArrayList<>(OfferOrder1201.draw(count, most, random::nextInt, i -> without.contains(i) ? null : i));
    }

    @Test
    void offersStandInTheOrderOfTheList() {
        Set<List<Integer>> seen = new HashSet<>();
        for (int seed = 0; seed < 200; seed++) {
            List<Integer> offers = draw(5, 2, new Random(seed), Set.of());
            assertEquals(2, offers.size());
            assertTrue(offers.get(0) < offers.get(1), offers.toString());
            seen.add(offers);
        }
        assertEquals(10, seen.size(), "every pair of five comes up");
        assertEquals(List.of(0, 1, 2), draw(3, 5, new Random(1), Set.of()), "fewer than wanted: all of them");
    }

    /** More than sixteen trades in a level: the set's order is not the list's. */
    @Test
    void aLongListKeepsTheOrderOfTheSet() {
        boolean unsorted = false;
        for (int seed = 0; seed < 200; seed++) {
            List<Integer> offers = draw(40, 3, new Random(seed), Set.of());
            assertEquals(new ArrayList<>(new HashSet<>(offers)), offers);
            unsorted |= offers.get(0) > offers.get(1);
        }
        assertTrue(unsorted);
    }

    /** 1.20.1 left a gap there; 1.21.1 draws another, which stays. */
    @Test
    void aTradeWithoutAnOfferIsDrawnAgain() {
        for (int seed = 0; seed < 50; seed++) assertEquals(List.of(0, 3), draw(4, 2, new Random(seed), Set.of(1, 2)));
    }
}
