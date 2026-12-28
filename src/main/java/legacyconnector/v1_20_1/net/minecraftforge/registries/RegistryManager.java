package legacyconnector.v1_20_1.net.minecraftforge.registries;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;

/** Forge 1.20.1's registry manager: {@code ACTIVE} answers registries by name. */
public final class RegistryManager {
    public static final RegistryManager ACTIVE = new RegistryManager("active");
    public static final RegistryManager VANILLA = new RegistryManager("vanilla");
    public static final RegistryManager FROZEN = new RegistryManager("frozen");
    private final String name;
    /**
     * Forge's registries by name (a private field in Forge 36-47). Mods read it by reflection, scanning the declared fields, e.g. to add a
     * register listener for every registry's entry type: every registry {@link #getRegistry} answers, read when used (a registry a mod adds later
     * is in it from then on).
     */
    @SuppressWarnings("unused")
    private final com.google.common.collect.BiMap<Identifier, ForgeRegistry<?>> registries = new Live();

    /** The registries by name as they are when read: a read-only view (mods only read Forge's map). */
    private final class Live extends com.google.common.collect.ForwardingMap<Identifier, ForgeRegistry<?>>
            implements com.google.common.collect.BiMap<Identifier, ForgeRegistry<?>> {
        @Override
        protected com.google.common.collect.BiMap<Identifier, ForgeRegistry<?>> delegate() {
            return all();
        }

        @Override
        public ForgeRegistry<?> forcePut(Identifier key, ForgeRegistry<?> value) {
            throw new UnsupportedOperationException("the registries by name are read-only");
        }

        @Override
        public java.util.Set<ForgeRegistry<?>> values() {
            return delegate().values();
        }

        @Override
        public com.google.common.collect.BiMap<ForgeRegistry<?>, Identifier> inverse() {
            return delegate().inverse();
        }
    }

    private com.google.common.collect.BiMap<Identifier, ForgeRegistry<?>> all() {
        com.google.common.collect.BiMap<Identifier, ForgeRegistry<?>> out = com.google.common.collect.HashBiMap.create();
        java.util.List<Identifier> keys = new java.util.ArrayList<>(net.minecraft.core.registries.BuiltInRegistries.REGISTRY.keySet());
        keys.add(Identifier.parse(ENCHANTMENT));
        keys.add(Identifier.parse(BIOME));
        for (Identifier key : keys) {
            ForgeRegistry<?> registry = getRegistry(key);
            if (registry != null && !out.containsValue(registry)) out.putIfAbsent(key, registry);
        }
        return com.google.common.collect.Maps.unmodifiableBiMap(out);
    }


    private RegistryManager(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <V> ForgeRegistry<V> getRegistry(Identifier key) {
        var reg = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.getValue(key);
        if (reg == null && key != null && ENCHANTMENT.equals(key.toString())) {
            // a registry Forge kept static and 1.21.1 made data-driven (enchantments): the legacy registry that ForgeRegistries.ENCHANTMENTS reads, whose
            // lookups also answer the world's entries (and stand-ins before a world exists)
            return (ForgeRegistry<V>) (Object) ForgeRegistries.ENCHANTMENTS;
        }
        if (reg == null && key != null && BIOME.equals(key.toString())) {
            // biomes: a Forge registry up to 1.20.1 (ForgeRegistries.BIOMES), data-driven in 1.21.1: the legacy registry ForgeRegistries.BIOMES reads, which
            // answers the world's biomes and, before a world exists, the game's and mods' own (a mod's config reload resolving biome names at server start)
            return (ForgeRegistry<V>) (Object) ForgeRegistries.BIOMES;
        }
        // a registry a legacy mod made in the running NewRegistryEvent: NeoForge adds it to the registry of registries after the event
        if (reg == null) reg = org.kylebeep.legacyconnector.v1_16_5.migrate.Registry1165.made(key);
        return reg == null ? null : ForgeRegistryWrapper.of((net.minecraft.core.Registry) reg);
    }

    private static final String ENCHANTMENT = "minecraft:enchantment";
    private static final String BIOME = "minecraft:worldgen/biome";

    public <V> ForgeRegistry<V> getRegistry(ResourceKey<? extends net.minecraft.core.Registry<V>> key) {
        return getRegistry(key.identifier());
    }

    public <V> Identifier getName(IForgeRegistry<V> registry) {
        return registry.getRegistryName();
    }
}
