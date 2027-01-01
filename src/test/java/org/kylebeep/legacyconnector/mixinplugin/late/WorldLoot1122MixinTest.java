package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Both ways the game takes to a loot table ask the world's own folder first. */
class WorldLoot1122MixinTest {
    @Test
    void bothWaysToATable(@TempDir Path holder, @TempDir Path nested) throws Exception {
        var registries = PutBackHooks1165MixinTest.applied(holder, "LootTableOfTheWorld1122Mixin", "net.minecraft.server.ReloadableServerRegistries$Holder");
        assertTrue(PutBackHooks1165MixinTest.method(registries, "getLootTable").stream().anyMatch(c -> c.contains("legacyconnector$worldsOwn")));
        var entry = PutBackHooks1165MixinTest.applied(nested, "NestedLootTableOfTheWorld1122Mixin", "net.minecraft.world.level.storage.loot.entries.NestedLootTable");
        var calls = PutBackHooks1165MixinTest.method(entry, "createItemStack");
        int ours = -1, games = -1;
        for (int i = 0; i < calls.size(); i++) {
            if (calls.get(i).contains("legacyconnector$worldsOwn")) ours = i;
            if (calls.get(i).equals("getRandomItemsRaw")) games = i;
        }
        assertEquals(true, ours >= 0 && ours < games, calls.toString());
    }
}
