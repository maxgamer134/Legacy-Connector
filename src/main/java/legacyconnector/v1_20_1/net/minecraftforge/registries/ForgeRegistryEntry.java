package legacyconnector.v1_20_1.net.minecraftforge.registries;

import net.minecraft.resources.Identifier;

/**
 * Forge 1.18.2's base class of registry entries (gone since Forge 41). 1.18.2 mods still extend it for the entries of their own registries; the
 * vanilla classes that extended it do not any more, and calls naming it on them go through {@code RegistryNames1182} (forward stage B). The type
 * argument is erased to {@code Object}, as {@code IForgeRegistryEntry} is in the translated mods.
 */
public abstract class ForgeRegistryEntry<V> {
    private Identifier registryName;

    public final V setRegistryName(String name) {
        return setRegistryName(org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.withPrefixPublic(name));
    }

    public final V setRegistryName(Identifier name) {
        if (registryName != null) throw new IllegalStateException("Attempted to set registry name with existing registry name! New: " + name + " Old: " + registryName);
        registryName = name;
        @SuppressWarnings("unchecked")
        V self = (V) this;
        return self;
    }

    public final V setRegistryName(String namespace, String path) {
        return setRegistryName(Identifier.fromNamespaceAndPath(namespace, path));
    }

    public final Identifier getRegistryName() {
        return registryName;
    }

    @SuppressWarnings("unchecked")
    public final Class<V> getRegistryType() {
        // the V this class declares (Forge's TypeToken), else the vanilla registry class it belongs to
        return (Class<V>) org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.registryTypeOfPublic(getClass());
    }
}
