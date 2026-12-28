package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A biome a mod registers while its world loads joins the frozen registry of the running server, once. */
class LateBiomesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final String BIOME = """
            {"temperature": 0.5, "downfall": 0.5, "has_precipitation": true, "creature_spawn_probability": 0.1,
             "effects": {"fog_color": 12638463, "water_color": 4159204, "water_fog_color": 329011, "sky_color": 7907327, "grass_color": 1193046},
             "spawners": {}, "spawn_costs": {}, "features": [[], [], []], "carvers": {"air": []}}""";

    @Test
    void joinsTheFrozenRegistry() {
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        biomes.freeze();
        RegistryAccess access = new RegistryAccess.ImmutableRegistryAccess(List.<Registry<?>>of(biomes,
                new MappedRegistry<>(Registries.PLACED_FEATURE, Lifecycle.stable()).freeze(), new MappedRegistry<>(Registries.CONFIGURED_CARVER, Lifecycle.stable()).freeze()));
        var id = Identifier.fromNamespaceAndPath("late_test", "overworld_ocean");
        var broken = Identifier.fromNamespaceAndPath("late_test", "broken");
        Map<Identifier, Supplier<JsonObject>> asked = Map.of(id, () -> JsonParser.parseString(BIOME).getAsJsonObject(), broken, JsonObject::new);
        var first = LateBiomes.add(access, asked);
        assertEquals(java.util.Set.of(id), first.keySet());
        assertTrue(LateBiomes.isLate(id));
        assertFalse(LateBiomes.isLate(broken));
        var holder = biomes.getHolder(id).orElseThrow();
        assertSame(holder, first.get(id));
        assertTrue(holder.isBound());
        assertEquals(1193046, holder.value().getSpecialEffects().getGrassColorOverride().orElseThrow());
        assertFalse(holder.is(net.minecraft.tags.BiomeTags.IS_OVERWORLD));
        assertTrue(biomes.asHolderIdMap().getId(holder) >= 0);
        // the next level of the same server gets the same biome
        assertSame(holder, LateBiomes.add(access, asked).get(id));
        assertEquals(1, biomes.size());
    }
}
