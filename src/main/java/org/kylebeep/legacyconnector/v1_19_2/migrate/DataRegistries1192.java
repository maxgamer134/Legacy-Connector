package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryDataLoader.RegistryData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;

/**
 * Data pack registries a 1.18.2/1.19.2 mod adds through Forge's own hook ({@code DataPackRegistriesHooks.addRegistryCodec(new RegistryAccess.RegistryData(key,
 * codec, networkCodec))} in its constructor, instead of the event), and the vanilla structure sets that were static holders.
 */
public final class DataRegistries1192 {
    private DataRegistries1192() {}

    /** The codec each entry made here goes to clients with; 1.21.1's record does not hold it. */
    private static final Map<RegistryData<?>, Codec<?>> NETWORK = Collections.synchronizedMap(new IdentityHashMap<>());
    private static final List<RegistryData<?>> ADDED = new ArrayList<>();
    private static boolean sent;

    /** {@code new RegistryAccess.RegistryData(key, codec, networkCodec)}; a null network codec keeps the registry on the server. */
    public static <E> RegistryData<E> registryData(ResourceKey<? extends Registry<E>> key, Codec<E> codec, Codec<E> networkCodec) {
        RegistryData<E> data = new RegistryData<>(key, codec, false);
        if (networkCodec != null) NETWORK.put(data, networkCodec);
        return data;
    }

    /** {@code new RegistryAccess.RegistryData(key, codec)}: a registry clients do not get. */
    public static <E> RegistryData<E> registryData(ResourceKey<? extends Registry<E>> key, Codec<E> codec) {
        return registryData(key, codec, null);
    }

    /** {@code DataPackRegistriesHooks.addRegistryCodec(data)}: kept for NeoForge's event, which comes after every mod's constructor. */
    public static void addRegistryCodec(RegistryData<?> data) {
        synchronized (ADDED) {
            if (sent) throw new IllegalStateException("Data pack registry " + data.key().identifier() + " added after the registry event");
            ADDED.add(data);
        }
    }

    /** Mod bus listener of the layer. */
    public static void onNewRegistry(DataPackRegistryEvent.NewRegistry event) {
        List<RegistryData<?>> added;
        synchronized (ADDED) {
            sent = true;
            added = List.copyOf(ADDED);
        }
        for (RegistryData<?> data : added) add(event, data);
    }

    @SuppressWarnings("unchecked")
    private static <E> void add(DataPackRegistryEvent.NewRegistry event, RegistryData<E> data) {
        // in full, as the event's own path: a codec made for the wire cannot read the pack's files on a client that has the same pack
        legacyconnector.v1_20_1.ForgeApiTail1201.dataPackRegistryFullSync(event, (ResourceKey<Registry<E>>) data.key(), data.elementCodec(), (Codec<E>) NETWORK.get(data));
    }

    /** A vanilla {@code StructureSets} field (a holder up to 1.19.2, a key since): the world's holder while one runs, as each read asks again. */
    public static Holder<StructureSet> structureSet(String field) {
        return BuiltinRegistries1192.reference(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.withDefaultNamespace(field.toLowerCase(java.util.Locale.ROOT))));
    }
}
