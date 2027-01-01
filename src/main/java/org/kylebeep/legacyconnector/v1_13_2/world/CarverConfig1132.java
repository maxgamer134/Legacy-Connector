package org.kylebeep.legacyconnector.v1_13_2.world;

import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import org.kylebeep.legacyconnector.v1_16_5.world.CarverConfiguration1165;

/** The configuration a 1.13.2 mod gave its carver (any feature configuration), inside the class 1.21.1 wants; {@link Carver1132} hands it back to the mod. */
public final class CarverConfig1132 extends CarverConfiguration1165 {
    final FeatureConfiguration legacy;

    public CarverConfig1132(FeatureConfiguration legacy) {
        this.legacy = legacy;
    }
}
