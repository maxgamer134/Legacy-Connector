package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The registry events after blocks and items go out by name, upper case or not (read from GameData.fireRegistryEvents of Forge 1.12.2). */
class RegistryOrder1122Test {
    public static class Thing extends IForgeRegistryEntry.Impl<Thing> {}

    public static class Other extends IForgeRegistryEntry.Impl<Other> {}

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The two registries go again: the lists are the whole run's. */
    @AfterEach
    void forget() throws ReflectiveOperationException {
        var custom = Registries1122.class.getDeclaredField("CUSTOM");
        custom.setAccessible(true);
        ((List<?>) custom.get(null)).removeAll(made);
        var names = Registries1122.class.getDeclaredField("CUSTOM_NAMES");
        names.setAccessible(true);
        made.forEach(((java.util.Map<?, ?>) names.get(null))::remove);
    }

    private final List<Registries1122.Reg<?>> made = new ArrayList<>();

    /** A holder of minecraft:water is filled when the handlers of the potion types run: Forge had the game's own there from the start. */
    @Test
    void theHoldersAreFilledOnceTheGamesOwnAreThere() throws ReflectiveOperationException {
        var type = Registries1122.Reg.class.getDeclaredField("type");
        type.setAccessible(true);
        type.set(Registries1122.POTION_TYPES, null); // as at the start of a game
        List<String> ran = new ArrayList<>();
        Registries1122R.postSynthesized(Registries1122.POTION_TYPES, () -> {
            assertTrue(Registries1122.POTION_TYPES.getRegistrySuperType() != null, "a holder field finds its registry by the type");
            assertTrue(Registries1122.POTION_TYPES.containsKey(new ResourceLocation("minecraft", "water")));
            ran.add("holders");
        }, event -> ran.add("event"));
        assertEquals(List.of("holders", "event"), ran);
    }

    @Test
    void byName() {
        var before = Registries1122.custom(new ResourceLocation("earlymod", "things"), Thing.class);
        var after = Registries1122.custom(new ResourceLocation("zmod", "others"), Other.class);
        made.addAll(List.of(before, after));
        List<Registries1122.Reg<?>> order = new ArrayList<>(Registries1122R.afterItems());
        assertTrue(order.indexOf(before) < order.indexOf(Registries1122.BIOMES));
        assertTrue(order.indexOf(after) > order.indexOf(Registries1122.VILLAGER_PROFESSIONS));
        order.removeAll(Registries1122.customRegistries());
        assertEquals(List.of(Registries1122.BIOMES, Registries1122.DATA_SERIALIZERS, Registries1122.ENCHANTMENTS, Registries1122.ENTITIES, Registries1122.POTIONS,
                Registries1122.POTION_TYPES, Registries1122.SOUND_EVENTS, Registries1122.VILLAGER_PROFESSIONS), order);
    }
}
