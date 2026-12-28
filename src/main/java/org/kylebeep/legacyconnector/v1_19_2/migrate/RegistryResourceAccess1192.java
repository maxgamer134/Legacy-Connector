package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * 1.19.2's {@code RegistryResourceAccess} (removed in 1.19.3, whose registry loader reads the data pack itself): the JSON entries of a data-driven
 * registry in a resource manager, by key, each parsed on demand with the caller's ops and decoder. Only the resource manager form is kept (the
 * in-memory form served 1.19.2's built-in registry export). Row: forward/1.19.2/mc-classes.tsv.
 */
public interface RegistryResourceAccess1192 {
    <E> Map<ResourceKey<E>, EntryThunk<E>> listResources(ResourceKey<? extends Registry<E>> registryKey);

    <E> Optional<EntryThunk<E>> getResource(ResourceKey<E> key);

    /** An entry not parsed yet. */
    interface EntryThunk<E> {
        DataResult<ParsedEntry<E>> parseElement(DynamicOps<JsonElement> ops, Decoder<E> decoder);
    }

    /** A parsed entry and the fixed network id it asked for (none from a data pack). */
    record ParsedEntry<E>(E value, OptionalInt fixedId) {
        public static <E> ParsedEntry<E> createWithoutId(E value) {
            return new ParsedEntry<>(value, OptionalInt.empty());
        }

        public static <E> ParsedEntry<E> createWithId(E value, int id) {
            return new ParsedEntry<>(value, OptionalInt.of(id));
        }
    }

    static RegistryResourceAccess1192 forResourceManager(ResourceManager manager) {
        return new RegistryResourceAccess1192() {
            @Override
            public <E> Map<ResourceKey<E>, EntryThunk<E>> listResources(ResourceKey<? extends Registry<E>> registryKey) {
                FileToIdConverter files = FileToIdConverter.json(Registries.elementsDirPath(registryKey));
                Map<ResourceKey<E>, EntryThunk<E>> out = new LinkedHashMap<>();
                for (Map.Entry<Identifier, Resource> e : files.listMatchingResources(manager).entrySet()) {
                    out.put(ResourceKey.create(registryKey, files.fileToId(e.getKey())), thunk(e.getKey(), e.getValue()));
                }
                return out;
            }

            @Override
            public <E> Optional<EntryThunk<E>> getResource(ResourceKey<E> key) {
                @SuppressWarnings({"unchecked", "rawtypes"})
                ResourceKey<? extends Registry<E>> registry = (ResourceKey) ResourceKey.createRegistryKey(key.registry());
                Identifier file = FileToIdConverter.json(Registries.elementsDirPath(registry)).idToFile(key.identifier());
                return manager.getResource(file).map(r -> thunk(file, r));
            }

            private <E> EntryThunk<E> thunk(Identifier file, Resource resource) {
                return (ops, decoder) -> {
                    try (Reader reader = resource.openAsReader()) {
                        JsonElement json = JsonParser.parseReader(reader);
                        return decoder.parse(ops, json).map(ParsedEntry::createWithoutId);
                    } catch (Exception ex) {
                        return DataResult.error(() -> "Failed to parse " + file + ": " + ex.getMessage());
                    }
                };
            }

            @Override
            public String toString() {
                return "ResourceAccess[" + manager + "]";
            }
        };
    }
}
