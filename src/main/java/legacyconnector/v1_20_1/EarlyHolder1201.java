package legacyconnector.v1_20_1;

import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * A Forge 1.20.1 mod's registry entry. NeoForge 1.21.1 fills the registries in another order (items come before particle types), so an item class
 * with {@code static final ... = PARTICLE.get()} read an entry that was not there yet and the item could not be made. An entry that is read while
 * another entry is being made is made then; its own registration later puts that same object into the registry.
 * <p>
 * A registry that is data-driven in 1.21.1 (banner patterns...) had built-in entries in 1.20.1, so a mod could read its holder while it loaded; now
 * there is no registry to bind to then (NeoForge: "Registry not present").
 * <p>
 * The same goes for an entry read while a hosted mod makes its registries ({@link org.kylebeep.legacyconnector.v1_20_1.MakingRegistries1201}).
 * <p>
 * While the layer posts Forge 36 to 40's {@code RegistryEvent.Register} of a registry, an entry of that registry is made when read: Forge's deferred
 * register had registered it before the mods' subscribers got the event (a mod registering its screens in the menu event reads its menu types). Such a holder answers with the entry of the running game's registries once a
 * world exists, and before that with the mod's own value (see {@link org.kylebeep.legacyconnector.v1_20_1.migrate.DataEntryKeys1201}).
 */
final class EarlyHolder1201<R, T extends R> extends DeferredHolder<R, T> {
    private final Entry<T> entry;

    EarlyHolder1201(ResourceKey<R> key, Entry<T> entry) {
        super(key);
        this.entry = entry;
    }

    /** A 1.14/1.15 structure registered as a feature is answered as the structure ({@code LegacyStructureEntry1152}). */
    @Override
    @SuppressWarnings("unchecked")
    public T value() {
        return (T) org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyStructures1152.unwrap(held());
    }

    private T held() {
        if (isBound()) return super.value();
        if (net.minecraft.core.registries.BuiltInRegistries.REGISTRY.containsKey(getKey().registry())) {
            T early = entry.early();
            // Forge 36 to 40's deferred registers had registered their entries before the mods' subscribers got the legacy event of the registry
            if (early == null && org.kylebeep.legacyconnector.v1_18_2.Registry1182.inLegacyEvent(getKey().registry())) early = entry.get();
            // another mod's handler, before anything is registered, runs code this entry's mod hooked into
            if (early == null && org.kylebeep.legacyconnector.v1_20_1.MakingRegistries1201.now()) early = entry.ahead();
            return early != null ? early : super.value();
        }
        return dataDriven();
    }

    @SuppressWarnings("unchecked")
    private T dataDriven() {
        ResourceKey<R> key = getKey();
        var live = org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries()
                .registry(ResourceKey.<R>createRegistryKey(key.registry())).flatMap(r -> r.getOptional(key));
        if (live.isPresent()) return (T) live.get();
        T own = entry.get();
        org.kylebeep.legacyconnector.v1_20_1.migrate.DataEntryKeys1201.remember(own, key);
        return own;
    }

    /** The one value of an entry, whoever asks first. */
    static final class Entry<T> implements Supplier<T> {
        /** How many entries this thread is making: registries are open for new objects only then. */
        private static final ThreadLocal<int[]> MAKING = ThreadLocal.withInitial(() -> new int[1]);
        private final Supplier<T> maker;
        private T value;
        private boolean making;

        Entry(Supplier<T> maker) {
            this.maker = maker;
        }

        @Override
        public synchronized T get() {
            if (value != null) return value;
            int[] depth = MAKING.get();
            depth[0]++;
            making = true;
            try {
                return value = maker.get();
            } finally {
                making = false;
                depth[0]--;
            }
        }

        /** The value for a reader before the registration, or null when none is being made or this entry needs itself. */
        synchronized T early() {
            if (value != null) return value;
            return MAKING.get()[0] == 0 ? null : ahead();
        }

        /** The value, made now if need be; null when this entry needs itself. */
        synchronized T ahead() {
            if (value != null) return value;
            return making ? null : get();
        }
    }
}
