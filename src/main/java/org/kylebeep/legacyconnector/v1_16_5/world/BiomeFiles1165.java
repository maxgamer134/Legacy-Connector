package org.kylebeep.legacyconnector.v1_16_5.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilderConfiguration1165;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;

/**
 * The category, depth, scale and surface builder that the biome files of 1.16 to 1.18.2 mods give, which the loader wrote beside the converted files
 * ({@code META-INF/legacyconnector/biomes-1165.tsv}). A file stands over what the code of a mod built under the same id: 1.16 read the biomes of a
 * world from the data packs, and a biome registered in code was only what no file replaced.
 */
final class BiomeFiles1165 {
    /** {@code depth} and {@code scale} are NaN, the others null, where the file has none; {@code surface}: a name or {@code {type, config}}. */
    record Entry(BiomeCategory1182 category, float depth, float scale, JsonElement surface) {}

    private static volatile Map<String, Entry> files;

    private BiomeFiles1165() {}

    /** The biome files by id; none before there is a mod list (asked again later). */
    static Map<String, Entry> all() {
        Map<String, Entry> now = files;
        if (now != null) return now;
        synchronized (BiomeFiles1165.class) {
            if (files != null) return files;
            net.neoforged.fml.ModList mods = net.neoforged.fml.ModList.get();
            if (mods == null) return Map.of();
            Map<String, Entry> read = new ConcurrentHashMap<>();
            for (net.neoforged.neoforgespi.language.IModFileInfo info : mods.getModFiles()) {
                Path p = info.getFile().findResource("META-INF", "legacyconnector", "biomes-1165.tsv");
                if (!Files.isRegularFile(p)) continue;
                try {
                    read(Files.readAllLines(p), read);
                } catch (java.io.IOException e) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5").warn("The biome files' values of {} cannot be read", info.getFile().getFileName(), e);
                }
            }
            return files = read;
        }
    }

    static Entry of(String id) {
        return id == null ? null : all().get(id);
    }

    /** The loader's lines, into {@code out}: a later mod's file stands over an earlier one's, as its data pack does. */
    static void read(List<String> lines, Map<String, Entry> out) {
        for (String line : lines) {
            String[] f = line.split("\t", -1);
            if (f.length != 5) continue;
            try {
                out.put(f[0], new Entry(BiomeCategory1182.byName(f[1]), number(f[2]), number(f[3]), f[4].isEmpty() ? null : JsonParser.parseString(f[4])));
            } catch (RuntimeException e) {
                // a damaged line only loses its answers
            }
        }
    }

    private static float number(String s) {
        return s.isEmpty() ? Float.NaN : Float.parseFloat(s);
    }

    /** The configured surface builder of the file of biome {@code id}; null without one, or while the one it names is not registered. */
    static ConfiguredSurfaceBuilder1165 surface(String id) {
        Entry e = of(id);
        if (e == null || e.surface == null) return null;
        if (e.surface.isJsonPrimitive()) {
            ResourceLocation name = ResourceLocation.tryParse(e.surface.getAsString());
            if (name == null) return null;
            if (Registries1165.configuredSurfaceBuilders().get(name) instanceof ConfiguredSurfaceBuilder1165 registered) return registered;
            return name.getNamespace().equals("minecraft") ? ConfiguredSurfaceBuilder1165.named(name.getPath().toUpperCase(java.util.Locale.ROOT)) : null;
        }
        if (!(e.surface instanceof JsonObject o) || !o.has("type")) return null;
        String type = o.get("type").getAsString();
        SurfaceBuilder1165 builder = SurfaceBuilders1165.get(type.indexOf(':') < 0 ? "minecraft:" + type : type);
        if (builder == null) return null;
        Object config = builder.configCodec().parse(JsonOps.INSTANCE, o.has("config") ? o.get("config") : new JsonObject()).result().orElse(null);
        return config instanceof SurfaceBuilderConfiguration1165 c ? new ConfiguredSurfaceBuilder1165(builder, c) : null;
    }
}
