package org.kylebeep.legacyconnector.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The pack of item groups among the game's packs: making its files asks all packs for theirs. */
class ItemGroupsPackTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void thePackIsAskedWhileItMakesItsFiles() {
        List<Integer> seen = new ArrayList<>();
        MultiPackResourceManager[] packs = new MultiPackResourceManager[1];
        var pack = new ItemGroupsPack(new PackLocationInfo("groups", Component.literal("groups"), PackSource.BUILT_IN, Optional.empty()), () -> {
            seen.add(packs[0].listResources("stack_groups", l -> true).size());
            return Map.of("item/a", new JsonObject());
        });
        packs[0] = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(pack));
        for (int i = 0; i < 2; i++) {
            assertEquals(1, packs[0].listResources("stack_groups", l -> true).size());
        }
        assertEquals(List.of(0, 0), seen);
    }
}
