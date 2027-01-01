package legacyconnector.v1_7_10.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.7.10 mod looks for the one field of a type (IC2's ReflectionUtil) to reach the client's language table and put its own texts in. */
class ShownLocaleTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Field only(Class<?> holder, Class<?> type) {
        var found = Arrays.stream(holder.getDeclaredFields()).filter(f -> type.isAssignableFrom(f.getType())).toList();
        assertEquals(1, found.size(), holder + " has one field of " + type);
        found.getFirst().setAccessible(true);
        return found.getFirst();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aModsTextsReachTheScreen() throws ReflectiveOperationException {
        Field locale = only(I18n.class, Locale.class), map = only(Locale.class, Map.class);
        assertEquals(true, Modifier.isStatic(locale.getModifiers()));
        var table = (Map<String, String>) map.get(locale.get(null));
        table.putAll(Map.of("shownlocale.test.name", "Copper Cable"));
        assertEquals("Copper Cable", table.get("shownlocale.test.name"));
        assertEquals("Copper Cable", StatCollector.translateToLocal("shownlocale.test.name"));
        assertEquals("Copper Cable", I18n.format("shownlocale.test.name"));
        table.clear();
        assertEquals("Copper Cable", I18n.format("shownlocale.test.name"));
    }

    @Test
    void aLocaleOfItsOwnKeepsItsTextsForItself() throws ReflectiveOperationException {
        var own = new Locale();
        assertEquals("shownlocale.other.name", own.formatMessage("shownlocale.other.name", new Object[0]));
    }
}
