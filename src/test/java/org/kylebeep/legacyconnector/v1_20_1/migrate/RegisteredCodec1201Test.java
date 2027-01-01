package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import org.junit.jupiter.api.Test;

/** The value of a 1.20.1 registry of codecs, which holds map codecs in 1.21.1, read as the codec it was. */
class RegisteredCodec1201Test {
    private static final MapCodec<String> REGISTERED = Codec.STRING.fieldOf("biome");

    @Test
    @SuppressWarnings("unchecked")
    void aMapCodecReadsAsItsCodecAndLeadsBackToTheRegisteredOne() {
        Codec<String> codec = (Codec<String>) EntityCompat.asCodec(REGISTERED);
        assertEquals(JsonParser.parseString("{\"biome\":\"minecraft:plains\"}"), codec.encodeStart(JsonOps.INSTANCE, "minecraft:plains").getOrThrow());
        assertSame(codec, EntityCompat.asCodec(REGISTERED));
        assertSame(REGISTERED, EntityCompat.toMapCodec(codec), "a registry finds the type by its map codec");
    }

    @Test
    void anythingElseIsCastAsBefore() {
        assertSame(Codec.STRING, EntityCompat.asCodec(Codec.STRING));
        assertThrows(ClassCastException.class, () -> EntityCompat.asCodec("no codec"));
    }

    /** A registry finds a type by its map codec: what a mod registers and what its object's {@code codec()} answers later must be one. */
    @Test
    void theRegisteredCodecIsTheOneAnObjectAnswers() {
        Codec<String> noMap = Codec.of(REGISTERED.codec(), REGISTERED.codec());
        for (var key : java.util.List.of(net.minecraft.core.registries.Registries.CHUNK_GENERATOR, net.minecraft.core.registries.Registries.BIOME_SOURCE)) {
            assertSame(EntityCompat.toMapCodec(noMap), legacyconnector.v1_20_1.ForgeApi1201.legacyCodecValue(key, noMap));
            assertSame(REGISTERED, legacyconnector.v1_20_1.ForgeApi1201.legacyCodecValue(key, REGISTERED.codec()));
        }
    }

    /** The old dispatch wrote a type's codec into the same map when it was one made of a map codec, and under "value" when it was any other. */
    @Test
    void aCodecThatIsNoMapIsWrittenUnderValue() {
        Codec<String> noMap = Codec.of(REGISTERED.codec(), REGISTERED.codec());
        @SuppressWarnings("unchecked")
        MapCodec<String> registered = (MapCodec<String>) legacyconnector.v1_20_1.ForgeApi1201.legacyCodecValue(net.minecraft.core.registries.Registries.CHUNK_GENERATOR, noMap);
        var written = registered.codec().encodeStart(JsonOps.INSTANCE, "minecraft:plains").getOrThrow();
        assertEquals(JsonParser.parseString("{\"value\":{\"biome\":\"minecraft:plains\"}}"), written);
        assertEquals("minecraft:plains", registered.codec().parse(JsonOps.INSTANCE, written).getOrThrow());
    }

    /**
     * Vanilla Backport 1.2.2 registers an int provider {@code minecraft:trapezoid}; the converter puts the fields of a nested {@code trapezoid} next to the
     * type, for the game's float provider of that name. Three features could not be read, and no world opened.
     */
    @Test
    @SuppressWarnings("unchecked")
    void aCodecThatIsNoMapIsReadWithItsFieldsNextToTheTypeToo() {
        Codec<String> noMap = Codec.of(REGISTERED.codec(), REGISTERED.codec());
        MapCodec<String> registered = (MapCodec<String>) EntityCompat.toMapCodec(noMap);
        Codec<String> byType = Codec.STRING.dispatch(s -> "minecraft:trapezoid", type -> registered);
        assertEquals("minecraft:plains", byType.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"minecraft:trapezoid\",\"biome\":\"minecraft:plains\"}")).getOrThrow());
        assertEquals("minecraft:plains", byType.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"minecraft:trapezoid\",\"value\":{\"biome\":\"minecraft:plains\"}}")).getOrThrow());
        assertThrows(IllegalStateException.class, () -> byType.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"minecraft:trapezoid\"}")).getOrThrow());
        assertEquals(JsonParser.parseString("{\"type\":\"minecraft:trapezoid\",\"value\":{\"biome\":\"minecraft:plains\"}}"),
                byType.encodeStart(JsonOps.INSTANCE, "minecraft:plains").getOrThrow());
    }
}
