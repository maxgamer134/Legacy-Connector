package legacyconnector.v1_7_10.cpw.mods.fml.common.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.common.collect.Multimap;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge;

/** Mobs Info reads FML's private map of trade handlers; what a mod changes there counts too. */
class TradeHandlersFieldTest {
    @Test
    @SuppressWarnings("unchecked")
    void theFieldModsReadIsTheListInUse() throws Exception {
        List<String> asked = new ArrayList<>();
        VillagerRegistry.IVillageTradeHandler first = (villager, trades, random) -> asked.add("first"), second = (villager, trades, random) -> asked.add("second");
        VillagerRegistry.instance().registerVillageTradeHandler(7301, first);
        var field = ReflectionCompat.getDeclaredField(VillagerRegistry.class, "tradeHandlers");
        field.setAccessible(true);
        var handlers = (Multimap<Integer, VillagerRegistry.IVillageTradeHandler>) ReflectionCompat.get(field, VillagerRegistry.instance());
        assertEquals(List.of(first), List.copyOf(handlers.get(7301)));
        handlers.put(7301, second);
        VillagerBridge.applyHandlers(7301, null, null, null);
        assertEquals(List.of("first", "second"), asked);
        VillagerBridge.applyHandlers(7302, null, null, null);
        assertEquals(2, asked.size());
        handlers.removeAll(7301);
    }
}
