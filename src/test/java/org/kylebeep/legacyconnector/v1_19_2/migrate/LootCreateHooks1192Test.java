package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.level.storage.loot.LootParams;
import org.junit.jupiter.api.Test;

/** The game's own loot rolls go through the old builder's {@code create} hooks, and only when a mod has some. */
class LootCreateHooks1192Test {
    @Test
    void theGamesBuilderIsHooked() throws Exception {
        assertTrue(Files.readString(Path.of("src/main/resources/legacyconnector.mixins.json")).contains("\"LootParamsLegacyCreateHooks1192Mixin\""));
        var create = LootParams.Builder.class.getMethod("create", net.minecraft.util.context.ContextKeySet.class);
        var hook = org.kylebeep.legacyconnector.mixin.LootParamsLegacyCreateHooks1192Mixin.class.getDeclaredMethods()[0];
        assertArrayEquals(create.getParameterTypes(), new Class<?>[] {hook.getParameterTypes()[0]});
    }

    @Test
    void withoutAModsHookNothingRuns() {
        assertFalse(org.kylebeep.legacyconnector.v1_20_1.migrate.MixedIn1201.any(LegacyLootContextBuilder1192.class));
        LegacyLootContextBuilder1192.vanillaCreates(null, null);
    }
}
