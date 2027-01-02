package org.kylebeep.legacyconnector.v1_18_2.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * 1.18's {@code RegistryResourceAccess}: the data-pack files of a registry ({@code data/<namespace>/<registry dir>/<name>.json}), listed and decoded one
 * element at a time. 1.19.3 replaced it with {@code RegistryDataLoader}, which loads whole registries; a mod that reads one entry itself (Compact Machines
 * reads its dimension's level stem to create the level at runtime) gets the same answers from the server's resource manager.
 */
public interface RegistryResourceAccess1182 {
    <E> Collection<ResourceKey<E>> listResources(ResourceKey<? extends Registry<E>> registryKey);

    <E> Optional<DataResult<ParsedEntry<E>>> parseElement(DynamicOps<JsonElement> ops, ResourceKey<? extends Registry<E>> registryKey,
            ResourceKey<E> elementKey, Decoder<E> decoder);

    static RegistryResourceAccess1182 forResourceManager(ResourceManager manager) {
        return new RegistryResourceAccess1182() {
            @Override
            public <E> Collection<ResourceKey<E>> listResources(ResourceKey<? extends Registry<E>> registryKey) {
                String dir = Registries.elementsDirPath(registryKey);
                Collection<ResourceKey<E>> out = new ArrayList<>();
                for (ResourceLocation file : manager.listResources(dir, path -> path.getPath().endsWith(".json")).keySet()) {
                    String path = file.getPath();
                    String name = path.substring(dir.length() + 1, path.length() - ".json".length());
                    out.add(ResourceKey.create(registryKey, ResourceLocation.fromNamespaceAndPath(file.getNamespace(), name)));
                }
                return out;
            }

            @Override
            public <E> Optional<DataResult<ParsedEntry<E>>> parseElement(DynamicOps<JsonElement> ops, ResourceKey<? extends Registry<E>> registryKey,
                    ResourceKey<E> elementKey, Decoder<E> decoder) {
                ResourceLocation id = elementKey.location();
                ResourceLocation file = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), Registries.elementsDirPath(registryKey) + "/" + id.getPath() + ".json");
                Optional<Resource> resource = manager.getResource(file);
                if (resource.isEmpty()) return Optional.empty();
                try (Reader reader = resource.get().openAsReader()) {
                    JsonElement json = JsonParser.parseReader(reader);
                    return Optional.of(decoder.parse(ops, json).map(ParsedEntry::createWithoutId));
                } catch (Exception e) {
                    return Optional.of(DataResult.error(() -> "Failed to parse " + file + " from pack " + resource.get().sourcePackId() + ": " + e));
                }
            }
        };
    }

    /**
     * 1.18.2's {@code InMemoryStorage}: a mod filled one with the built-in elements to load them back into a copy of the built-in registries
     * (PuzzlesLib does, for its biome changes). The layer's copy is the loaded registries themselves, so what is added is not kept.
     */
    class InMemoryStorage implements RegistryResourceAccess1182 {
        public <E> void add(net.minecraft.core.RegistryAccess access, ResourceKey<E> key, com.mojang.serialization.Encoder<E> encoder, int id,
                E value, com.mojang.serialization.Lifecycle lifecycle) {
        }

        @Override
        public <E> Collection<ResourceKey<E>> listResources(ResourceKey<? extends Registry<E>> registryKey) {
            return java.util.List.of();
        }

        @Override
        public <E> Optional<DataResult<ParsedEntry<E>>> parseElement(DynamicOps<JsonElement> ops, ResourceKey<? extends Registry<E>> registryKey,
                ResourceKey<E> elementKey, Decoder<E> decoder) {
            return Optional.empty();
        }
    }

    /** A decoded element and the numeric id a pack fixed for it (1.18 data packs never fix one: empty). */
    record ParsedEntry<E>(E value, OptionalInt fixedId) {
        public static <E> ParsedEntry<E> createWithoutId(E value) {
            return new ParsedEntry<>(value, OptionalInt.empty());
        }

        public static <E> ParsedEntry<E> createWithId(E value, int id) {
            return new ParsedEntry<>(value, OptionalInt.of(id));
        }
    }
}
