package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 36's {@code RegistryObject.of(name, type, modid)} found the registry of {@code type} when object holders were applied: a holder asked for
 * before a mod's own registry of that class was named waits, then takes the registry's key.
 */
class WaitingHolder1182Test {
    static class Thing {}

    static class SubThing extends Thing {}

    @BeforeAll
    static void bootstrap() throws Exception {
        // the by-class lookup reads the built-in registries
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void holderAskedBeforeTheRegistryIsNamedTakesItsKey() {
        DeferredHolder<?, ?> h = Registries1182.holder(Identifier.parse("mymod:gear"), SubThing.class, "mymod");
        assertEquals(Registries1182.waitingKey(SubThing.class).identifier(), h.getKey().registry());
        ResourceKey<? extends Registry<?>> key = ResourceKey.createRegistryKey(Identifier.parse("mymod:things"));
        Registries1182.named(Thing.class, key);
        assertEquals(key.identifier(), h.getKey().registry());
        assertEquals(Identifier.parse("mymod:gear"), h.getId());
        // asked after: the registry at once
        assertEquals(key.identifier(), Registries1182.holder(Identifier.parse("mymod:cog"), Thing.class, "mymod").getKey().registry());
    }
}
