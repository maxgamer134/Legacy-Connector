package legacyconnector.v1_20_1.net.minecraftforge.registries;

import net.minecraft.resources.Identifier;

/**
 * Forge's modifiable registry handle (1.13 to 1.20.1): what {@code RegistryBuilder.create()} returned, which mods cast to it to keep a typed handle
 * (ObserverLib 1.16's provider and structure registries) and read through {@code getValue}/{@code getValues}. Every registry of the layer is one.
 * <p>1.21.1's registries never drop entries: {@code clear} and {@code remove} answer as Forge did for a locked registry (an
 * {@code IllegalStateException}), and {@link #isLocked} is true.</p>
 */
public interface IForgeRegistryModifiable<V> extends IForgeRegistry<V> {
    default void clear() {
        throw new IllegalStateException("Attempted to clear a locked registry " + getRegistryName() + " (1.21.1 registries never drop entries)");
    }

    default V remove(Identifier key) {
        throw new IllegalStateException("Attempted to remove " + key + " from a locked registry " + getRegistryName() + " (1.21.1 registries never drop entries)");
    }

    default boolean isLocked() {
        return true;
    }
}
