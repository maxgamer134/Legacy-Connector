package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.io.Reader;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The steps of 1.20.1's {@code RegistryDataLoader.load}, for a mod that takes them one by one to load registries of its own (Veil's particles, from the
 * resource packs). 1.21.1 keeps the registry and its loader in one private record instead of a {@code Pair}, so the pairs stay the layer's own.
 */
public final class RegistryLoaders1201 {
    private RegistryLoaders1201() {}

    /** {@code RegistryData.create(lifecycle, errors)}: the new registry and what fills it. */
    public static Pair<WritableRegistry<?>, RegistryLoader1201> create(RegistryDataLoader.RegistryData<?> data, Lifecycle lifecycle, Map<ResourceKey<?>, Exception> errors) {
        return createTyped(data, lifecycle, errors);
    }

    private static <T> Pair<WritableRegistry<?>, RegistryLoader1201> createTyped(RegistryDataLoader.RegistryData<T> data, Lifecycle lifecycle, Map<ResourceKey<?>, Exception> errors) {
        WritableRegistry<T> registry = new MappedRegistry<>(data.key(), lifecycle);
        return Pair.of(registry, (resources, context) -> load(data, registry, lifecycle, errors, resources, context));
    }

    /** {@code RegistryDataLoader.createContext(access, pairs)}: lookups of the existing registries and of the new ones, which take references ahead. */
    public static RegistryOps.RegistryInfoLookup createContext(RegistryAccess access, List<? extends Pair<? extends WritableRegistry<?>, ?>> made) {
        Map<ResourceKey<? extends Registry<?>>, RegistryOps.RegistryInfo<?>> known = new HashMap<>();
        access.registries().forEach(e -> known.put(e.key(), existing(e.value())));
        for (var pair : made) known.put(pair.getFirst().key(), created(pair.getFirst()));
        return new RegistryOps.RegistryInfoLookup() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> Optional<RegistryOps.RegistryInfo<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                return Optional.ofNullable((RegistryOps.RegistryInfo<T>) known.get(key));
            }
        };
    }

    private static <T> RegistryOps.RegistryInfo<T> existing(Registry<T> registry) {
        return new RegistryOps.RegistryInfo<>(registry.asLookup(), registry.asTagAddingLookup(), registry.registryLifecycle());
    }

    private static <T> RegistryOps.RegistryInfo<T> created(WritableRegistry<T> registry) {
        return new RegistryOps.RegistryInfo<>(registry.asLookup(), registry.createRegistrationLookup(), registry.registryLifecycle());
    }

    /**
     * The folders of a registry's files. Forge and NeoForge put a mod's registry below its namespace, the game itself (so a Fabric mod's own call of these
     * steps) does not.
     */
    static Set<String> folders(ResourceKey<? extends Registry<?>> key) {
        Set<String> out = new LinkedHashSet<>();
        out.add(Registries.elementsDirPath(key));
        out.add(key.location().getPath());
        return out;
    }

    private static <T> void load(RegistryDataLoader.RegistryData<T> data, WritableRegistry<T> registry, Lifecycle lifecycle, Map<ResourceKey<?>, Exception> errors,
                                 ResourceManager resources, RegistryOps.RegistryInfoLookup context) {
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, context);
        for (String folder : folders(data.key())) {
            FileToIdConverter files = FileToIdConverter.json(folder);
            for (Map.Entry<Identifier, Resource> file : files.listMatchingResources(resources).entrySet()) {
                ResourceKey<T> key = ResourceKey.create(data.key(), files.fileToId(file.getKey()));
                if (registry.containsKey(key)) continue;
                try (Reader reader = file.getValue().openAsReader()) {
                    T value = data.elementCodec().parse(ops, JsonParser.parseReader(reader)).getOrThrow();
                    registry.register(key, value, new RegistrationInfo(Optional.empty(), lifecycle));
                } catch (Exception e) {
                    // the caller reads the cause of each error, as the game's own loader wraps them
                    errors.put(key, new IllegalStateException("Failed to parse " + file.getKey() + " from pack " + file.getValue().sourcePackId(), e));
                }
            }
        }
    }
}
