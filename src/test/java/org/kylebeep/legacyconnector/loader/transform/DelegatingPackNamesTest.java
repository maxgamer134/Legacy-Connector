package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Forge's pack of packs kept its shape and changed its name twice; every version's name leads to the class the layer has. */
class DelegatingPackNamesTest {
    @Test
    void everyVersionsName() {
        String now = "net/minecraftforge/resource/DelegatingPackResources";
        assertEquals(now, Forge1201Transformer.forgeClasses("1.16.5").get("net/minecraftforge/fml/packs/DelegatingResourcePack"));
        assertEquals(now, Forge1201Transformer.forgeClasses("1.17.1").get("net/minecraftforge/fmllegacy/packs/DelegatingResourcePack"));
        assertEquals(now, Forge1201Transformer.forgeClasses("1.18.2").get("net/minecraftforge/resource/DelegatingResourcePack"));
    }
}
