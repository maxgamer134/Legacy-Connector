package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * 1.16's {@code VillageConfig(Supplier<JigsawPattern>, int)}, the super constructor of 1.16 mods' own jigsaw configurations (Pixelmon 9's gyms and
 * shrines): the supplier is read when the start pool is first asked for, as 1.16 read it at placement, not when the configuration is made.
 */
class JigsawConfiguration1182Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aSuppliedStartPoolIsReadOnFirstUse() {
        AtomicInteger asked = new AtomicInteger();
        JigsawConfiguration1182 config = new JigsawConfiguration1182(() -> {
            asked.incrementAndGet();
            return null;
        }, 6);
        assertEquals(0, asked.get(), "not read while the configuration is made");
        assertEquals(6, config.maxDepth());
        assertNull(config.startPool());
        assertEquals(1, asked.get());
    }

    /** A structure registered in code may be deeper than a data file of its time could say. */
    @org.junit.jupiter.api.Test
    void aDepthGivenInCodeIsWrittenAndReadAsItIs() {
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var json = JigsawConfiguration1182.DEPTH.encodeStart(ops, 10).getOrThrow();
        org.junit.jupiter.api.Assertions.assertEquals(10, JigsawConfiguration1182.DEPTH.parse(ops, json).getOrThrow());
        org.junit.jupiter.api.Assertions.assertTrue(JigsawConfiguration1182.DEPTH.parse(ops, new com.google.gson.JsonPrimitive(-1)).error().isPresent());
    }
}
