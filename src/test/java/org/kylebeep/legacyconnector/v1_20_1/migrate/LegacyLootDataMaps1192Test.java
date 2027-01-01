package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.SmeltItemFunction;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The maps mods read from 1.14-1.19.2's predicate manager and item modifier manager by reflection, through the lookup a translated mod gets. */
class LegacyLootDataMaps1192Test {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("pack", "one");

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Map<?, ?> map(LegacyLootData data, String field) throws Exception {
        var found = Round7Compat.lookup(LegacyLootData.class, field);
        found.setAccessible(true);
        return (Map<?, ?>) found.get(data);
    }

    private static <T> Registry<T> registry(ResourceKey<Registry<T>> key, T value) {
        MappedRegistry<T> registry = new MappedRegistry<>(key, com.mojang.serialization.Lifecycle.stable());
        registry.register(ResourceKey.create(key, ID), value, RegistrationInfo.BUILT_IN);
        return registry;
    }

    @Test
    void theLoadedPredicatesAndModifiersAreInTheMaps() throws Exception {
        LootItemCondition condition = ExplosionCondition.survivesExplosion().build();
        LootItemFunction function = SmeltItemFunction.smelted().build();
        LegacyLootData data = new LegacyLootData(new ReloadableServerRegistries.Holder(new RegistryAccess.ImmutableRegistryAccess(
                List.of(registry(Registries.PREDICATE, condition), registry(Registries.ITEM_MODIFIER, function))).freeze()));
        Map<?, ?> conditions = map(data, "conditions");
        assertEquals(1, conditions.size());
        assertSame(condition, conditions.get(ID), "the game's own object, so a mod's change to it counts");
        assertSame(condition, conditions.entrySet().iterator().next().getValue());
        Map<?, ?> functions = map(data, "functions");
        assertEquals(1, functions.size());
        assertSame(function, functions.get(ID));
    }

    @Test
    void withoutLootDataTheMapsAreEmpty() throws Exception {
        for (LegacyLootData data : List.of(new LegacyLootData(), new LegacyLootData((net.minecraft.server.MinecraftServer) null),
                LegacyLootData.of(registry(Registries.LOOT_TABLE, LootTable.lootTable().build())))) {
            assertTrue(map(data, "conditions").isEmpty());
            assertTrue(map(data, "functions").isEmpty());
        }
    }
}
