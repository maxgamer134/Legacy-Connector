package org.kylebeep.legacyconnector.v1_8_9.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

/** An OBJ loader a 1.8.9 mod made by extending Forge's. */
class ObjLoader189Test {
    @Test
    void aLoaderAnswersForItsOwnDomains() {
        ObjLoader189 loader = new ObjLoader189() {}, other = new ObjLoader189();
        loader.addDomain("SomeMod");
        assertTrue(loader.accepts(new ResourceLocation("somemod", "models/block/wheel.obj")));
        assertFalse(loader.accepts(new ResourceLocation("somemod", "models/block/wheel.json")));
        assertFalse(loader.accepts(new ResourceLocation("othermod", "models/block/wheel.obj")));
        assertFalse(other.accepts(new ResourceLocation("somemod", "models/block/wheel.obj")));
    }
}
