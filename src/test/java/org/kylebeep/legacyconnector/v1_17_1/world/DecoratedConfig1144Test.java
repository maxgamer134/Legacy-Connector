package org.kylebeep.legacyconnector.v1_17_1.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.14's decorated feature configuration is built from the feature, its settings, the placement and the placement's settings. */
class DecoratedConfig1144Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    @Test
    void theFourPartsMakeTheFeatureAndItsPlacement() {
        DecoratedFeature1171.Config config = new DecoratedFeature1171.Config(Feature.NO_OP, FeatureConfiguration.NONE, FeatureDecorator1171.SQUARE,
                NoneDecoratorConfiguration1171.INSTANCE);
        assertSame(Feature.NO_OP, config.feature().value().feature());
        assertEquals(List.of(InSquarePlacement.spread()), config.placement());
    }
}
