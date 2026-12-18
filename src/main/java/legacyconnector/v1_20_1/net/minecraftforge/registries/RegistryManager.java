package legacyconnector.v1_20_1.net.minecraftforge.registries;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Forge 1.20.1's registry manager: {@code ACTIVE} answers registries by name. */
public final class RegistryManager {
    public static final RegistryManager ACTIVE = new RegistryManager("active");
    public static final RegistryManager VANILLA = new RegistryManager("vanilla");
    public static final RegistryManager FROZEN = new RegistryManager("frozen");
    private final String name;

    private RegistryManager(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <V> ForgeRegistry<V> getRegistry(ResourceLocation key) {
        var reg = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(key);
        if (reg == null && key != null && ENCHANTMENT.equals(key.toString())) {
            // a registry Forge kept static and 1.21.1 made data-driven (enchantments): the legacy registry that ForgeRegistries.ENCHANTMENTS reads, whose
            // lookups also answer the world's entries (and stand-ins before a world exists)
            return (ForgeRegistry<V>) (Object) ForgeRegistries.ENCHANTMENTS;
        }
        return reg == null ? null : ForgeRegistryWrapper.of((net.minecraft.core.Registry) reg);
    }

    private static final String ENCHANTMENT = "minecraft:enchantment";

    public <V> ForgeRegistry<V> getRegistry(ResourceKey<? extends net.minecraft.core.Registry<V>> key) {
        return getRegistry(key.location());
    }

    public <V> ResourceLocation getName(IForgeRegistry<V> registry) {
        return registry.getRegistryName();
    }
}
