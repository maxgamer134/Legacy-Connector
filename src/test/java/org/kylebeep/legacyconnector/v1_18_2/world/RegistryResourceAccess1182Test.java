package org.kylebeep.legacyconnector.v1_18_2.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.dimension.LevelStem;
import org.junit.jupiter.api.Test;

/** 1.18's {@code RegistryResourceAccess} over a resource manager: listing a registry's files and decoding one of them. */
class RegistryResourceAccess1182Test {
    private static ResourceManager manager(Map<String, String> files) {
        Map<Identifier, Resource> resources = new TreeMap<>();
        files.forEach((path, json) -> resources.put(Identifier.parse(path),
                new Resource(null, () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)))));
        return new ResourceManager() {
            @Override
            public Set<String> getNamespaces() {
                return Set.of("example", "minecraft");
            }

            @Override
            public List<Resource> getResourceStack(Identifier location) {
                Resource r = resources.get(location);
                return r == null ? List.of() : List.of(r);
            }

            @Override
            public Map<Identifier, Resource> listResources(String path, Predicate<Identifier> filter) {
                Map<Identifier, Resource> out = new TreeMap<>();
                resources.forEach((id, r) -> {
                    if (id.getPath().startsWith(path + "/") && filter.test(id)) out.put(id, r);
                });
                return out;
            }

            @Override
            public Map<Identifier, List<Resource>> listResourceStacks(String path, Predicate<Identifier> filter) {
                Map<Identifier, List<Resource>> out = new TreeMap<>();
                listResources(path, filter).forEach((id, r) -> out.put(id, List.of(r)));
                return out;
            }

            @Override
            public Stream<PackResources> listPacks() {
                return Stream.empty();
            }

            @Override
            public Optional<Resource> getResource(Identifier location) {
                return Optional.ofNullable(resources.get(location));
            }
        };
    }

    @Test
    void listsAndDecodesOneEntryOfARegistry() {
        ResourceManager manager = manager(Map.of(
                "example:dimension/compact_world.json", "{\"type\":\"example:compact\"}",
                "minecraft:dimension/overworld.json", "{\"type\":\"minecraft:overworld\"}",
                "example:dimension_type/compact.json", "{}"));
        RegistryResourceAccess1182 access = RegistryResourceAccess1182.forResourceManager(manager);
        assertEquals(Set.of(ResourceKey.create(Registries.LEVEL_STEM, Identifier.parse("example:compact_world")),
                ResourceKey.create(Registries.LEVEL_STEM, Identifier.parse("minecraft:overworld"))), Set.copyOf(access.<LevelStem>listResources(Registries.LEVEL_STEM)));

        Codec<String> type = Codec.STRING.fieldOf("type").codec();
        @SuppressWarnings({"unchecked", "rawtypes"})
        ResourceKey<String> key = (ResourceKey) ResourceKey.create(Registries.LEVEL_STEM, Identifier.parse("example:compact_world"));
        @SuppressWarnings({"unchecked", "rawtypes"})
        var registry = (ResourceKey) Registries.LEVEL_STEM;
        @SuppressWarnings("unchecked")
        Optional<com.mojang.serialization.DataResult<RegistryResourceAccess1182.ParsedEntry<String>>> parsed =
                access.parseElement((com.mojang.serialization.DynamicOps<JsonElement>) JsonOps.INSTANCE, registry, key, type);
        assertTrue(parsed.isPresent());
        RegistryResourceAccess1182.ParsedEntry<String> entry = parsed.get().getOrThrow();
        assertEquals("example:compact", entry.value());
        assertTrue(entry.fixedId().isEmpty());

        @SuppressWarnings({"unchecked", "rawtypes"})
        ResourceKey<String> missing = (ResourceKey) ResourceKey.create(Registries.LEVEL_STEM, Identifier.parse("example:nope"));
        @SuppressWarnings("unchecked")
        var none = access.parseElement((com.mojang.serialization.DynamicOps<JsonElement>) JsonOps.INSTANCE, registry, missing, type);
        assertTrue(none.isEmpty());
    }
}
