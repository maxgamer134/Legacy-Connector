package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Buffer1144;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Particles1144;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

class ParticleBatchesTest {
    private final Tesselator tesselator = new Tesselator(4096);
    private final BufferBuilder engines = begin();

    private BufferBuilder begin() {
        return tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
    }

    private static void quad(VertexConsumer to) {
        for (int i = 0; i < 4; i++) to.addVertex(i, 0, 0).setUv(0, 0).setColor(-1).setLight(0);
    }

    private int built() {
        try (var mesh = ParticleBatches.build(engines, BufferBuilder::build)) {
            return mesh == null ? 0 : mesh.drawState().vertexCount();
        }
    }

    /** 1.13.2's layer 3 and 1.14's CUSTOM: the builder is not begun yet, and a batch that is finished and never drawn is gone. */
    @Test
    void aParticleThatDrawsItselfBeginsItsOwnBatch() {
        for (int frame = 0; frame < 2; frame++) {
            ParticleBatches.draw(tesselator, engines, true, true, to -> {
                CompatBufferBuilder builder = Particles1144.wrap(to);
                assertSame(CompatBufferBuilder.of(tesselator), builder);
                assertFalse(builder.isBuilding());
                assertDoesNotThrow(() -> builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE));
                quad(builder);
                assertSame(builder, Particles1144.target(builder, to), "the parent draws into the mod's batch");
                Render1182.end(builder);
                assertNotNull(Render1182.peekEnded(builder));
            });
            assertNull(Render1182.peekEnded(CompatBufferBuilder.of(tesselator)));
        }
        assertNull(ParticleBatches.handed());
        assertEquals(0, built());
    }

    @Test
    void aFinishedDrawIsGoneWithTheNextBegin() {
        CompatBufferBuilder builder = CompatBufferBuilder.of(tesselator);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        quad(builder);
        Render1182.end(builder);
        Buffer1144.dropFinished(builder);
        assertNull(Render1182.poll(builder));
    }

    @Test
    void onASheetTheEnginesBatchIsTheTesselators() {
        ParticleBatches.draw(tesselator, engines, false, true, to -> {
            assertSame(engines, Particles1144.wrap(to).started());
            quad(Particles1144.wrap(to));
        });
        assertFalse(CompatBufferBuilder.of(tesselator).isBuilding());
        assertEquals(4, built());
    }

    /** A particle ends the engine's batch, draws lines and begins the batch again: the next particle and the engine go on with that one. */
    @Test
    void aBatchBegunAgainTakesThePlaceOfTheEngines() {
        ParticleBatches.draw(tesselator, engines, false, true, to -> {
            quad(to);
            CompatBufferBuilder builder = CompatBufferBuilder.of(tesselator);
            try (var before = builder.end()) {
                assertEquals(4, before.drawState().vertexCount());
            }
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        });
        ParticleBatches.draw(tesselator, engines, false, true, to -> {
            quad(to);
            quad(to);
        });
        assertEquals(8, built());
    }

    @Test
    void aBatchEndedAndNotBegunAgainIsBegunForTheNextParticle() {
        ParticleBatches.draw(tesselator, engines, false, false, to -> assertNull(CompatBufferBuilder.of(tesselator).end()));
        ParticleBatches.draw(tesselator, engines, false, false, ParticleBatchesTest::quad);
        assertEquals(4, built());
    }
}
