package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.FMLControlledNamespacedRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.12.2's {@code getKeys}, {@code getValuesCollection} and {@code getEntries} are read-only views; {@code getValues} is a copy. */
class RegistryViews1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    public static final class Thing extends IForgeRegistryEntry.Impl<Thing> {}

    private static Registries1122.Reg<Thing> registry() {
        return Registries1122.custom(null, Thing.class);
    }

    private static Thing thing(Registries1122.Reg<Thing> registry, String name) {
        Thing thing = new Thing().setRegistryName(new ResourceLocation("viewtest", name));
        registry.register(thing);
        return thing;
    }

    @Test
    void whatAModKeepsShowsWhatIsRegisteredLater() {
        var registry = registry();
        var keys = registry.getKeys();
        var values = registry.getValuesCollection();
        var entries = registry.getEntries();
        var wrapped = new FMLControlledNamespacedRegistry<>(registry).getValuesCollection();
        var copy = registry.getValues();
        Thing a = thing(registry, "a"), b = thing(registry, "b");
        var name = new ResourceLocation("viewtest", "b");
        assertAll(
                () -> assertEquals(List.of(new ResourceLocation("viewtest", "a"), name), new ArrayList<>(keys)),
                () -> assertEquals(2, keys.size()),
                () -> assertTrue(keys.contains(name)),
                () -> assertEquals(List.of(a, b), new ArrayList<>(values)),
                () -> assertInstanceOf(Set.class, values),
                () -> assertTrue(values.contains(b)),
                () -> assertFalse(values.contains(new Thing())),
                () -> assertEquals(2, entries.size()),
                () -> assertTrue(entries.contains(Map.entry(name, b))),
                () -> assertFalse(entries.contains(Map.entry(name, a))),
                () -> assertEquals(List.of(a, b), new ArrayList<>(wrapped)),
                () -> assertTrue(copy.isEmpty()),
                () -> assertThrows(UnsupportedOperationException.class, () -> keys.remove(name)),
                () -> assertThrows(UnsupportedOperationException.class, () -> values.iterator().remove()),
                () -> assertThrows(UnsupportedOperationException.class, () -> entries.clear()));
        registry.remove(name);
        assertEquals(1, keys.size());
        assertFalse(values.contains(b));
        assertEquals(List.of(a), new ArrayList<>(values));
    }

    @Test
    void aWalkGoesOnWhenTheRegistryChangesUnderIt() {
        var registry = registry();
        thing(registry, "a");
        int walked = 0;
        for (var key : registry.getKeys()) {
            if (walked++ == 0) thing(registry, "b");
        }
        assertEquals(1, walked);
        assertEquals(2, registry.getKeys().size());
    }

    @Test
    void aValueUnderTwoNamesIsListedOnce() {
        var registry = registry();
        Thing a = thing(registry, "a");
        var values = registry.getValuesCollection();
        registry.mcc$registerAs("other", a);
        assertEquals(2, registry.getKeys().size());
        assertEquals(List.of(a), new ArrayList<>(values));
        assertEquals(1, values.size());
    }
}
