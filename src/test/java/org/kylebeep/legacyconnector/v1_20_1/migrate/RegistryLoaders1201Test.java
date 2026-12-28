package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Lifecycle;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod that loads registries of its own with the single steps of 1.20.1's RegistryDataLoader (Veil's particles from the resource packs). */
class RegistryLoaders1201Test {
    private static final ResourceKey<Registry<String>> KEY = ResourceKey.createRegistryKey(Identifier.parse("somemod:quasar/emitters"));

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Files by path, as a pack manager answers them. */
    private record Files(Map<String, String> content) implements ResourceManager {
        @Override
        public Map<Identifier, Resource> listResources(String folder, Predicate<Identifier> wanted) {
            Map<Identifier, Resource> out = new HashMap<>();
            content.forEach((path, json) -> {
                Identifier id = Identifier.parse(path);
                if (id.getPath().startsWith(folder + "/") && wanted.test(id)) {
                    PackResources pack = (PackResources) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {PackResources.class},
                            (p, m, a) -> m.getName().equals("packId") ? "test" : null);
                    out.put(id, new Resource(pack, () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))));
                }
            });
            return out;
        }

        @Override
        public Map<Identifier, List<Resource>> listResourceStacks(String folder, Predicate<Identifier> wanted) {
            return Map.of();
        }

        @Override
        public List<Resource> getResourceStack(Identifier id) {
            return List.of();
        }

        @Override
        public Set<String> getNamespaces() {
            return Set.of("somemod");
        }

        @Override
        public Stream<PackResources> listPacks() {
            return Stream.of();
        }

        @Override
        public Optional<Resource> getResource(Identifier id) {
            return Optional.empty();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void theFilesOfBothFoldersFillTheRegistryAndABrokenOneIsReported() {
        var data = new RegistryDataLoader.RegistryData<>(KEY, Codec.STRING, false);
        Map<ResourceKey<?>, Exception> errors = new HashMap<>();
        var made = RegistryLoaders1201.create(data, Lifecycle.stable(), errors);
        var context = RegistryLoaders1201.createContext(RegistryAccess.EMPTY, List.of(made));
        assertTrue(context.lookup(KEY).isPresent());
        assertTrue(context.lookup(Registries.BIOME).isEmpty());
        made.getSecond().load(new Files(Map.of("somemod:quasar/emitters/fire.json", "\"plain\"", "somemod:somemod/quasar/emitters/ice.json", "\"below the namespace\"",
                "somemod:quasar/emitters/broken.json", "{}", "somemod:quasar/other/x.json", "\"x\"")), context);
        Registry<String> registry = ((Registry<String>) made.getFirst()).freeze();
        assertEquals("plain", registry.getValue(Identifier.parse("somemod:fire")));
        assertEquals("below the namespace", registry.getValue(Identifier.parse("somemod:ice")));
        assertEquals(2, registry.size());
        assertEquals(Set.of(ResourceKey.create(KEY, Identifier.parse("somemod:broken"))), errors.keySet());
        assertTrue(errors.values().iterator().next().getCause() != null);
    }
}
