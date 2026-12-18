package org.kylepitcock.legacyconnector.v1_20_1.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class EvilCraftJeiRegistrarTest {
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void listsBeforeJeiReachTheRegistrarWhenJeiSetsIt() {
        List<Object> first = List.of("a"), second = List.of("b");
        EvilCraftJeiRegistrar.orPending(null).accept(first);
        EvilCraftJeiRegistrar.orPending(null).accept(second);
        List<Object> got = new ArrayList<>();
        Consumer jei = got::add;
        assertSame(jei, EvilCraftJeiRegistrar.registered(jei));
        assertEquals(List.of(first, second), got);
        // handed over once: a later registration gets nothing old, and JEI's registrar is used as it is
        List<Object> again = new ArrayList<>();
        EvilCraftJeiRegistrar.registered(again::add);
        assertEquals(List.of(), again);
        assertSame(jei, EvilCraftJeiRegistrar.orPending(jei));
    }
}
