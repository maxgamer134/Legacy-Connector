package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ObjectHolderRegistry;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * Forge ran the handlers of {@code ObjectHolderRegistry.addHandler} after each registry's event, with a filter for that registry: Dynamic Trees fills
 * the blocks of its substitute soils after the block event, and its block entity types read them in theirs.
 */
class ObjectHolderHandlers1201Test {
    private static final ResourceLocation BLOCK = ResourceLocation.withDefaultNamespace("block");
    private static final ResourceLocation ITEM = ResourceLocation.withDefaultNamespace("item");

    @Test
    void handlersRunAfterEachRegistryForThatRegistry() {
        List<String> seen = new ArrayList<>();
        ObjectHolderRegistry.addHandler(filter -> {
            throw new IllegalStateException("a handler that fails must not keep the next from running");
        });
        ObjectHolderRegistry.addHandler(filter -> seen.add((filter.test(BLOCK) ? "block " : "") + (filter.test(ITEM) ? "item" : "")));
        ObjectHolders1201.registered(BLOCK);
        ObjectHolders1201.registered(ITEM);
        ObjectHolderRegistry.applyObjectHolders();
        assertEquals(List.of("block ", "item", "block item"), seen);
    }
}
