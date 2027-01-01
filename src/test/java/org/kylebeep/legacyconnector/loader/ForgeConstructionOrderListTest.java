package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.Test;

/** {@link ForgeConstructionOrder} on FML's own list; here and not beside the loader's tests because that class needs the game's logging library. */
class ForgeConstructionOrderListTest {
    /** The map FML answers {@code getDependencies} from, which it asks before each constructor: it is there and can be written. */
    @Test
    void theListFmlAsksIsTheOneChanged() throws Exception {
        assertEquals(Map.class, LoadingModList.class.getDeclaredField("modDependencies").getType());
        LoadingModList list = LoadingModList.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new HashMap<>());
        assertEquals(List.of(), ForgeConstructionOrder.apply(list));
    }
}
