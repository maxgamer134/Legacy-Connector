package legacyconnector.v1_20_1.net.minecraftforge.registries;

import net.minecraft.resources.ResourceLocation;

/**
 * Forge 1.20.1's internal registry view handed to registry callbacks. Callbacks may keep maps alongside a registry
 * ({@link #setSlaveMap}, read back with {@link IForgeRegistry#getSlaveMap}, which Forge declares on the public registry handle too); they are kept per registry key, since the facade of one
 * vanilla registry may be made more than once.
 */
public interface IForgeRegistryInternal<V> extends IForgeRegistry<V> {
    default void setSlaveMap(ResourceLocation name, Object obj) {
        synchronized (SLAVE_MAPS) {
            SLAVE_MAPS.computeIfAbsent(slaveKey(this), k -> new java.util.HashMap<>()).put(name, obj);
        }
    }

    private static Object slaveKey(IForgeRegistry<?> registry) {
        Object key = registry.getRegistryKey();
        return key != null ? key : registry;
    }
}
