package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.Optional;
import net.minecraft.advancements.critereon.ItemSubPredicates;
import net.minecraft.core.HolderSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A mod's own reader of a predicate ({@code ItemPredicate.fromJson}...) gets 1.20.1's keys. The tag may be unknown yet: loot tables are read before the
 * tags are bound, and a predicate that lost its tag matched everything.
 */
class OldPredicates1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static JsonElement json(String s) {
        return JsonParser.parseString(s);
    }

    private static void named(String tag, Optional<? extends HolderSet<?>> set) {
        assertTrue(set.isPresent(), "matches everything");
        assertEquals(tag, set.get().unwrapKey().orElseThrow().location().toString());
    }

    @Test
    void anItemOfATag() {
        named("test:knives", CritCompat.itemFromJson(json("{\"tag\":\"test:knives\"}")).items());
        assertTrue(CritCompat.itemFromJson(json("{\"durability\":{\"min\":1}}")).subPredicates().containsKey(ItemSubPredicates.DAMAGE));
        assertTrue(CritCompat.itemFromJson(null).items().isEmpty());
    }

    @Test
    void whatAnEntityHolds() {
        var pig = CritCompat.entityPredicateFromJson(json("{\"equipment\":{\"mainhand\":{\"tag\":\"test:knives\"}}}"));
        named("test:knives", pig.equipment().orElseThrow().mainhand().orElseThrow().items());
        var hurt = CritCompat.damageSourceFromJson(json("{\"source_entity\":{\"equipment\":{\"mainhand\":{\"tag\":\"test:knives\"}}}}"));
        named("test:knives", hurt.sourceEntity().orElseThrow().equipment().orElseThrow().mainhand().orElseThrow().items());
    }

    @Test
    void theBlockOfAPlace() {
        named("test:stoves", CritCompat.locationFromJson(json("{\"block\":{\"tag\":\"test:stoves\"}}")).block().orElseThrow().blocks());
        named("test:stoves", PredicateGaps1201.blockFromJson(json("{\"tag\":\"test:stoves\"}")).blocks());
    }
}
