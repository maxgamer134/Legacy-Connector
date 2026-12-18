package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Set;

import org.junit.jupiter.api.Test;

/** {@code DataFixerBuilder.buildOptimized(types, executor)} as 1.20.1 mods call it. */
class DataFixerBuild1201Test {
    @Test
    void noTypeSetBuildsAnUnoptimisedFixer() {
        com.mojang.datafixers.DataFixerBuilder builder = new com.mojang.datafixers.DataFixerBuilder(1);
        builder.addSchema(0, net.minecraft.util.datafix.schemas.V99::new);
        assertNotNull(MiscCompat.buildOptimized(builder, null, Runnable::run));
    }

    @Test
    void anEmptyTypeSetBuildsAFixer() {
        com.mojang.datafixers.DataFixerBuilder builder = new com.mojang.datafixers.DataFixerBuilder(1);
        builder.addSchema(0, net.minecraft.util.datafix.schemas.V99::new);
        assertNotNull(MiscCompat.buildOptimized(builder, Set.of(), Runnable::run));
    }
}
