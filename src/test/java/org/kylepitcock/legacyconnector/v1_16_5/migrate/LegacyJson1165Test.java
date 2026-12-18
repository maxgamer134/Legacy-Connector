package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyGson;

/** 1.16 data read through a mod's own Gson: the loot value range adapter and the vanilla enum constants 1.21.1 renamed. */
class LegacyJson1165Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Gson GSON = LegacyGson.create(new GsonBuilder().registerTypeAdapter(UniformGenerator.class, new RandomValueBoundsSerializer1165()));

    @Test
    void rangeReadsAnObjectAndANumber() {
        UniformGenerator range = GSON.fromJson(JsonParser.parseString("{\"min\":2,\"max\":4.5}"), UniformGenerator.class);
        assertEquals(2F, ((ConstantValue) range.min()).value());
        assertEquals(4.5F, ((ConstantValue) range.max()).value());
        UniformGenerator fixed = GSON.fromJson(JsonParser.parseString("3"), UniformGenerator.class);
        assertEquals(3F, ((ConstantValue) fixed.min()).value());
        assertEquals(3F, ((ConstantValue) fixed.max()).value());
        assertEquals("{\"min\":2.0,\"max\":4.5}", GSON.toJson(range, UniformGenerator.class));
        assertEquals("3.0", GSON.toJson(fixed, UniformGenerator.class));
    }

    @Test
    void renamedEnumConstantsReadByOldAndNewName() {
        assertEquals(AttributeModifier.Operation.ADD_MULTIPLIED_BASE, GSON.fromJson("\"MULTIPLY_BASE\"", AttributeModifier.Operation.class));
        assertEquals(AttributeModifier.Operation.ADD_VALUE, GSON.fromJson("\"ADD_VALUE\"", AttributeModifier.Operation.class));
        assertNull(GSON.fromJson("\"NOPE\"", AttributeModifier.Operation.class));
        assertEquals("\"MULTIPLY_TOTAL\"", GSON.toJson(AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    @Test
    void otherTypesAreLeftToTheModsGson() {
        assertTrue(GSON.toJson(java.util.Map.of("a", 1)).contains("\"a\":1"));
    }
}
