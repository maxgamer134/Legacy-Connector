package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Every abstract decorator of 1.16.5 and 1.17.1 a mod can extend has a stand-in: a mod class whose base is missing stops the mod's whole registration. */
class DecoratorBases1171Test {
    @Test
    void aModsDecoratorKeepsABase() {
        for (String base : List.of("FeatureDecorator", "SimpleFeatureDecorator", "BaseHeightmapDecorator", "RepeatingDecorator", "VerticalDecorator")) {
            assertEquals("org/kylebeep/legacyconnector/v1_17_1/world/" + base + "1171",
                    Mc1201Tables.forSource("1.17.1").classes.get("net/minecraft/world/level/levelgen/placement/" + base));
        }
    }
}
