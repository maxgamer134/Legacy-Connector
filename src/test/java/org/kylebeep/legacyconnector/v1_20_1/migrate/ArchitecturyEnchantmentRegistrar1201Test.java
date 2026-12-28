package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Method;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1's enchantment registrar (Architectury over Forge's registry) held vanilla's enchantments; the layer's registrar holds the mods' only. A script
 * that names a vanilla enchantment by id ({@code enchant('unbreaking', 1)}) looks it up through the registrar's {@code get(id)}: the stand-in answers.
 */
class ArchitecturyEnchantmentRegistrar1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** Stands in for Architectury's {@code Registrar} (not on this module's compile path): only the method names and the argument matter. */
    interface Registrar {
        Object get(Identifier id);

        boolean contains(Identifier id);

        Object delegate(Identifier id);
    }

    private static Method method(String name) throws NoSuchMethodException {
        return Registrar.class.getMethod(name, Identifier.class);
    }

    @Test
    void aVanillaIdTheLegacyRegistryLacksAnswersItsStandIn() throws Exception {
        Identifier id = Identifier.fromNamespaceAndPath("minecraft", "unbreaking");
        assertSame(LegacyEnchantment.ofId(id), ArchitecturyRegistryCompat.vanillaFallback(method("get"), new Object[] {id}, null));
        assertEquals(Boolean.TRUE, ArchitecturyRegistryCompat.vanillaFallback(method("contains"), new Object[] {id}, Boolean.FALSE));
    }

    @Test
    void anUnknownIdStaysAbsentAndAFoundEntryIsKept() throws Exception {
        Identifier unknown = Identifier.fromNamespaceAndPath("examplemod", "nothing");
        assertNull(ArchitecturyRegistryCompat.vanillaFallback(method("get"), new Object[] {unknown}, null));
        assertEquals(Boolean.FALSE, ArchitecturyRegistryCompat.vanillaFallback(method("contains"), new Object[] {unknown}, Boolean.FALSE));
        Object own = new Object();
        Identifier vanilla = Identifier.fromNamespaceAndPath("minecraft", "looting");
        assertSame(own, ArchitecturyRegistryCompat.vanillaFallback(method("get"), new Object[] {vanilla}, own));
        assertNull(ArchitecturyRegistryCompat.vanillaFallback(method("delegate"), new Object[] {vanilla}, null));
    }
}
