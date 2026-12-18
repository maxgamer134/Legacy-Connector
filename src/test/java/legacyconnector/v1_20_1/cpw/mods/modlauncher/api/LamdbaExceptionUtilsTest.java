package legacyconnector.v1_20_1.cpw.mods.modlauncher.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** ModLauncher 10's lambda helpers: values pass through, a checked exception is rethrown unwrapped. */
class LamdbaExceptionUtilsTest {
    @Test
    void valuesPassThrough() {
        assertEquals("a", LamdbaExceptionUtils.rethrowSupplier(() -> "a").get());
        assertEquals(3, LamdbaExceptionUtils.<String, Integer, Exception>uncheck(String::length, "abc"));
        List<String> seen = new ArrayList<>();
        LamdbaExceptionUtils.<String, Integer, Exception>rethrowBiConsumer((s, i) -> seen.add(s + i)).accept("x", 1);
        assertEquals(List.of("x1"), seen);
    }

    @Test
    void checkedExceptionIsRethrownUnwrapped() {
        IOException io = new IOException("disk");
        LamdbaExceptionUtils.Supplier_WithExceptions<String, IOException> failing = () -> {
            throw io;
        };
        Exception thrown = assertThrows(Exception.class, () -> LamdbaExceptionUtils.rethrowSupplier(failing).get());
        assertSame(io, thrown);
    }
}
