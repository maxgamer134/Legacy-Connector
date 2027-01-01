package org.kylebeep.legacyconnector.core.worldgen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dimension types and dimensions legacy mods make in code, written as data (any version; 1.18 made both data). Each version adds a {@link Source}
 * that fills two empty registries the way its mods register (1.16.5: the mods' mixins of {@code DimensionType.registerBuiltin} and {@code
 * defaultDimensions}, {@code v1_16_5/world/ModDimensions1165}); while the generated data pack is written every source runs once and what it
 * registered becomes {@code data/<ns>/dimension_type/<id>.json} ({@link DimensionType#DIRECT_CODEC}) and {@code data/<ns>/dimension/<id>.json}.
 * Legacy generators were made from the world seed, which a data file cannot hold: the dimension's generator is written as a {@link
 * CodeDimensionGenerator} naming the source and the dimension ({@link ChunkGenerator#CODEC} with {@link RegistryOps}), which runs the source again
 * for each world's seed ({@link #generator}) and forwards to the generator it makes. A source that throws is logged; the others are still written.
 * Which one counts when a mod or a data pack brings a file of the same dimension or type is the old game's order. What was made before the files were read
 * ({@link #addSource}) lies below every other pack, so the file is used instead, except what replaces one of the game's own ({@code minecraft:the_end}).
 * What was registered after they were read ({@link #addLateSource}) took the place of whatever held the name, and lies above
 * every other pack.
 */
public final class CodeDimensions {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");

    /**
     * One version's dimension registrations. Registers into the two registries; {@code registries} holds biomes, noise settings and the rest; {@code seed}
     * is the world seed to make the generators with (0 while the files are written, the world's when a world asks). Called on any thread, once per call.
     * {@code types} may hold the types of the sources asked before: a late source may put its own in the place of one ({@link #put}), others leave it.
     */
    public interface Source {
        void collect(MappedRegistry<DimensionType> types, MappedRegistry<LevelStem> stems, RegistryAccess registries, long seed);
    }

    /** A source whose generators are made from the level itself (1.15's {@code Dimension}); its stems only name the dimensions and their types. */
    public interface LevelSource extends Source {
        ChunkGenerator generator(ResourceLocation id, net.minecraft.server.level.ServerLevel level);
    }

    /** Whether {@code label}'s generator of {@code id} cannot be made yet: it needs its level, which does not exist. */
    static boolean awaitsLevel(String label, ResourceLocation id) {
        for (Named n : sources()) if (n.label.equals(label)) return n.source instanceof LevelSource && LevelUnderConstruction.find(id) == null;
        return false;
    }

    /** {@code late}: registers after the game has read the files, see {@link #addLateSource}. */
    private record Named(String label, Source source, boolean late) {
    }

    private static final List<Named> SOURCES = new ArrayList<>();
    private static boolean installed;
    private static final java.util.concurrent.atomic.AtomicBoolean LATE_INSTALLED = new java.util.concurrent.atomic.AtomicBoolean();

    private CodeDimensions() {
    }

    /** Adds a version's source (label: for the log, e.g. "1.16.5"); the pack contributor is installed with the first. */
    public static void addSource(String label, Source source) {
        add(new Named(label, source, false));
    }

    /**
     * A source whose mods registered when the game had read the dimension files already (1.16.5: as the server began to load its levels). Under a name that
     * was held their entry took its place, so what it makes is used instead of any file, and instead of what the sources of {@link #addSource} make.
     */
    public static void addLateSource(String label, Source source) {
        add(new Named(label, source, false));
        if (!LATE_INSTALLED.getAndSet(true)) GeneratedPack.addLateDimensionContributor((type, out) -> {
            if (type == PackType.SERVER_DATA) out.putAll(taken(LATE, Files::late));
        });
    }

    private static synchronized void add(Named source) {
        for (Named n : SOURCES) if (n.label.equals(source.label)) return;
        SOURCES.add(source);
        if (installed) return;
        installed = true;
        GeneratedPack.addDimensionContributor((type, out) -> {
            if (type == PackType.SERVER_DATA) lower(out);
        });
        GeneratedPack.addContributor((type, out) -> {
            if (type == PackType.SERVER_DATA) out.putAll(taken(GAMES, Files::games));
        });
    }

    /** What one collection makes, by the pack it goes to. */
    record Files(Map<String, Supplier<byte[]>> under, Map<String, Supplier<byte[]>> games, Map<String, Supplier<byte[]>> late) {
        Files() {
            this(new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>());
        }
    }

    /** The files of the last collection that replace the game's own, and those of late sources, until their packs take them. */
    private static final AtomicReference<Map<String, Supplier<byte[]>>> GAMES = new AtomicReference<>(), LATE = new AtomicReference<>();

    /** The lowest pack, which the game opens first: collects anew and leaves to the other two what is theirs. */
    private static void lower(Map<String, Supplier<byte[]>> out) {
        Files all = files();
        out.putAll(all.under);
        GAMES.set(all.games);
        LATE.set(all.late);
    }

    private static Map<String, Supplier<byte[]>> taken(AtomicReference<Map<String, Supplier<byte[]>>> left, java.util.function.Function<Files, Map<String, Supplier<byte[]>>> of) {
        Map<String, Supplier<byte[]>> files = left.getAndSet(null);
        return files != null ? files : of.apply(files());   // else opened without the lowest pack
    }

    private static boolean replacesGames(String path) {
        return path.startsWith("data/minecraft/");
    }

    private static synchronized List<Named> sources() {
        return List.copyOf(SOURCES);
    }

    /** Asks every source and writes what it makes. */
    static Files files() {
        Files out = new Files();
        RegistryAccess registries;
        try {
            // the registries code registration of the 1.16 to 1.19 lines feeds (biomes, noise settings, ... of the generators)
            registries = org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.access();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Legacy mods' dimensions are not written: no registries for their generators", e);
            return out;
        }
        MappedRegistry<DimensionType> types = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
        MappedRegistry<LevelStem> made = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        // the stems as written: each dimension's generator made again per world seed by the source that made it
        MappedRegistry<LevelStem> stems = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        List<Named> sources = sources();
        for (Named n : sources) {
            if (n.late) continue;
            collect(n, types, made, registries);
            for (var e : made.entrySet()) {
                if (stems.containsKey(e.getKey())) continue;
                register(stems, e.getKey(), new LevelStem(e.getValue().type(), new CodeDimensionGenerator(n.label, e.getKey().location())));
            }
        }
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        Map<String, Supplier<byte[]>> early = new LinkedHashMap<>();
        write(early, types, stems, ops);
        early.forEach((path, file) -> (replacesGames(path) ? out.games : out.under).put(path, file));
        // each late source with registries of its own: an entry of the same name replaces the one made before it
        for (Named n : sources) {
            if (!n.late) continue;
            Map<ResourceKey<DimensionType>, DimensionType> before = new LinkedHashMap<>();
            MappedRegistry<DimensionType> seen = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
            for (var e : types.entrySet()) {
                before.put(e.getKey(), e.getValue());
                register(seen, e.getKey(), e.getValue());
            }
            MappedRegistry<LevelStem> own = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
            collect(n, seen, own, registries);
            MappedRegistry<DimensionType> ownTypes = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
            for (var e : seen.entrySet()) {
                if (before.get(e.getKey()) == e.getValue()) continue;
                register(ownTypes, e.getKey(), e.getValue());
                put(types, e.getKey(), e.getValue());
            }
            MappedRegistry<LevelStem> ownStems = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
            for (var e : own.entrySet()) {
                register(ownStems, e.getKey(), new LevelStem(e.getValue().type(), new CodeDimensionGenerator(n.label, e.getKey().location())));
            }
            write(out.late, ownTypes, ownStems, ops);
        }
        return out;
    }

    private static void collect(Named n, MappedRegistry<DimensionType> types, MappedRegistry<LevelStem> stems, RegistryAccess registries) {
        try {
            n.source.collect(types, stems, registries, 0L);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("{} mods' dimension types or dimensions could not be made", n.label, e);
        }
    }

    /**
     * The generator a source makes for its dimension {@code id} with {@code seed} (a world's), or null (no such source or dimension, or it threw:
     * logged). {@code registries}: the world's, or null without a server (a source that needs them then makes nothing).
     */
    public static ChunkGenerator generator(String label, ResourceLocation id, long seed, RegistryAccess registries) {
        Source source = null;
        for (Named n : sources()) if (n.label.equals(label)) source = n.source;
        if (source == null) {
            LOG.warn("The dimension {} was made by {} mods, which are not loaded; it uses the vanilla overworld generator", id, label);
            return null;
        }
        if (source instanceof LevelSource ofLevel) {
            net.minecraft.server.level.ServerLevel level = LevelUnderConstruction.find(id);
            if (level == null) return null;
            try {
                ChunkGenerator made = ofLevel.generator(id, level);
                if (made == null) LOG.warn("{} mods made no generator for the dimension {}; it uses the vanilla overworld generator", label, id);
                return made;
            } catch (RuntimeException | LinkageError e) {
                LOG.error("{} mods could not make the generator of the dimension {}; it uses the vanilla overworld generator", label, id, e);
                return null;
            }
        }
        MappedRegistry<DimensionType> types = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
        MappedRegistry<LevelStem> stems = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        try {
            source.collect(types, stems, registries, seed);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("{} mods could not make the dimension {} for seed {}; it uses the vanilla overworld generator", label, id, seed, e);
            return null;
        }
        LevelStem stem = stems.get(id);
        if (stem == null) {
            LOG.warn("{} mods no longer make the dimension {}; it uses the vanilla overworld generator", label, id);
            return null;
        }
        return stem.generator();
    }

    /** Registers {@code value} under {@code key} unless the key is taken (a source's registries are shared; the first wins). */
    public static <T> boolean register(MappedRegistry<T> registry, ResourceKey<T> key, T value) {
        if (registry.containsKey(key)) return false;
        registry.register(key, value, RegistrationInfo.BUILT_IN);
        return true;
    }

    /** Registers {@code value} under {@code key}, in the place of the entry that holds it, if one does (as 1.16.5's registries did). */
    public static <T> void put(MappedRegistry<T> registry, ResourceKey<T> key, T value) {
        if (!register(registry, key, value)) org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryOverrides1201.replace(registry, key, value);
    }

    /** Writes the types and stems (null: none); returns how many files. */
    public static int write(Map<String, Supplier<byte[]>> out, Registry<DimensionType> types, Registry<LevelStem> stems, RegistryOps<JsonElement> ops) {
        int files = 0;
        for (var e : types.entrySet()) {
            ResourceLocation id = e.getKey().location();
            var json = DimensionType.DIRECT_CODEC.encodeStart(ops, e.getValue());
            if (json.error().isPresent()) {
                LOG.warn("The dimension type {} cannot be written as data: {}", id, json.error().get().message());
                continue;
            }
            put(out, "data/" + id.getNamespace() + "/dimension_type/" + id.getPath() + ".json", json.getOrThrow());
            files++;
        }
        if (stems == null) return files;
        for (var e : stems.entrySet()) {
            ResourceLocation id = e.getKey().location();
            LevelStem stem = e.getValue();
            ResourceLocation type = stem.type().unwrapKey().map(ResourceKey::location).orElseGet(() -> types.getKey(stem.type().value()));
            if (type == null) {
                LOG.warn("The dimension {} names a dimension type that was not registered; it is not written", id);
                continue;
            }
            var generator = ChunkGenerator.CODEC.encodeStart(ops, stem.generator());
            if (generator.error().isPresent()) {
                LOG.warn("The generator of the dimension {} cannot be written as data: {}", id, generator.error().get().message());
                continue;
            }
            JsonObject json = new JsonObject();
            json.addProperty("type", type.toString());
            json.add("generator", generator.getOrThrow());
            put(out, "data/" + id.getNamespace() + "/dimension/" + id.getPath() + ".json", json);
            files++;
        }
        if (files > 0) LOG.info("{} dimension type(s) and dimension(s) of legacy mods written as data", files);
        return files;
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonElement json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }
}
