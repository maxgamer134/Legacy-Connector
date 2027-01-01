package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Collection;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import org.kylebeep.legacyconnector.v1_18_2.Buses1182;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 36's own registries (forward stage A1): a mod made one in {@code RegistryEvent.NewRegistry} with {@code builder.create()}, which answered the
 * registry at once. NeoForge makes registries in {@code NewRegistryEvent}: during it the layer posts {@link NewRegistry1165} on the hosted mods'
 * buses and {@link #create} adds each builder to the running event.
 */
public final class Registry1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static volatile NewRegistryEvent current;
    /** The registries {@link #create} made, by name, for {@link #getWrapper}: NeoForge adds them to the registry of registries only after the event. */
    private static final java.util.Map<net.minecraft.resources.ResourceLocation, Registry<?>> MADE = new java.util.concurrent.ConcurrentHashMap<>();

    private Registry1165() {}

    /** Hooks the event into the layer's mod bus; {@code modIds} are the hosted Forge mods. */
    public static void install(IEventBus layerBus, Collection<String> modIds) {
        // Forge 36 events NeoForge has no counterpart for, posted from NeoForge's (a listener registration does not initialize the event class)
        UseHoeEvent1165.install();
        TagsUpdated1165.install();
        Events1165.install();
        layerBus.addListener((NewRegistryEvent e) -> {
            current = e;
            try {
                Buses1182.postEach(modIds, NewRegistry1165::new, "RegistryEvent.NewRegistry");
            } finally {
                current = null;
            }
        });
    }

    /** {@code RegistryBuilder.create()}: the registry, made in the running {@code NewRegistryEvent}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IForgeRegistry create(RegistryBuilder builder) {
        NewRegistryEvent event = current;
        if (event != null) {
            IForgeRegistry made = (IForgeRegistry) ForgeApi1201.newRegistryCreate(event, builder).get();
            if (made instanceof ForgeRegistryWrapper w && builder.mcc$name() != null) {
                MADE.put(builder.mcc$name(), w.mcc$registry());
                if (builder.mcc$type() != null) org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.registryType(builder.mcc$type(), w.mcc$registry());
                // the mod fills it in its RegistryEvent.Register<type> handler
                org.kylebeep.legacyconnector.v1_18_2.Registry1182.modRegistry(ResourceKey.createRegistryKey(builder.mcc$name()), builder.mcc$type());
            }
            return made;
        }
        // outside the event (Forge 36 allowed it until the registries froze): made now, added when NeoForge's event comes
        ResourceKey key = ResourceKey.createRegistryKey(builder.mcc$name());
        Registry registry = builder.mcc$toNeo(key).create();
        MADE.put(key.location(), registry);
        builder.mcc$runCreate(key);
        if (builder.mcc$type() != null) org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.registryType(builder.mcc$type(), registry);
        org.kylebeep.legacyconnector.v1_18_2.Registry1182.modRegistry(key, builder.mcc$type());
        ModContainer container = ModLoadingContext.get().getActiveContainer();
        IEventBus bus = container == null ? null : container.getEventBus();
        if (bus == null) LOG.warn("Legacy Connector: registry {} made outside a mod's construction is not added to the game", key.location());
        else bus.addListener(NewRegistryEvent.class, (Consumer<NewRegistryEvent>) e -> e.register(registry));
        return new ForgeRegistryWrapper(registry);
    }

    /**
     * A registry a legacy mod made with {@code RegistryBuilder.create()}, by name, or null. NeoForge adds a registry made in its
     * {@code NewRegistryEvent} to the registry of registries only after the event, while Forge 36's {@code create()} made it a registry at once:
     * a mod that looks its new registry up right after making it ({@code RegistryManager.ACTIVE.getRegistry(Type.class)}, a
     * {@code DeferredRegister.create} in a class the handler loads) gets it from here.
     */
    public static Registry<?> made(ResourceLocation name) {
        return name == null ? null : MADE.get(name);
    }

    /**
     * Forge 36's {@code GameData.getWrapper(key, lifecycle[, defaultKey])}: the vanilla view of a Forge registry. Every NeoForge registry is one, so
     * this is the registry itself (one a mod made here, or one already in the registry of registries); the lifecycle is not kept.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.core.DefaultedRegistry getWrapper(ResourceKey key, com.mojang.serialization.Lifecycle lifecycle, String defaultKey) {
        Registry<?> r = getWrapper(key, lifecycle);
        if (r instanceof net.minecraft.core.DefaultedRegistry d) return d;
        throw new IllegalStateException("Legacy Connector: registry " + key.location() + " has no default key");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.core.MappedRegistry getWrapper(ResourceKey key, com.mojang.serialization.Lifecycle lifecycle) {
        Registry<?> r = MADE.get(key.location());
        if (r == null) r = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(key.location());
        if (r == null) throw new IllegalStateException("Legacy Connector: no registry " + key.location());
        return (net.minecraft.core.MappedRegistry) r;
    }

    /** 1.20.1's form with a default key, which answers a {@code MappedRegistry} too. */
    @SuppressWarnings("rawtypes")
    public static net.minecraft.core.MappedRegistry getDefaultedWrapper(ResourceKey key, com.mojang.serialization.Lifecycle lifecycle, String defaultKey) {
        return (net.minecraft.core.MappedRegistry) getWrapper(key, lifecycle, defaultKey);
    }

    /** {@code new DefaultedRegistry(name, key, lifecycle)}: a mod's own registry that answers its default entry for an unknown one. */
    public static <T> net.minecraft.core.DefaultedMappedRegistry<T> newDefaultedRegistry(String name,
            net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> key, com.mojang.serialization.Lifecycle lifecycle) {
        return new net.minecraft.core.DefaultedMappedRegistry<>(name, key, lifecycle, false);
    }

    /** {@code register(key, value, lifecycle)} on such a registry up to 1.18.2: it answers the value. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Object register(net.minecraft.core.DefaultedRegistry registry, net.minecraft.resources.ResourceKey key, Object value,
            com.mojang.serialization.Lifecycle lifecycle) {
        return Misc1165.registerValue((net.minecraft.core.WritableRegistry) registry, key, value, lifecycle);
    }

    /** {@code registerMapping(id, key, value, lifecycle)}: 1.21.1 registries number their entries themselves, so the entry gets the next id. */
    public static Object registerMapping(net.minecraft.core.DefaultedRegistry<?> registry, int id, net.minecraft.resources.ResourceKey<?> key, Object value,
            com.mojang.serialization.Lifecycle lifecycle) {
        return register(registry, key, value, lifecycle);
    }
}
