package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.MiscCompat;

/**
 * A deferred register's supplier that also registers its value under its own id (Balm's creative tabs: {@code Registry.register(CREATIVE_MODE_TAB, id,
 * tab)} inside the supplier) was harmless on Forge 1.20.1; on 1.21.1 the register's own registration then failed with "Adding duplicate key" and took the
 * mod's whole registry event down. The inner registration is left to the register: the entry is there once, with the supplier's value.
 */
class SupplierRegistersItself1201Test {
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
    void theEntryIsRegisteredOnceWithTheSuppliersValue() throws Exception {
        ResourceKey<Registry<Object>> key = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("lctest", "things"));
        MappedRegistry<Object> registry = new MappedRegistry<>(key, Lifecycle.stable());
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("m", "tab");
        Object tab = new Object();
        DeferredRegister<Object> register = DeferredRegister.create(key, "m");
        ForgeApi1201.drRegister(register, "tab", () -> MiscCompat.registerLate(registry, id, tab));

        var ctor = RegisterEvent.class.getDeclaredConstructor(ResourceKey.class, Registry.class);
        ctor.setAccessible(true);
        RegisterEvent event = ctor.newInstance(key, registry);
        var addEntries = DeferredRegister.class.getDeclaredMethod("addEntries", RegisterEvent.class);
        addEntries.setAccessible(true);
        addEntries.invoke(register, event);

        assertSame(tab, registry.get(id));
        assertEquals(1, registry.size());
        // outside a supplier the call still registers
        ResourceLocation other = ResourceLocation.fromNamespaceAndPath("m", "other");
        Object late = new Object();
        MiscCompat.registerLate(registry, other, late);
        assertSame(late, registry.get(other));
    }
}
