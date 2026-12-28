package org.kylebeep.legacyconnector.fabric.v1_20_1;

import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.event.registry.RegistryIdRemapCallback;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.IdMappingEvent;

/** Fabric API's {@code RegistryIdRemapCallback}, which Forgified Fabric API refuses with an exception that ends the start: NeoForge tells of the same moment. */
public final class FabricRegistryEvents {
    private static final Map<Identifier, Event<?>> REMAPS = new ConcurrentHashMap<>();
    private static boolean listening;

    private FabricRegistryEvents() {}

    @SuppressWarnings("unchecked")
    public static <T> Event<RegistryIdRemapCallback<T>> idRemap(Registry<T> registry) {
        synchronized (FabricRegistryEvents.class) {
            if (!listening) NeoForge.EVENT_BUS.addListener(IdMappingEvent.class, FabricRegistryEvents::remapped);
            listening = true;
        }
        return (Event<RegistryIdRemapCallback<T>>) REMAPS.computeIfAbsent(registry.key().identifier(), k ->
                EventFactory.<RegistryIdRemapCallback<T>>createArrayBacked(RegistryIdRemapCallback.class, listeners -> state -> {
                    for (RegistryIdRemapCallback<T> l : listeners) l.onRemap(state);
                }));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void remapped(IdMappingEvent event) {
        for (Identifier registry : event.getRegistries()) {
            Event<?> listeners = REMAPS.get(registry);
            ImmutableList<IdMappingEvent.ModRemapping> moved = event.getRemaps(registry);
            if (listeners != null && !moved.isEmpty()) ((RegistryIdRemapCallback) listeners.invoker()).onRemap(new Moved<>(moved));
        }
    }

    /** The entries whose number changed. */
    private static final class Moved<T> implements RegistryIdRemapCallback.RemapState<T> {
        private final Int2IntMap ids = new Int2IntOpenHashMap();
        private final Int2ObjectMap<Identifier> old = new Int2ObjectOpenHashMap<>(), now = new Int2ObjectOpenHashMap<>();

        Moved(ImmutableList<IdMappingEvent.ModRemapping> moved) {
            for (IdMappingEvent.ModRemapping m : moved) {
                ids.put(m.oldId, m.newId);
                old.put(m.oldId, m.key);
                now.put(m.newId, m.key);
            }
        }

        @Override
        public Int2IntMap getRawIdChangeMap() {
            return ids;
        }

        @Override
        public Identifier getIdFromOld(int id) {
            return old.get(id);
        }

        @Override
        public Identifier getIdFromNew(int id) {
            return now.get(id);
        }
    }
}
