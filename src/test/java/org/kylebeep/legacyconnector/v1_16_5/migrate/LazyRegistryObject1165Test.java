package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 36's {@code RegistryObject.of(name, Supplier<Class>)} asked the supplier only when the object was resolved: a supplier that cannot answer at
 * the call (its class or registry not there yet) must not fail the call, and the object resolves once it can.
 */
class LazyRegistryObject1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void theSupplierIsAskedOnlyWhenResolvedAndAgainUntilItAnswers() {
        AtomicBoolean ready = new AtomicBoolean();
        AtomicInteger asked = new AtomicInteger();
        Supplier<Class<?>> type = () -> {
            asked.incrementAndGet();
            if (!ready.get()) throw new IllegalStateException("not there yet");
            return Block.class;
        };
        DeferredHolder h = Misc1165.registryObjectOf(Identifier.parse("minecraft:stone"), type);
        assertEquals(0, asked.get(), "asked at the call");
        assertEquals(Identifier.parse("minecraft:stone"), h.getId());

        assertFalse(h.isBound()); // a bind attempt: the supplier throws, the holder stays unbound
        assertEquals(1, asked.get());
        assertFalse(((LazyRegistryObject1165) h).isPlaced());

        ready.set(true);
        assertTrue(h.isBound());
        assertSame(Blocks.STONE, h.get());
        assertEquals(Identifier.parse("minecraft:block"), h.getKey().registry());
        int after = asked.get();
        h.get();
        h.isBound();
        assertEquals(after, asked.get(), "asked again after it answered");
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void aMapKeyedByObjectsIsFoundWithAFreshOneBeforeAndAfterResolving() {
        java.util.Map<Object, String> map = new java.util.HashMap<>();
        Supplier<Class<?>> type = () -> Block.class;
        DeferredHolder stored = Misc1165.registryObjectOf(Identifier.parse("minecraft:dirt"), type);
        map.put(stored, "bauble");
        assertEquals("bauble", map.get(Misc1165.registryObjectOf(Identifier.parse("minecraft:dirt"), type)));
        assertTrue(stored.isBound()); // the stored key resolves (its registry key changes) ...
        assertEquals("bauble", map.get(Misc1165.registryObjectOf(Identifier.parse("minecraft:dirt"), type))); // ... and is still found
        DeferredHolder fresh = Misc1165.registryObjectOf(Identifier.parse("minecraft:dirt"), type);
        fresh.isBound();
        assertEquals("bauble", map.get(fresh));
        assertEquals(null, map.get(Misc1165.registryObjectOf(Identifier.parse("minecraft:stone"), type)));
        // keyed by the register's own holder (touhoulittlemaid's bauble map), looked up with a lazy one
        java.util.Map<Object, String> byRegister = new java.util.HashMap<>();
        byRegister.put(DeferredHolder.create(net.minecraft.core.registries.Registries.BLOCK, Identifier.parse("minecraft:dirt")), "orb");
        assertEquals("orb", byRegister.get(Misc1165.registryObjectOf(Identifier.parse("minecraft:dirt"), type)));
    }
}
