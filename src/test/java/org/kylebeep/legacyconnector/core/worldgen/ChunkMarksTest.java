package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.mixin.ChunkAccessMarksMixin;

/** What is noted about a chunk while it generates is on the chunk: a weak set of chunks keeps every one of them until ZGC's next full collection. */
class ChunkMarksTest {
    @Test
    void theMarksAreApart() {
        ChunkMarks marks = new ChunkAccessMarksMixin() {};
        assertFalse(marks.legacyconnector$decorated());
        assertFalse(marks.legacyconnector$populated());
        marks.legacyconnector$setDecorated();
        assertTrue(marks.legacyconnector$decorated());
        assertFalse(marks.legacyconnector$populated());
        marks.legacyconnector$setPopulated();
        assertTrue(marks.legacyconnector$populated());
        assertFalse(marks.legacyconnector$populating());
        marks.legacyconnector$setPopulating(true);
        assertTrue(marks.legacyconnector$populating());
        marks.legacyconnector$setPopulating(false);
        assertFalse(marks.legacyconnector$populating());
        assertTrue(marks.legacyconnector$decorated() && marks.legacyconnector$populated());
    }

    @Test
    void theMixinIsListed() throws Exception {
        try (var in = ChunkMarksTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("\"ChunkAccessMarksMixin\""));
        }
    }

    @Test
    void noStaticCollectionOfChunksIsLeft() {
        List<String> found = new ArrayList<>();
        for (Class<?> c : List.of(LatePopulation.class, PopulationOrder.class)) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) && f.getGenericType() instanceof ParameterizedType t && List.of(t.getActualTypeArguments()).contains(ChunkAccess.class)) {
                    found.add(c.getSimpleName() + "." + f.getName());
                }
            }
        }
        assertEquals(List.of(), found);
    }
}
