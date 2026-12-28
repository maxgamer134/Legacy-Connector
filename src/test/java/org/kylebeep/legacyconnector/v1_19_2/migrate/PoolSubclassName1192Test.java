package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A mod's pool subclass called {@code super(name, fallback, elements)}; 1.21.1's pool has no name, so the constructor's post hook keeps it, and
 * {@code getName()} answers it (never null: a pool the layer knows no name for answers the empty pool's).
 */
class PoolSubclassName1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aSubclassKeepsTheNameItGaveItsSuperCall() {
        Identifier id = Identifier.fromNamespaceAndPath("examplemod", "village/houses");
        StructureTemplatePool pool = new StructureTemplatePool(Pools1192.fallbackHolder(Identifier.withDefaultNamespace("empty")), List.of());
        Pools1192.named(pool, id);
        assertEquals(id, Pools1192.getName(pool));
    }

    /**
     * A mod extends one of the game's pools the 1.19.2 way (ATM8 whole-pack run: a village house added to minecraft:village/plains/houses): it reads the
     * pool from the built-in registry before a world exists, copies the elements, adds its own and overrides. The read answers an empty pool named by
     * the id (the pool is data in 1.21.1), and the override queues only the mod's own elements for the world's pool instead of registering a copy.
     */
    @Test
    void aVanillaPoolReadBeforeAWorldIsAnEmptyNamedPool() {
        Identifier id = Identifier.withDefaultNamespace("village/plains/houses");
        @SuppressWarnings("unchecked")
        var registry = (net.minecraft.core.Registry<StructureTemplatePool>) BuiltinRegistries1192.registry("TEMPLATE_POOL");
        StructureTemplatePool old = registry.getValue(id);
        org.junit.jupiter.api.Assertions.assertNotNull(old, "the game's pool is answered");
        assertEquals(id, Pools1192.getName(old));
        org.junit.jupiter.api.Assertions.assertTrue(old.getShuffledTemplates(net.minecraft.util.RandomSource.create(0)).isEmpty(), "no elements of its own");
        org.junit.jupiter.api.Assertions.assertSame(old, registry.getValue(id), "one per id");
        org.junit.jupiter.api.Assertions.assertNull(registry.getValue(Identifier.fromNamespaceAndPath("examplemod", "nothing")), "only the game's pools");

        StructureTemplatePool copy = Pools1192.newPool(id, Pools1192.getName(old), List.of());
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.TEMPLATE_POOL, Pools1192.getName(old));
        var holder = Pools1192.registerOrOverride((net.minecraft.core.WritableRegistry) registry, java.util.OptionalInt.empty(), key, copy,
                com.mojang.serialization.Lifecycle.stable());
        org.junit.jupiter.api.Assertions.assertSame(copy, holder.value(), "queued for the world's pool, not registered over the placeholder");
        org.junit.jupiter.api.Assertions.assertFalse(BuiltinRegistries1192.registeredIds(net.minecraft.core.registries.Registries.TEMPLATE_POOL).contains(id));
    }

    @Test
    void aPoolWithoutAKnownNameIsNeverNull() {
        StructureTemplatePool pool = new StructureTemplatePool(Pools1192.fallbackHolder(Identifier.withDefaultNamespace("empty")), List.of());
        assertEquals(net.minecraft.data.worldgen.Pools.EMPTY.identifier(), Pools1192.getName(pool));
    }
}
