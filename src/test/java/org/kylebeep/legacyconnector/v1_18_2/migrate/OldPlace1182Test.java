package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The place of an old location trigger, as the loader writes it. */
class OldPlace1182Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void namesNothingRegisteredAreReadAsKeys() {
        OldPlace1182 place = OldPlace1182.CODEC.codec().parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"biome\": \"m:x\", \"structure\": \"m:tower\"}")).getOrThrow();
        assertEquals("m:x", place.biome().orElseThrow().identifier().toString());
        assertEquals("m:tower", place.structure().orElseThrow().identifier().toString());
    }

    @Test
    void aFeatureIsTheNameInTheStructureMap() {
        assertNotNull(OldPlace1182.named("village"));
        // 1.16's map had the bare names: with a namespace the criterion named no structure and passed anywhere
        assertNull(OldPlace1182.named("minecraft:village"));
        assertTrue(new OldPlace1182(Optional.empty(), Optional.empty(), Optional.of("minecraft:village")).matches(null, null));
    }
}
