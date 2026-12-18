package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import com.google.common.collect.ImmutableList;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.GenericEvent;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.resources.ResourceLocation;

/**
 * Forge 1.18.2's {@code RegistryEvent.MissingMappings<T>}: "registry entries from an old save are gone". It was a mod-bus event (Forge 41 moved it to the
 * game bus as {@code MissingMappingsEvent}), so mods add their listener on the mod bus, which NeoForge accepts only for {@code IModBusEvent} types.
 * NeoForge 1.21.1 has no such step: the event links and is never posted; listeners added on the game bus are dropped ({@link NeverPosted1182}).
 *
 * <p>The lists are Forge's {@code ImmutableList} (1.16.5 and 1.18.2 both declare it); {@link MissingMappingLists1182} keeps the {@code List} descriptors
 * this class had before as bridge methods, so a jar translated against them still links. 1.16.5's {@code getMappings()} took the mod id from the active
 * mod container.</p>
 */
public class MissingMappings1182<T> extends GenericEvent<T> implements net.neoforged.fml.event.IModBusEvent, NeverPosted1182,
        MissingMappingLists1182<MissingMappings1182.Mapping<T>> {
    public MissingMappings1182() {
    }

    public ResourceLocation getName() {
        return null;
    }

    public IForgeRegistry<T> getRegistry() {
        return null;
    }

    /** Forge 1.16.5: the mappings of the mod whose listener runs. */
    public ImmutableList<Mapping<T>> getMappings() {
        return ImmutableList.of();
    }

    @Override
    public ImmutableList<Mapping<T>> getMappings(String modid) {
        return ImmutableList.of();
    }

    @Override
    public ImmutableList<Mapping<T>> getAllMappings() {
        return ImmutableList.of();
    }

    /** Forge 1.18.2's {@code MissingMappings.Mapping}: the name and id are public fields. */
    public static class Mapping<T> implements Comparable<Mapping<T>> {
        public final IForgeRegistry<T> registry;
        public final ResourceLocation key;
        public final int id;

        public Mapping(IForgeRegistry<T> registry, ResourceLocation key, int id) {
            this.registry = registry;
            this.key = key;
            this.id = id;
        }

        public void ignore() {
        }

        public void warn() {
        }

        public void fail() {
        }

        public void remap(T target) {
        }

        public IForgeRegistry<T> getRegistry() {
            return registry;
        }

        public Action getAction() {
            return Action.DEFAULT;
        }

        public T getTarget() {
            return null;
        }

        @Override
        public int compareTo(Mapping<T> o) {
            return Integer.compare(id, o.id);
        }
    }

    public enum Action {
        DEFAULT, IGNORE, WARN, FAIL, REMAP
    }
}
