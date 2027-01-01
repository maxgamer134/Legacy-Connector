package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.Test;

/** {@link AskedMods} on FML's own list of mod files (see {@link ForgeConstructionOrderListTest} for why here). */
class AskedModsListTest {
    @Test
    void fmlAnswersFromTheMapThatIsReplaced() throws Exception {
        var field = LoadingModList.class.getDeclaredField("fileById");
        assertEquals(Map.class, field.getType());
        field.setAccessible(true);
        LoadingModList list = LoadingModList.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new HashMap<>());
        AskedMods.wrap(list, List.of(new AskedMods.Absent("asker", "asker", "asked", "1.12.2", Set.of("a/B"))));
        assertInstanceOf(UnaryOperator.class, field.get(list), "the runtime knows it by this");
        assertEquals(null, list.getModFileById("asked"));
    }
}
