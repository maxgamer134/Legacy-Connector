package legacyconnector.v1_20_1.net.minecraftforge.registries;

import java.util.Collection;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;

/**
 * Forge 1.20.1's "registry entries from an old save are gone" event: posted on the game bus for one registry when a world is opened whose registry
 * snapshot names entries the running game no longer has; mods remap those names to their new entries. NeoForge 1.21.1 has no such step: the layer posts
 * it from the save's snapshot ({@code MissingMappings1201}) and turns each remap into a registry alias.
 */
public class MissingMappingsEvent extends Event {
    private final ResourceKey<? extends Registry<?>> key;
    private final IForgeRegistry<?> registry;
    private final List<Mapping<?>> mappings;

    /** The facade's earlier constructor (kept: jars translated against it still link): an event for no registry, with nothing missing. */
    public MissingMappingsEvent() {
        this.key = null;
        this.registry = null;
        this.mappings = List.of();
    }

    public MissingMappingsEvent(ResourceKey<? extends Registry<?>> key, IForgeRegistry<?> registry, Collection<Mapping<?>> missed) {
        this.key = key;
        this.registry = registry;
        this.mappings = List.copyOf(missed);
    }

    /** The registry the event is for. */
    public ResourceKey<? extends Registry<?>> getKey() {
        return key;
    }

    public IForgeRegistry<?> getRegistry() {
        return registry;
    }

    /** The missing names of this registry in the given namespace; nothing when the event is for another registry. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> List<Mapping<T>> getMappings(ResourceKey<? extends Registry<T>> registryKey, String modid) {
        if (key == null || !key.equals(registryKey)) return List.of();
        return (List) mappings.stream().filter(m -> m.key != null && m.key.getNamespace().equals(modid)).toList();
    }

    /** All missing names of this registry; nothing when the event is for another registry. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> List<Mapping<T>> getAllMappings(ResourceKey<? extends Registry<T>> registryKey) {
        return key != null && key.equals(registryKey) ? (List) mappings : List.of();
    }

    public enum Action {
        DEFAULT, IGNORE, WARN, FAIL, REMAP
    }

    public static class Mapping<T> implements Comparable<Mapping<T>> {
        final IForgeRegistry<T> registry;
        final Registry<T> pool;
        final Identifier key;
        final int id;
        private Action action = Action.DEFAULT;
        private T target;

        /** The facade's earlier constructor (kept: jars translated against it still link): a mapping of nothing; {@code remap} refuses it. */
        public Mapping() {
            this(null, null, null, -1);
        }

        public Mapping(IForgeRegistry<T> registry, Registry<T> pool, Identifier key, int id) {
            this.registry = registry;
            this.pool = pool;
            this.key = key;
            this.id = id;
        }

        public Identifier getKey() {
            return key;
        }

        public IForgeRegistry<T> getRegistry() {
            return registry;
        }

        public int getId() {
            return id;
        }

        public Action getAction() {
            return action;
        }

        /** The entry a remap points to, or {@code null}. */
        public T getTarget() {
            return target;
        }

        public void remap(T target) {
            if (target == null) throw new NullPointerException("Remap target can not be null");
            if (pool == null || pool.getKey(target) == null) {
                throw new IllegalArgumentException(String.format("Invalid remap target %s for %s: not in the registry", target, key));
            }
            this.action = Action.REMAP;
            this.target = target;
        }

        public void ignore() {
            action = Action.IGNORE;
        }

        public void warn() {
            action = Action.WARN;
        }

        public void fail() {
            action = Action.FAIL;
        }

        @Override
        public int compareTo(Mapping<T> o) {
            if (key == null || o.key == null) return key == o.key ? 0 : key == null ? -1 : 1;
            return key.compareNamespaced(o.key);
        }
    }
}
