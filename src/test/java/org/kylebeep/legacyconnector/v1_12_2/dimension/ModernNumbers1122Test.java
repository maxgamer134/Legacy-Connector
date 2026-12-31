package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** The numbers of modern dimensions: kept by the world, fixed by the setting, given up to a 1.12.2 mod's own dimension. */
class ModernNumbers1122Test {
    private static final ResourceLocation ALPHA = ResourceLocation.parse("aaa:alpha"), MARS = ResourceLocation.parse("mod:mars"), MOON = ResourceLocation.parse("mod:moon"),
            OLD = ResourceLocation.parse("mod:legacy");
    private static final Predicate<ResourceLocation> OWN = OLD::equals;
    private final Set<Integer> held = new HashSet<>(Set.of(-1, 0, 1)), used = new HashSet<>();

    private ModernNumbers1122 numbers(String setting) {
        return new ModernNumbers1122(() -> setting, held::contains, used::contains);
    }

    @Test
    void aWorldWithoutAMemoryIsNumberedInKeyOrder() {
        var n = numbers("");
        n.number(List.of(MOON, OLD, MARS), OWN);
        assertEquals(3, n.known(MARS), "2 went to the 1.12.2 mod's level, which was counted too");
        assertEquals(4, n.known(MOON));
        assertNull(n.known(OLD));
        assertEquals(Map.of("mod:mars", 3, "mod:moon", 4), n.toSave(OWN));
    }

    @Test
    void aDimensionAddedBeforeItLeavesItsNumberAlone() {
        var n = numbers("");
        n.number(List.of(MARS, MOON), OWN);
        var saved = n.toSave(OWN);
        n.clear();
        n.remember(saved);
        n.number(List.of(ALPHA, MARS, MOON), OWN);
        assertEquals(2, n.known(MARS));
        assertEquals(3, n.known(MOON));
        assertEquals(4, n.known(ALPHA));
    }

    @Test
    void theNumberOfAMissingModsDimensionIsKeptForIt() {
        var n = numbers("");
        n.remember(Map.of("mod:mars", 2));
        n.number(List.of(ALPHA), OWN);
        assertEquals(3, n.known(ALPHA));
        assertTrue(n.reserved(2));
        assertFalse(n.isOf(2, List.of(ALPHA), OWN), "nobody can go there now");
        assertEquals(2, n.toSave(OWN).get("mod:mars"));
    }

    @Test
    void theSettingWinsOverTheMemory() {
        var n = numbers("mod:mars=201, mod:moon = 3");
        n.remember(Map.of("mod:mars", 2, "aaa:alpha", 3));
        n.number(List.of(ALPHA, MARS, MOON), OWN);
        assertEquals(201, n.known(MARS));
        assertEquals(3, n.known(MOON));
        assertEquals(2, n.known(ALPHA), "its remembered number is listed for another dimension, and Mars' is free");
    }

    @Test
    void aNumberAskedForBeforeTheWorldWasReadGivesWayToTheWorlds() {
        var n = numbers("");
        assertEquals(2, n.number(MOON));
        n.remember(Map.of("mod:mars", 2, "mod:moon", 7));
        assertEquals(7, n.known(MOON));
        assertEquals(2, n.known(MARS));
    }

    @Test
    void aModsOwnRegistrationWins() {
        var n = numbers("mod:mars=201,mod:moon=202");
        held.add(202); // registered while the game loaded
        n.number(List.of(MARS, MOON), OWN);
        assertEquals(201, n.known(MARS));
        assertEquals(2, n.known(MOON));
        held.add(201); // and one registered while the server runs
        n.registered(201);
        assertNull(n.known(MARS));
        assertEquals(3, n.number(MARS));
        n.remember(Map.of("mod:moon", 202));
        assertNotEquals(202, n.number(MOON), "a remembered number is given up as well");
    }

    @Test
    void aNumberAModUsedInThisWorldIsNotTaken() {
        used.add(2); // its mod registers it again when the server has started
        var n = numbers("");
        assertEquals(3, n.number(MARS));
    }

    @Test
    void entriesThatCannotBeUsedAreLeftOut() {
        assertEquals(Map.of(MARS, 201, MOON, -7), ModernNumbers1122.parse("mod:mars=201,, mod:moon=-7,aaa:alpha=201,mod:mars=5,aaa:alpha=0,aaa:alpha,aaa:alpha=x,Bad Name=9,minecraft:overworld=9"));
        assertEquals(Map.of(), ModernNumbers1122.parse(""));
    }
}
