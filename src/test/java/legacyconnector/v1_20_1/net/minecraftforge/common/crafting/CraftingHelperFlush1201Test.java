package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * A type a mod registered early is parked and registered when the registry opens; if the mod registered it again in the meantime (its own register event
 * handler ran first), the flush must not add it a second time ("Adding duplicate key ... ingredient_serializer", the game stopped at registry init).
 */
class CraftingHelperFlush1201Test {
    @Test
    void theFlushSkipsIdsTheRegistryAlreadyHolds() {
        ResourceLocation early = ResourceLocation.fromNamespaceAndPath("mod", "early");
        ResourceLocation twice = ResourceLocation.fromNamespaceAndPath("mod", "twice");
        Map<ResourceLocation, String> pending = new HashMap<>(Map.of(early, "a", twice, "b"));
        List<ResourceLocation> flushed = new ArrayList<>();
        CraftingHelper.flush(pending, Set.of(twice)::contains, (key, value) -> flushed.add(key));
        assertEquals(List.of(early), flushed);
        assertTrue(pending.isEmpty());
    }
}
