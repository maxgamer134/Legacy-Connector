package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Nested classes of Forge's classes by their position, as in Forge's own class files. */
class LegacyNestedOrderTest {
    static class Outer {
        static class B {}

        static class A {}

        static class Ours {}
    }

    /** Fusion 1.3.18 takes the ninth nested class of ModelLoader as the wrapper of plain models. */
    @Test
    void theNinthNestedClassOfForgesModelLoaderIsTheWrapperOfPlainModels() {
        Class<?>[] all = ReflectionCompat.getDeclaredClasses(legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader.class);
        assertEquals("VanillaModelWrapper", all[8].getSimpleName());
        assertEquals(List.of("MultipartModel", "DefaultTextureGetter", "White", "VanillaLoader", "WeightedRandomModel"),
                List.of(0, 2, 4, 5, 7).stream().map(i -> all[i].getSimpleName()).toList());
    }

    @Test
    void aClassTheLayerLacksKeepsItsPlaceAndOursComeLast() {
        Class<?>[] all = LegacyNestedOrder.reorder(Outer.class.getDeclaredClasses(), new String[] {"A", "Gone", "B"});
        assertEquals(List.of("A", "Absent", "B", "Ours"), Arrays.stream(all).map(Class::getSimpleName).toList());
        assertFalse(all[1].isInstance(new Outer()));
    }

    @Test
    void anyOtherClassAnswersAsTheJvmDoes() {
        assertArrayEquals(Outer.class.getDeclaredClasses(), ReflectionCompat.getDeclaredClasses(Outer.class));
        assertArrayEquals(java.util.Map.class.getDeclaredClasses(), ReflectionCompat.getDeclaredClasses(java.util.Map.class));
    }
}
