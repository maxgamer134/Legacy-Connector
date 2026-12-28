package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The "player" condition of a mod's own trigger: up to 1.20.1 one entity predicate or a list of loot conditions. */
class EntityConditions1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        CritCompat.CURRENT.set(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,
                net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY)));
    }

    @org.junit.jupiter.api.AfterAll
    static void done() {
        CritCompat.CURRENT.remove();
    }

    private static ContextAwarePredicate read(String json) {
        return CritCompat.entityFromJson(JsonParser.parseString(json).getAsJsonObject(), "player",
                new LegacyDeserializationContext(net.minecraft.resources.Identifier.parse("test:trigger")));
    }

    @Test
    void oneEntityPredicateIsKept() {
        // what the converted file of a 1.16.5 mod has: {"player": {"stats": [...]}} there
        ContextAwarePredicate p = read("""
                {"player": {"type_specific": {"type": "minecraft:player", "stats": [{"type": "minecraft:custom", "stat": "minecraft:jump", "value": {"min": 1}}]}}}""");
        String written = CritCompat.toJson(p).toString();
        assertTrue(written.contains("minecraft:entity_properties") && written.contains("minecraft:jump"), written);
    }

    @Test
    void aListOfConditionsIsRead() {
        String written = CritCompat.toJson(read("{\"player\": [{\"condition\": \"minecraft:random_chance\", \"chance\": 0.5}]}")).toString();
        assertTrue(written.contains("minecraft:random_chance"), written);
        assertEquals("[]", CritCompat.toJson(read(new JsonObject().toString())).toString());
    }

    /** A mod's trigger class gets the same reading through the trigger's own codec, not only when it asks for the predicate itself. */
    @Test
    void aModsTriggerGetsTheEntityPredicate() {
        ContextAwarePredicate[] seen = new ContextAwarePredicate[1];
        var trigger = new LegacySimpleCriterionTrigger<LegacyCriterionInstance>() {
            @Override
            public net.minecraft.resources.Identifier getId() {
                return net.minecraft.resources.Identifier.parse("test:trigger");
            }

            @Override
            protected LegacyCriterionInstance createInstance(JsonObject json, ContextAwarePredicate player, LegacyDeserializationContext context) {
                seen[0] = player;
                return null;
            }
        };
        trigger.createInstance(JsonParser.parseString("{\"player\": {\"flags\": {\"is_sneaking\": true}}}").getAsJsonObject(),
                new LegacyDeserializationContext(trigger.getId()));
        String written = CritCompat.toJson(seen[0]).toString();
        assertTrue(written.contains("is_sneaking"), written);
    }
}
