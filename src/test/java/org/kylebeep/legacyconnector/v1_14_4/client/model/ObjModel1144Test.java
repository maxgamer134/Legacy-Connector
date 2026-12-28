package org.kylebeep.legacyconnector.v1_14_4.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** What Forge 25's and 28's OBJ models hand to NeoForge's loader. */
class ObjModel1144Test {
    @Test
    void theFileIsReadFromTheModelsFolder() {
        Identifier plain = Identifier.fromNamespaceAndPath("example", "block/wheel.obj");
        assertEquals("example:models/block/wheel.obj", ObjModel1144.json(plain, false).get("model").getAsString());
        assertEquals("example:models/block/wheel.obj", ObjModel1144.json(plain.withPrefix("models/"), false).get("model").getAsString());
        assertFalse(ObjModel1144.json(plain, false).has("flip_v"));
        assertTrue(ObjModel1144.json(plain, true).get("flip_v").getAsBoolean());
    }

    @Test
    void aMaterialIsNamedWithOrWithoutTheSign() {
        var textures = ObjModel1144.textures(Map.of("#body", "example:block/iron", "wheel", "#body", "none", ""));
        assertEquals(2, textures.size());
        assertEquals("example:block/iron", textures.get("body").left().orElseThrow().texture().toString());
        assertEquals("body", textures.get("wheel").right().orElseThrow());
    }
}
