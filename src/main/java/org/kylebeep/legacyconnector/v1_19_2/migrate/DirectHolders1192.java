package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The generation settings of a biome built in code, with every feature and carver a reference. 1.16 and 1.17 code adds configured features and
 * carvers to a biome as objects (the layer makes them direct holders); next to vanilla's features, which are references, the biome's lists are mixed,
 * which 1.21.1's codec refuses ("Mixed type list"), and the biome could not be written as data: it was left out. Each direct feature or carver gets an
 * id in the stand-in of its 1.19.2 built-in registry (a file of the layer's data pack, as a 1.21.1 mod ships it), so the lists hold references only,
 * as 1.16's own data did (1.16 named such objects inline or by id). One that cannot be written as data is left out of the biome (reported), not the
 * biome itself; a null one (a mod's field read before it was set) likewise.
 */
public final class DirectHolders1192 {
    private DirectHolders1192() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.19.2");
    /** The reference each direct object got, by object (the same feature in many biomes is one file). */
    private static final Map<Object, Holder<?>> NAMED = new IdentityHashMap<>();
    private static final Map<String, Integer> COUNTERS = new java.util.HashMap<>();

    /** {@code settings} with references in place of direct holders (the same object if it had none). */
    public static synchronized BiomeGenerationSettings named(BiomeGenerationSettings settings) {
        boolean direct = false;
        for (HolderSet<PlacedFeature> step : settings.features()) {
            for (Holder<PlacedFeature> h : step) direct |= h == null || h.kind() == Holder.Kind.DIRECT;
        }
        for (GenerationStep.Carving carving : GenerationStep.Carving.values()) {
            for (Holder<ConfiguredWorldCarver<?>> h : settings.getCarvers(carving)) direct |= h == null || h.kind() == Holder.Kind.DIRECT;
        }
        if (!direct) return settings;
        String owner = owner();
        BiomeGenerationSettings.PlainBuilder out = new BiomeGenerationSettings.PlainBuilder();
        for (GenerationStep.Carving carving : GenerationStep.Carving.values()) {
            for (Holder<ConfiguredWorldCarver<?>> h : settings.getCarvers(carving)) {
                Holder<ConfiguredWorldCarver<?>> ref = reference(Registries.CONFIGURED_CARVER, ConfiguredWorldCarver.DIRECT_CODEC, h, owner, "carver");
                if (ref != null) out.addCarver(carving, ref);
            }
        }
        java.util.List<HolderSet<PlacedFeature>> features = settings.features();
        for (int i = 0; i < features.size(); i++) {
            for (Holder<PlacedFeature> h : features.get(i)) {
                Holder<PlacedFeature> ref = reference(Registries.PLACED_FEATURE, PlacedFeature.DIRECT_CODEC, h, owner, "feature");
                if (ref != null) out.addFeature(i, ref);
            }
        }
        return out.build();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> Holder<T> reference(ResourceKey<? extends Registry<T>> registry, com.mojang.serialization.Encoder<T> codec, Holder<T> holder,
            String owner, String what) {
        if (holder == null || holder.kind() != Holder.Kind.DIRECT) {
            if (holder == null) dropped(owner, what, "a null " + what + " (a field the mod read before it was set)");
            return holder;
        }
        T value = holder.value();
        if (value == null) {
            dropped(owner, what, "a " + what + " without a value");
            return null;
        }
        // the game's own carver (a 1.16 Carvers.X read): by its id, as the game's biomes name it
        var vanilla = org.kylebeep.legacyconnector.v1_16_5.world.VanillaCarvers1165.keyOf(value);
        if (vanilla != null) return (Holder<T>) BuiltinRegistries1192.reference((ResourceKey) vanilla);
        Holder<?> known = NAMED.get(value);
        if (known != null) return (Holder<T>) known;
        // an object the mod also registered under its own id (1.16 BOP adds its registered carver to the biome as the object): by that id, as 1.16's
        // data named it; a second, generated id would be a duplicate value the registry refuses
        var registered = BuiltinRegistries1192.registeredHolder(registry, value);
        if (registered.isPresent()) {
            NAMED.put(value, registered.get());
            return registered.get();
        }
        var encoded = WorldgenData1192.encode(codec, value);
        // "Unregistered holder" only: a feature type or placement type its mod (or the layer) registers at a later registry event (BOP builds its
        // biomes before its features' event; 181 of the layer's own 1.17 random patches and 125 of BOP's features were lost this way). It gets its
        // id now; whether it can be written is decided when the data pack is written (WorldgenData1192.files leaves it out of the biome then)
        if (encoded.error().isPresent() && !onlyUnregistered(encoded.error().get().message())) {
            dropped(owner, what, what + " " + value + " cannot be written as data (" + encoded.error().get().message() + ")");
            NAMED.put(value, null);
            return null;
        }
        int n = COUNTERS.merge(owner + "/" + what, 1, Integer::sum);
        Identifier id = Identifier.fromNamespaceAndPath("legacyconnector", "generated/" + owner + "/" + what + "_" + n);
        Holder<T> ref = BuiltinRegistries1192.register((Registry<T>) BuiltinRegistries1192.standIn(registry), ResourceKey.create((ResourceKey) registry, id),
                value);
        NAMED.put(value, ref);
        return ref;
    }

    /** Every reason of a failed encoding is an unregistered holder (of a registry that may still get it), or the plain-JSON attempt's. */
    static boolean onlyUnregistered(String message) {
        if (message == null || message.isEmpty()) return false;
        for (String part : message.split(" \\| |; ")) {
            String p = part.trim();
            // the plain-JSON attempt of the chain cannot write any reference ("Can't access registry"): no sign of anything else
            if (!p.isEmpty() && !p.startsWith("Unregistered holder in ") && !p.startsWith("Can't access registry")) return false;
        }
        return true;
    }

    private static void dropped(String owner, String what, String reason) {
        LOG.warn("Biome of {}: {} left out of the biome: {}", owner, what, reason);
        org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.DROPPED_DATA,
                owner, "biome " + what, reason);
    }

    /** The mod building the biome (its namespace), for the ids and the report. */
    private static String owner() {
        try {
            String ns = net.neoforged.fml.ModLoadingContext.get().getActiveNamespace();
            if (ns != null && !ns.isEmpty() && Identifier.isValidNamespace(ns)) return ns;
        } catch (RuntimeException | LinkageError ignored) {
            // no mod loading context (a unit test)
        }
        return "unknown";
    }
}
