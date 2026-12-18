package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.IdentityHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * Forge's {@code IForgeRegistry.getSlaveMap} (ATM8 client run 28: a 1.19.2 mod read it on the public registry) answers what a registry callback stored
 * with {@code setSlaveMap}, without checking it against the type asked for (the mod stores an IdentityHashMap and asks for HashMap.class).
 */
class SlaveMapTest {
    @SuppressWarnings("unchecked")
    private static <T> T handle(Class<T> type) {
        InvocationHandler h = (proxy, method, args) -> {
            if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
            if (method.getName().equals("getRegistryKey")) return Registries.FLUID;
            if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
            if (method.getName().equals("equals")) return proxy == args[0];
            return null;
        };
        return (T) Proxy.newProxyInstance(SlaveMapTest.class.getClassLoader(), new Class<?>[] {type}, h);
    }

    @Test
    void theStoredMapIsReadOnThePublicRegistry() {
        ResourceLocation name = ResourceLocation.fromNamespaceAndPath("lctest", "fluids_map");
        IForgeRegistryInternal<Object> internal = handle(IForgeRegistryInternal.class);
        IdentityHashMap<Object, Object> stored = new IdentityHashMap<>();
        internal.setSlaveMap(name, stored);

        IForgeRegistry<Object> registry = handle(IForgeRegistry.class);
        Object read = registry.getSlaveMap(name, java.util.HashMap.class);
        assertSame(stored, read, "same registry key, not checked against the type");
        assertSame(stored, internal.getSlaveMap(name, java.util.Map.class));
        assertNull(registry.getSlaveMap(ResourceLocation.fromNamespaceAndPath("lctest", "none"), java.util.Map.class));
    }
}
